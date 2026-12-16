package com.profilkesim.pro;

import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UpdateNotificationsTest {
    @Test public void sameReleaseRepeatsAtThirtyMinutes() {
        long sent = 100_000;
        assertFalse(UpdateNotifications.reminderDue(101, 101, sent, sent + 29 * 60_000));
        assertTrue(UpdateNotifications.reminderDue(101, 101, sent, sent + 30 * 60_000));
    }

    @Test public void newReleaseAndOldPreferencesNotifyImmediately() {
        assertTrue(UpdateNotifications.reminderDue(102, 101, 100_000, 100_001));
        assertTrue(UpdateNotifications.reminderDue(101, 101, 0, 100_001));
    }

    @Test public void clockRollbackDoesNotSuppressFutureReminders() {
        assertTrue(UpdateNotifications.reminderDue(101, 101, 100_000, 99_000));
    }

    @Test public void manualCheckBypassesAutomaticInterval() {
        assertFalse(AndroidUpdates.checkDue(100001,100000,false));
        assertTrue(AndroidUpdates.checkDue(100001,100000,true));
        assertTrue(AndroidUpdates.checkDue(400000,100000,false));
    }
    @Test public void failedCheckCanRetryInOneMinute() {
        long failure=600000;
        long last=AndroidUpdates.retryCheckTimestamp(failure);
        assertFalse(AndroidUpdates.checkDue(failure+59999,last,false));
        assertTrue(AndroidUpdates.checkDue(failure+60000,last,false));
    }
}
