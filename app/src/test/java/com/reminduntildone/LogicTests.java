package com.reminduntildone;

import com.reminduntildone.logic.BackupJsonCodec;
import com.reminduntildone.logic.RecurrenceEngine;
import com.reminduntildone.logic.ReminderStateMachine;
import com.reminduntildone.logic.RetryPolicy;
import com.reminduntildone.model.AppSettings;
import com.reminduntildone.model.Attachment;
import com.reminduntildone.model.ChecklistItem;
import com.reminduntildone.model.CompletionRecord;
import com.reminduntildone.model.ReminderItem;
import com.reminduntildone.model.Tag;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public class LogicTests {
    private static final ZoneId ZONE = ZoneId.of("UTC");

    public static void main(String[] args) throws Exception {
        testEarlyCompletionDaily();
        testEarlyCompletionOneTime();
        testCustomDaysRecurrence();
        testActiveNotificationMarkDoneRepeating();
        testQuietHoursCutoffAndResume();
        testMaxRetryCount();
        testSnoozeAndTomorrow();
        testMonthlyAndAfterCompletion();
        testDeferUntil();
        testMorningDigest();
        testBackupRoundTrip();
        System.out.println("ALL LOGIC TESTS PASSED!");
    }

    private static long millis(int year, int month, int day, int hour, int minute) {
        return ZonedDateTime.of(LocalDate.of(year, month, day), LocalTime.of(hour, minute), ZONE)
                .toInstant().toEpochMilli();
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("Assertion failed: " + msg);
    }

    private static void assertEquals(long expected, long actual, String msg) {
        if (expected != actual) {
            throw new AssertionError(msg + " expected=" + expected + " actual=" + actual);
        }
    }

    private static void testEarlyCompletionDaily() {
        ReminderItem item = new ReminderItem();
        item.isInbox = false;
        item.title = "Evening Meds";
        item.hourOfDay = 19;
        item.minute = 0;
        item.repeatType = ReminderItem.RepeatType.DAILY;
        item.nextTriggerAt = millis(2026, 12, 30, 19, 0);
        item.isActiveNotification = false;

        long now5pm = millis(2026, 12, 30, 17, 0);
        assertTrue(RecurrenceEngine.isEarlyCompletion(item, now5pm), "Should detect early completion");

        ReminderStateMachine.TransitionResult res = ReminderStateMachine.markDone(item, now5pm, ZONE);
        assertTrue(res.wasEarlyCompletion, "Transition should report early completion");
        assertTrue(!res.completedPermanently, "Daily task should stay active");
        assertTrue(res.rescheduledNextOccurrence, "Daily task should schedule tomorrow");
        assertEquals(millis(2026, 12, 31, 19, 0), res.nextPrimaryAlarmAt, "Should schedule tomorrow 7 PM");
        assertEquals(millis(2026, 12, 31, 19, 0), res.item.nextTriggerAt, "Item nextTriggerAt updated");
    }

    private static void testEarlyCompletionOneTime() {
        ReminderItem item = new ReminderItem();
        item.isInbox = false;
        item.title = "Pay rent";
        item.hourOfDay = 19;
        item.minute = 0;
        item.repeatType = ReminderItem.RepeatType.NONE;
        item.nextTriggerAt = millis(2026, 12, 30, 19, 0);

        long now5pm = millis(2026, 12, 30, 17, 0);
        ReminderStateMachine.TransitionResult res = ReminderStateMachine.markDone(item, now5pm, ZONE);
        assertTrue(res.wasEarlyCompletion, "One-time early completion flag");
        assertTrue(res.completedPermanently, "One-time becomes completed");
        assertTrue(res.item.isCompleted, "Item marked completed");
    }

    private static void testCustomDaysRecurrence() {
        // 2026-12-30 is a Wednesday!
        ReminderItem item = new ReminderItem();
        item.isInbox = false;
        item.hourOfDay = 9;
        item.minute = 0;
        item.repeatType = ReminderItem.RepeatType.CUSTOM_DAYS;
        // Mon & Fri only
        item.repeatDaysMask = ReminderItem.MON | ReminderItem.FRI;
        item.nextTriggerAt = millis(2026, 12, 28, 9, 0); // Monday

        long nowWed = millis(2026, 12, 30, 10, 0);
        long next = RecurrenceEngine.computeNextAfterOccurrence(item, nowWed, ZONE);
        // Friday is 2027-01-01
        assertEquals(millis(2027, 1, 1, 9, 0), next, "Next custom day should be Friday Jan 1");
    }

    private static void testActiveNotificationMarkDoneRepeating() {
        AppSettings settings = new AppSettings();
        settings.defaultRetryMinutes = 30;
        settings.quietHoursEnabled = false;

        ReminderItem item = new ReminderItem();
        item.isInbox = false;
        item.hourOfDay = 19;
        item.minute = 0;
        item.repeatType = ReminderItem.RepeatType.DAILY;
        item.nextTriggerAt = millis(2026, 12, 30, 19, 0);

        long fireTime = millis(2026, 12, 30, 19, 0);
        ReminderStateMachine.TransitionResult fired =
                ReminderStateMachine.onPrimaryAlarmFired(item, settings, fireTime, ZONE);
        assertTrue(fired.item.isActiveNotification, "Notification active after fire");
        assertEquals(millis(2026, 12, 31, 19, 0), fired.nextPrimaryAlarmAt, "Tomorrow scheduled on fire");
        assertEquals(millis(2026, 12, 30, 19, 30), fired.nextRetryAlarmAt, "Retry scheduled +30m");

        long doneTime = millis(2026, 12, 30, 19, 10);
        ReminderStateMachine.TransitionResult done =
                ReminderStateMachine.markDone(fired.item, doneTime, ZONE);
        assertTrue(!done.wasEarlyCompletion, "Not early because notification already fired");
        assertTrue(!done.item.isActiveNotification, "Active notification cleared");
        assertEquals(0L, done.nextRetryAlarmAt, "Retry cancelled");
        assertEquals(millis(2026, 12, 31, 19, 0), done.item.nextTriggerAt, "Tomorrow stays scheduled");
    }

    private static void testQuietHoursCutoffAndResume() {
        AppSettings settings = new AppSettings();
        settings.defaultRetryMinutes = 30;
        settings.quietHoursEnabled = true;
        settings.quietStartMinutes = 23 * 60; // 11:00 PM
        settings.quietEndMinutes = 7 * 60;    // 7:00 AM
        settings.resumeAfterQuietHours = false;
        settings.maxRetryCount = 10;

        ReminderItem item = new ReminderItem();
        item.isInbox = false;
        item.isActiveNotification = true;

        long now1045pm = millis(2026, 12, 30, 22, 45);
        long cutoffRetry = RetryPolicy.computeNextRetryTime(item, settings, now1045pm, ZONE);
        assertEquals(0L, cutoffRetry, "11:15 PM falls in quiet hours, should stop retrying");

        settings.resumeAfterQuietHours = true;
        long resumedRetry = RetryPolicy.computeNextRetryTime(item, settings, now1045pm, ZONE);
        assertEquals(millis(2026, 12, 31, 7, 0), resumedRetry, "Should resume at 7:00 AM");
    }

    private static void testMaxRetryCount() {
        AppSettings settings = new AppSettings();
        settings.defaultRetryMinutes = 15;
        settings.quietHoursEnabled = false;
        settings.maxRetryCount = 3;

        ReminderItem item = new ReminderItem();
        item.isInbox = false;
        item.isActiveNotification = true;
        item.retryCount = 3;

        long now = millis(2026, 12, 30, 12, 0);
        assertEquals(0L, RetryPolicy.computeNextRetryTime(item, settings, now, ZONE), "Max retries reached");
    }

    private static void testSnoozeAndTomorrow() {
        ReminderItem item = new ReminderItem();
        item.isInbox = false;
        item.isActiveNotification = true;
        item.hourOfDay = 19;
        item.minute = 0;

        long now = millis(2026, 12, 30, 19, 15);
        ReminderStateMachine.TransitionResult snoozed = ReminderStateMachine.snooze(item, 15, now);
        assertTrue(!snoozed.item.isActiveNotification, "Snooze clears active notification");
        assertEquals(millis(2026, 12, 30, 19, 30), snoozed.item.snoozedUntil, "Snooze +15m");

        ReminderStateMachine.TransitionResult tom = ReminderStateMachine.moveToTomorrow(item, now, ZONE);
        assertEquals(millis(2026, 12, 31, 19, 0), tom.item.nextTriggerAt, "Tomorrow at 7 PM");
    }

    private static void testMonthlyAndAfterCompletion() {
        // Monthly on Jan 31 -> Feb 28 (clamped)
        ReminderItem monthly = new ReminderItem();
        monthly.isInbox = false;
        monthly.hourOfDay = 9;
        monthly.minute = 0;
        monthly.repeatType = ReminderItem.RepeatType.MONTHLY;
        monthly.nextTriggerAt = millis(2026, 1, 31, 9, 0);

        long jan31Early = millis(2026, 1, 31, 8, 0);
        ReminderStateMachine.TransitionResult mRes = ReminderStateMachine.markDone(monthly, jan31Early, ZONE);
        assertEquals(millis(2026, 2, 28, 9, 0), mRes.nextPrimaryAlarmAt, "Monthly Jan 31 clamps to Feb 28");

        // Interval after completion (14 days after done)
        AppSettings settings = new AppSettings();
        settings.quietHoursEnabled = false;
        ReminderItem after = new ReminderItem();
        after.isInbox = false;
        after.hourOfDay = 10;
        after.minute = 0;
        after.repeatType = ReminderItem.RepeatType.INTERVAL_AFTER_COMPLETION;
        after.repeatIntervalDays = 14;
        after.nextTriggerAt = millis(2026, 12, 1, 10, 0);

        long firedAt = millis(2026, 12, 1, 10, 0);
        ReminderStateMachine.TransitionResult fired = ReminderStateMachine.onPrimaryAlarmFired(after, settings, firedAt, ZONE);
        assertEquals(0L, fired.nextPrimaryAlarmAt, "After-completion should NOT advance before done");

        long actuallyDoneAt = millis(2026, 12, 4, 15, 0);
        ReminderStateMachine.TransitionResult done = ReminderStateMachine.markDone(fired.item, actuallyDoneAt, ZONE);
        assertEquals(millis(2026, 12, 18, 10, 0), done.nextPrimaryAlarmAt, "14 days after Dec 4 = Dec 18");
    }

    private static void testDeferUntil() {
        ReminderItem item = new ReminderItem();
        item.isInbox = false;
        item.isActiveNotification = true;
        item.hourOfDay = 9;
        item.minute = 0;
        item.repeatType = ReminderItem.RepeatType.DAILY;
        item.nextTriggerAt = millis(2026, 12, 31, 9, 0);

        long now = millis(2026, 12, 30, 14, 0);
        long tonight = millis(2026, 12, 30, 20, 0);
        ReminderStateMachine.TransitionResult res = ReminderStateMachine.deferUntil(item, tonight, now, ZONE);
        assertTrue(!res.item.isActiveNotification, "Defer clears active notification");
        assertEquals(tonight, res.item.snoozedUntil, "Daily item deferred earlier than next occurrence uses snoozedUntil");
    }

    private static void testMorningDigest() {
        long before = millis(2026, 12, 30, 7, 30);
        assertEquals(millis(2026, 12, 30, 8, 0), RecurrenceEngine.computeMorningDigestNext(8 * 60, before, ZONE), "Same day 8 AM");
        long after = millis(2026, 12, 30, 9, 0);
        assertEquals(millis(2026, 12, 31, 8, 0), RecurrenceEngine.computeMorningDigestNext(8 * 60, after, ZONE), "Next day 8 AM");
    }

    private static void testBackupRoundTrip() throws Exception {
        BackupJsonCodec.BackupBundle bundle = new BackupJsonCodec.BackupBundle();
        bundle.settings.defaultRetryMinutes = 60;
        bundle.settings.quietStartMinutes = 22 * 60 + 30;
        bundle.settings.themeMode = AppSettings.THEME_DARK;
        bundle.settings.languageMode = AppSettings.LANG_HINDI;
        bundle.settings.keepAliveNotificationEnabled = false;
        bundle.tags.add(new Tag(1, "tag-1", "Read", 0xFFD97706));

        ReminderItem item = new ReminderItem();
        item.id = 10;
        item.uuid = "item-10";
        item.isInbox = false;
        item.title = "Read paper";
        item.tagId = 1;
        item.isSticky = true;
        item.escalateToAlarm = true;
        item.remindOnUnlock = true;
        item.repeatType = ReminderItem.RepeatType.CUSTOM_DAYS;
        item.repeatDaysMask = ReminderItem.MON | ReminderItem.WED;
        item.repeatIntervalDays = 21;
        bundle.items.add(item);

        ChecklistItem ci = new ChecklistItem("Step 1: Read abstract", true);
        ci.id = 1;
        ci.itemId = 10;
        ci.sortOrder = 0;
        bundle.checklists.add(ci);

        Attachment att = new Attachment();
        att.id = 5;
        att.uuid = "att-5";
        att.itemId = 10;
        att.type = Attachment.Type.INTERNAL_COPY;
        att.displayName = "paper.pdf";
        att.uriOrPath = "att-5_paper.pdf";
        att.contextNote = "Page 14 section 3";
        bundle.attachments.add(att);

        CompletionRecord rec = new CompletionRecord();
        rec.itemUuid = "item-10";
        rec.title = "Read paper";
        rec.wasEarly = true;
        bundle.completions.add(rec);

        String json = BackupJsonCodec.encode(bundle);
        BackupJsonCodec.BackupBundle decoded = BackupJsonCodec.decode(json);

        assertEquals(60, decoded.settings.defaultRetryMinutes, "Settings retry");
        assertEquals(AppSettings.THEME_DARK, decoded.settings.themeMode, "Settings themeMode");
        assertEquals(AppSettings.LANG_HINDI, decoded.settings.languageMode, "Settings languageMode");
        assertTrue(!decoded.settings.keepAliveNotificationEnabled, "Settings keepAlive preserved");
        assertEquals(1, decoded.tags.size(), "Tags count");
        assertEquals(1, decoded.items.size(), "Items count");
        assertTrue(decoded.items.get(0).isSticky, "Sticky preserved");
        assertTrue(decoded.items.get(0).escalateToAlarm, "EscalateToAlarm preserved");
        assertTrue(decoded.items.get(0).remindOnUnlock, "RemindOnUnlock preserved");
        assertEquals(21, decoded.items.get(0).repeatIntervalDays, "RepeatIntervalDays preserved");
        assertEquals(1, decoded.checklists.size(), "Checklists count");
        assertTrue("Step 1: Read abstract".equals(decoded.checklists.get(0).text), "Checklist text preserved");
        assertEquals(1, decoded.attachments.size(), "Attachments count");
        assertTrue("Page 14 section 3".equals(decoded.attachments.get(0).contextNote), "Context note preserved");
        assertEquals(1, decoded.completions.size(), "Completions count");
    }
}
