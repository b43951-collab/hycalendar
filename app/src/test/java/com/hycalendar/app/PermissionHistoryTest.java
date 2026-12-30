package com.hycalendar.app;

import android.media.AudioManager;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static com.hycalendar.app.PermissionCheck.*;
import static org.junit.Assert.*;

public class PermissionHistoryTest {
    private final Map<String, String> last = new HashMap<>();

    @Test public void intervalUsesLastSuccessfulCheck() {
        assertNull(PermissionHistory.observe(last, OVERLAY, true, "07:00"));
        assertNull(PermissionHistory.observe(last, OVERLAY, true, "07:15"));
        assertNull(PermissionHistory.observe(last, OVERLAY, null, "07:30"));
        assertEquals("07:45  다른 앱 위에 표시 해제 확인\n    직전 허용 확인 07:15",
                PermissionHistory.observe(last, OVERLAY, false, "07:45"));
        assertNull(PermissionHistory.observe(last, OVERLAY, false, "08:00"));
        assertEquals("08:01  다른 앱 위에 표시 허용 확인\n    직전 해제 확인 08:00",
                PermissionHistory.observe(last, OVERLAY, true, "08:01"));
    }

    @Test public void separateChecksAndNewSession() {
        assertNull(PermissionHistory.observe(last, OVERLAY, false, "A"));
        assertNull(PermissionHistory.observe(last, BATTERY, true, "B"));
        assertTrue(PermissionHistory.observe(last, BATTERY, false, "C").endsWith("확인 B"));
        assertTrue(PermissionHistory.observe(last, OVERLAY, true, "D").endsWith("확인 A"));
        last.clear();
        assertNull(PermissionHistory.observe(last, OVERLAY, false, "E"));
    }

    @Test public void keepNewestTwentyChanges() {
        String history = "";
        for (int i = 1; i <= 45; i++) history = PermissionHistory.prepend(history, "event " + i + "\n    prior");
        String[] entries = history.split("\n\n");
        assertEquals(20, entries.length);
        assertTrue(entries[0].startsWith("event 45"));
        assertTrue(entries[19].startsWith("event 26"));
        assertEquals(history, PermissionHistory.prepend(history, null));
    }

    @Test public void callDefersOnlyOverlayEvenWhenQuietIsOff() {
        for (int mode : new int[]{AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL,
                AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_CALL_SCREENING}) {
            for (PermissionCheck check : PermissionCheck.values()) {
                assertEquals(check == OVERLAY, Perms.skipGuide(check, false, true, mode));
                assertFalse(Perms.skipGuide(check, false, false, mode));
                assertFalse(Perms.skipGuide(check, true, false, mode));
            }
        }
    }

    @Test public void afterCallOrUnknownModeRespectPreference() {
        for (int mode : new int[]{AudioManager.MODE_NORMAL, -1, 999}) {
            assertFalse(Perms.skipGuide(OVERLAY, false, true, mode));
            assertTrue(Perms.skipGuide(OVERLAY, true, true, mode));
        }
        assertEquals("전화 통화", PermissionWatch.audioLabel(AudioManager.MODE_IN_CALL));
        assertEquals("확인 불가", PermissionWatch.audioLabel(-1));
    }

    @Test public void suppressOnlyOverlayWhenFullScreenAllowed() {
        for (PermissionCheck check : PermissionCheck.values()) {
            assertFalse(Perms.skipGuide(check, false, true, AudioManager.MODE_NORMAL));
            assertFalse(Perms.skipGuide(check, true, false, AudioManager.MODE_NORMAL));
            assertEquals(check == OVERLAY, Perms.skipGuide(check, true, true, AudioManager.MODE_NORMAL));
        }
    }
}
