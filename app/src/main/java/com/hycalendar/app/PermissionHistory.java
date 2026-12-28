package com.hycalendar.app;

import java.util.Map;

/** 항목마다 마지막으로 조회에 성공한 시각과 계기를 보관한다. */
final class PermissionHistory {
    private PermissionHistory() {}
    static final int LIMIT = 20;

    // 첫 글자는 상태, 나머지는 사람이 읽을 수 있는 시각과 확인 계기다.
    static String observe(Map<String, String> last, PermissionCheck check, Boolean allowed, String stamp) {
        if (allowed == null) return null;
        String value = (allowed ? "+" : "-") + stamp;
        String previous = last.put(check.name(), value);
        if (previous == null || previous.length() < 2 || previous.charAt(0) == value.charAt(0)) return null;
        String action = allowed ? " 허용" : " 해제";
        if (check == PermissionCheck.UNUSED) action = allowed ? " 적용" : " 해제";
        String before = allowed ? "해제" : (check == PermissionCheck.UNUSED ? "적용" : "허용");
        return stamp + "  " + check.title + action + " 확인\n    직전 " + before + " 확인 " + previous.substring(1);
    }

    static String prepend(String history, String change) {
        if (change == null) return history;
        String[] old = history.split("\\n\\n", LIMIT);
        StringBuilder result = new StringBuilder(change);
        for (int i = 0; i < Math.min(old.length, LIMIT - 1); i++)
            if (!old[i].isEmpty()) result.append("\n\n").append(old[i]);
        return result.toString();
    }
}
