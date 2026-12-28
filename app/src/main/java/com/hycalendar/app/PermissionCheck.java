package com.hycalendar.app;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

/** 권한 안내, 진단 화면, 백그라운드 점검에서 같은 기준을 쓴다. */
enum PermissionCheck {
    OVERLAY("다른 앱 위에 표시"),
    FULL("잠금 화면에서 알람 화면 표시"),
    NOTIFY("알림"),
    EXACT("정확한 시간에 알람"),
    BATTERY("배터리 사용 제한 없음"),
    UNUSED("사용하지 않는 앱 관리 끄기"),
    INSTALL("앱 설치 허용");

    final String title;
    PermissionCheck(String title) { this.title = title; }

    boolean supported() {
        int api = Build.VERSION.SDK_INT;
        return (this != EXACT || api >= 31) && (this != UNUSED || api >= 30);
    }

    // 조회 불가(null)를 해제로 기록하거나 이전 정상 확인 시각을 덮어쓰지 않는다.
    Boolean read(Context c) {
        try {
            switch (this) {
                case OVERLAY:
                    return Settings.canDrawOverlays(c);
                case FULL:
                    return Build.VERSION.SDK_INT < 34 || c.getSystemService(NotificationManager.class).canUseFullScreenIntent();
                case NOTIFY:
                    return c.getSystemService(NotificationManager.class).areNotificationsEnabled()
                            && (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED);
                case EXACT:
                    return Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
                case BATTERY:
                    return c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName());
                case UNUSED:
                    return Build.VERSION.SDK_INT < 30 || c.getPackageManager().isAutoRevokeWhitelisted();
                case INSTALL:
                    return c.getPackageManager().canRequestPackageInstalls();
            }
        } catch (RuntimeException ignored) { }
        return null;
    }
}
