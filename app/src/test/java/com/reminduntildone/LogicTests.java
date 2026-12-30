package com.reminduntildone;

import com.reminduntildone.logic.BackupJsonCodec;
import com.reminduntildone.logic.RecurrenceEngine;
import com.reminduntildone.logic.ReminderStateMachine;
import com.reminduntildone.logic.RetryPolicy;
import com.reminduntildone.model.AppSettings;
import com.reminduntildone.model.Attachment;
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

    private static void testBackupRoundTrip() throws Exception {
        BackupJsonCodec.BackupBundle bundle = new BackupJsonCodec.BackupBundle();
        bundle.settings.defaultRetryMinutes = 60;
        bundle.settings.quietStartMinutes = 22 * 60 + 30;
        bundle.settings.themeMode = AppSettings.THEME_DARK;
        bundle.settings.keepAliveNotificationEnabled = false;
        bundle.tags.add(new Tag(1, "tag-1", "Read", 0xFFD97706));

        ReminderItem item = new ReminderItem();
        item.id = 10;
        item.uuid = "item-10";
        item.isInbox = false;
        item.title = "Read paper";
        item.tagId = 1;
        item.isSticky = true;
        item.repeatType = ReminderItem.RepeatType.CUSTOM_DAYS;
        item.repeatDaysMask = ReminderItem.MON | ReminderItem.WED;
        bundle.items.add(item);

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
        assertTrue(!decoded.settings.keepAliveNotificationEnabled, "Settings keepAlive preserved");
        assertEquals(1, decoded.tags.size(), "Tags count");
        assertEquals(1, decoded.items.size(), "Items count");
        assertTrue(decoded.items.get(0).isSticky, "Sticky preserved");
        assertEquals(1, decoded.attachments.size(), "Attachments count");
        assertTrue("Page 14 section 3".equals(decoded.attachments.get(0).contextNote), "Context note preserved");
        assertEquals(1, decoded.completions.size(), "Completions count");
    }
}
