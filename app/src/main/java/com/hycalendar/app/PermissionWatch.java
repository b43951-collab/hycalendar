package com.hycalendar.app;

import android.app.AppOpsManager;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.PowerManager;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 알람·메모 예약과 무관한 기기 내 진단. 부팅 직후에도 같은 권한 이력을 사용한다. */
final class PermissionWatch {
    private PermissionWatch() {}
    private static final int JOB_ID = 0x485950;
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static AppOpsManager.OnOpChangedListener listener;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MM/dd HH:mm:ss xxx", Locale.KOREA);

    private static SharedPreferences prefs(Context c) {
        return c.createDeviceProtectedStorageContext().getSharedPreferences("hy_permission_watch", Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        try { return prefs(c).getBoolean("enabled", false); }
        catch (RuntimeException e) { return false; }
    }

    // 전화 권한을 요청하지 않는다. 오디오 모드는 통화 관련 단서이며 원인 판정이 아니다.
    static int audioMode(Context c) {
        try { return c.getSystemService(AudioManager.class).getMode(); }
        catch (RuntimeException e) { return -1; }
    }

    static boolean callAudio(int mode) {
        return mode == AudioManager.MODE_RINGTONE || mode == AudioManager.MODE_IN_CALL
                || mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_CALL_SCREENING;
    }

    static String audioLabel(int mode) {
        switch (mode) {
            case AudioManager.MODE_NORMAL: return "일반";
            case AudioManager.MODE_RINGTONE: return "수신 벨";
            case AudioManager.MODE_IN_CALL: return "전화 통화";
            case AudioManager.MODE_IN_COMMUNICATION: return "음성·영상 통신";
            case AudioManager.MODE_CALL_SCREENING: return "전화 수신 심사";
            case -1: return "확인 불가";
            default: return "기타(" + mode + ")";
        }
    }

    static synchronized void noteSettingsTap(Context c) {
        if (!enabled(c)) return;
        prefs(c).edit().putString("overlayTap", TIME.format(OffsetDateTime.now())).apply();
    }

    static boolean quiet(Context c) {
        return prefs(c).getBoolean("quiet", false);
    }

    static void setQuiet(Context c, boolean on) {
        prefs(c).edit().putBoolean("quiet", on).apply();
    }

    // 전환 전 대기하던 점검은 새 세션에 기록하지 않는다.
    private static volatile int session;

    static synchronized void setEnabled(Context c, boolean on) {
        session++;
        SharedPreferences.Editor edit = prefs(c).edit().putBoolean("enabled", on);
        for (PermissionCheck p : PermissionCheck.values()) edit.remove(p.name());
        edit.remove("overlayTap").remove("lastDenied").remove("periodic").remove("boot").remove("alarm").remove("unknown").apply();
        if (on) {
            check(c, "기록 시작");
        } else {
            try { c.getSystemService(JobScheduler.class).cancel(JOB_ID); } catch (RuntimeException ignored) { }
            try {
                if (listener != null) c.getSystemService(AppOpsManager.class).stopWatchingMode(listener);
            } catch (RuntimeException ignored) { }
            listener = null;
        }
    }

    private static synchronized void ensureMonitoring(Context app, int token) {
        if (token != session || !enabled(app)) return;
        try {
            JobScheduler js = app.getSystemService(JobScheduler.class);
            if (js.getPendingJob(JOB_ID) == null) {
                js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(app, PermissionJob.class))
                        .setPeriodic(15 * 60_000L).build());
            }
        } catch (RuntimeException ignored) { }
        if (listener != null) return;
        try {
            AppOpsManager.OnOpChangedListener callback = (op, pkg) -> {
                if (token == session && (pkg == null || app.getPackageName().equals(pkg)))
                    check(app, "시스템 변경 신호");
            };
            app.getSystemService(AppOpsManager.class).startWatchingMode(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, app.getPackageName(), callback);
            listener = callback;
        } catch (RuntimeException ignored) { }
    }

    static void check(Context c, String source) { submit(c, source, null); }

    // 알람 전달과 재예약이 끝난 다음에만 호출한다. 서비스 시작을 기다리게 하지 않는다.
    static void afterBroadcast(BroadcastReceiver receiver, Context c, String source) {
        if (!enabled(c)) return;
        BroadcastReceiver.PendingResult result = receiver.goAsync();
        submit(c, source, result == null ? null : result::finish);
    }

    static void submit(Context c, String source, Runnable done) {
        int token = session;
        try {
            Context app = c.getApplicationContext();
            worker.execute(() -> {
                try {
                    if (token != session || !enabled(app)) return;
                    ensureMonitoring(app, token);
                    sample(app, source, token);
                } catch (RuntimeException ignored) {
                    // 진단 오류로 알람을 중단하지 않는다.
                } finally {
                    if (done != null) done.run();
                }
            });
        } catch (RuntimeException e) {
            if (done != null) done.run();
        }
    }

    private static void sample(Context app, String source, int token) {
        SharedPreferences sp = prefs(app);
        Map<String, String> last = new HashMap<>();
        String history = sp.getString("history", "");
        StringBuilder unknown = new StringBuilder();
        String stamp = TIME.format(OffsetDateTime.now()) + " · " + source;
        String lastDenied = null;
        for (PermissionCheck p : PermissionCheck.values()) {
            if (!p.supported()) continue;
            String prior = sp.getString(p.name(), null);
            if (prior != null) last.put(p.name(), prior);
            Boolean ok = p.read(app);
            if (ok == null) {
                if (unknown.length() > 0) unknown.append(", ");
                unknown.append(p.title);
            }
            String change = PermissionHistory.observe(last, p, ok, stamp);
            if (p == PermissionCheck.OVERLAY && (change != null || Boolean.FALSE.equals(ok))) {
                String mode = "오디오 모드 " + audioLabel(audioMode(app));
                if (Boolean.FALSE.equals(ok)) lastDenied = stamp + " · " + mode;
                if (change != null) change += "\n    " + mode;
            }
            if (change != null) {
                if (p == PermissionCheck.OVERLAY) {
                    try {
                        PowerManager pm = app.getSystemService(PowerManager.class);
                        change += "\n    확인 당시 " + (pm.isInteractive() ? "화면 켜짐" : "화면 꺼짐")
                                + (pm.isPowerSaveMode() ? " · 절전 켜짐" : " · 절전 꺼짐")
                                + (pm.isDeviceIdleMode() ? " · 기기 유휴" : "");
                    } catch (RuntimeException ignored) { }
                }
                history = PermissionHistory.prepend(history, change);
            }
        }
        synchronized (PermissionWatch.class) {
            if (token != session || !enabled(app)) return;
            SharedPreferences.Editor edit = sp.edit();
            for (Map.Entry<String, String> entry : last.entrySet()) edit.putString(entry.getKey(), entry.getValue());
            if (lastDenied != null) edit.putString("lastDenied", lastDenied);
            if ("주기 점검".equals(source)) edit.putString("periodic", stamp);
            if (source.startsWith("부팅")) edit.putString("boot", stamp);
            if ("알람 울림".equals(source)) edit.putString("alarm", stamp);
            edit.putString("unknown", unknown.toString()).putString("history", history).apply();
        }
    }

    static void appendReport(Context c, StringBuilder sb) {
        SharedPreferences sp = prefs(c);
        boolean on = enabled(c);
        sb.append("\n권한 변경 기록 강화 ").append(on ? "켜짐" : "꺼짐").append("\n");
        sb.append("오버레이 자동 안내 생략 ").append(quiet(c) ? "켜짐" : "꺼짐").append("\n");
        if (on) {
            if (sp.contains("lastDenied")) sb.append("최근 오버레이 해제 확인 ").append(sp.getString("lastDenied", "")).append("\n");
            if (sp.contains("overlayTap")) sb.append("앱에서 오버레이 허용 버튼 누름 ").append(sp.getString("overlayTap", "")).append("\n");
            String overlay = sp.getString(PermissionCheck.OVERLAY.name(), "");
            if (!overlay.isEmpty()) sb.append("최근 오버레이 확인 ").append(overlay.startsWith("+") ? "허용" : "해제")
                    .append(" · ").append(overlay.substring(1)).append("\n");
            String unknown = sp.getString("unknown", "");
            if (!unknown.isEmpty()) sb.append("최근 조회 실패 · ").append(unknown).append("\n");
            for (String key : new String[]{"periodic", "boot", "alarm"})
                if (sp.contains(key)) sb.append("최근 ").append(sp.getString(key, "")).append("\n");
            try {
                if (c.getSystemService(JobScheduler.class).getPendingJob(JOB_ID) == null)
                    sb.append("주기 점검 예약 안 됨\n");
            } catch (RuntimeException ignored) { }
        }
        String history = sp.getString("history", "");
        if (!history.isEmpty() || on) {
            sb.append("\n[최근 기록 · 권한 변경]\n");
            sb.append(history.isEmpty() ? "아직 변경 내역이 없어요" : history).append("\n");
        }
    }
}
