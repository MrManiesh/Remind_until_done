package com.reminduntildone.logic;

import com.reminduntildone.model.AppSettings;
import com.reminduntildone.model.Attachment;
import com.reminduntildone.model.ChecklistItem;
import com.reminduntildone.model.CompletionRecord;
import com.reminduntildone.model.ReminderItem;
import com.reminduntildone.model.Tag;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class BackupJsonCodec {
    public static final int SCHEMA_VERSION = 1;

    public static final class BackupBundle {
        public AppSettings settings = new AppSettings();
        public List<Tag> tags = new ArrayList<>();
        public List<ReminderItem> items = new ArrayList<>();
        public List<Attachment> attachments = new ArrayList<>();
        public List<ChecklistItem> checklists = new ArrayList<>();
        public List<CompletionRecord> completions = new ArrayList<>();
    }

    private BackupJsonCodec() {}

    public static String encode(BackupBundle bundle) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("schemaVersion", SCHEMA_VERSION);
        root.put("exportedAt", System.currentTimeMillis());

        JSONObject settingsObj = new JSONObject();
        settingsObj.put("defaultRetryMinutes", bundle.settings.defaultRetryMinutes);
        settingsObj.put("defaultSnoozeMinutes", bundle.settings.defaultSnoozeMinutes);
        settingsObj.put("quietHoursEnabled", bundle.settings.quietHoursEnabled);
        settingsObj.put("quietStartMinutes", bundle.settings.quietStartMinutes);
        settingsObj.put("quietEndMinutes", bundle.settings.quietEndMinutes);
        settingsObj.put("resumeAfterQuietHours", bundle.settings.resumeAfterQuietHours);
        settingsObj.put("maxRetryCount", bundle.settings.maxRetryCount);
        settingsObj.put("themeMode", bundle.settings.themeMode);
        settingsObj.put("languageMode", bundle.settings.languageMode);
        settingsObj.put("keepAliveNotificationEnabled", bundle.settings.keepAliveNotificationEnabled);
        settingsObj.put("morningDigestEnabled", bundle.settings.morningDigestEnabled);
        settingsObj.put("morningDigestMinutes", bundle.settings.morningDigestMinutes);
        settingsObj.put("autoBackupEnabled", bundle.settings.autoBackupEnabled);
        settingsObj.put("autoBackupTreeUri", bundle.settings.autoBackupTreeUri != null ? bundle.settings.autoBackupTreeUri : "");
        settingsObj.put("lastAutoBackupAt", bundle.settings.lastAutoBackupAt);
        root.put("settings", settingsObj);

        JSONArray tagsArr = new JSONArray();
        for (Tag tag : bundle.tags) {
            JSONObject obj = new JSONObject();
            obj.put("id", tag.id);
            obj.put("uuid", tag.uuid);
            obj.put("name", tag.name);
            obj.put("colorHex", tag.colorHex);
            tagsArr.put(obj);
        }
        root.put("tags", tagsArr);

        JSONArray itemsArr = new JSONArray();
        for (ReminderItem item : bundle.items) {
            JSONObject obj = new JSONObject();
            obj.put("id", item.id);
            obj.put("uuid", item.uuid);
            obj.put("isInbox", item.isInbox);
            obj.put("title", item.title);
            obj.put("notes", item.notes);
            obj.put("tagId", item.tagId);
            obj.put("createdAt", item.createdAt);
            obj.put("updatedAt", item.updatedAt);
            obj.put("isCompleted", item.isCompleted);
            obj.put("completedAt", item.completedAt);
            obj.put("nextTriggerAt", item.nextTriggerAt);
            obj.put("hourOfDay", item.hourOfDay);
            obj.put("minute", item.minute);
            obj.put("repeatType", item.repeatType.code);
            obj.put("repeatDaysMask", item.repeatDaysMask);
            obj.put("repeatIntervalDays", item.repeatIntervalDays);
            obj.put("retryIntervalMinutes", item.retryIntervalMinutes);
            obj.put("isSticky", item.isSticky);
            obj.put("escalateToAlarm", item.escalateToAlarm);
            obj.put("remindOnUnlock", item.remindOnUnlock);
            obj.put("retryCount", item.retryCount);
            obj.put("nextRetryAt", item.nextRetryAt);
            obj.put("isActiveNotification", item.isActiveNotification);
            obj.put("snoozedUntil", item.snoozedUntil);
            itemsArr.put(obj);
        }
        root.put("items", itemsArr);

        JSONArray attachArr = new JSONArray();
        for (Attachment att : bundle.attachments) {
            JSONObject obj = new JSONObject();
            obj.put("id", att.id);
            obj.put("uuid", att.uuid);
            obj.put("itemId", att.itemId);
            obj.put("type", att.type.code);
            obj.put("displayName", att.displayName);
            obj.put("uriOrPath", att.uriOrPath);
            obj.put("mimeType", att.mimeType);
            obj.put("contextNote", att.contextNote);
            obj.put("createdAt", att.createdAt);
            attachArr.put(obj);
        }
        root.put("attachments", attachArr);

        JSONArray checkArr = new JSONArray();
        for (ChecklistItem ci : bundle.checklists) {
            JSONObject obj = new JSONObject();
            obj.put("id", ci.id);
            obj.put("uuid", ci.uuid);
            obj.put("itemId", ci.itemId);
            obj.put("text", ci.text);
            obj.put("isChecked", ci.isChecked);
            obj.put("sortOrder", ci.sortOrder);
            checkArr.put(obj);
        }
        root.put("checklists", checkArr);

        JSONArray compArr = new JSONArray();
        for (CompletionRecord rec : bundle.completions) {
            JSONObject obj = new JSONObject();
            obj.put("itemUuid", rec.itemUuid);
            obj.put("title", rec.title);
            obj.put("tagName", rec.tagName);
            obj.put("tagColor", rec.tagColor);
            obj.put("completedAt", rec.completedAt);
            obj.put("wasEarly", rec.wasEarly);
            obj.put("wasRepeating", rec.wasRepeating);
            compArr.put(obj);
        }
        root.put("completions", compArr);

        return root.toString(2);
    }

    public static BackupBundle decode(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        BackupBundle bundle = new BackupBundle();

        JSONObject settingsObj = root.optJSONObject("settings");
        if (settingsObj != null) {
            bundle.settings.defaultRetryMinutes = settingsObj.optInt("defaultRetryMinutes", 30);
            bundle.settings.defaultSnoozeMinutes = settingsObj.optInt("defaultSnoozeMinutes", 15);
            bundle.settings.quietHoursEnabled = settingsObj.optBoolean("quietHoursEnabled", true);
            bundle.settings.quietStartMinutes = settingsObj.optInt("quietStartMinutes", 23 * 60);
            bundle.settings.quietEndMinutes = settingsObj.optInt("quietEndMinutes", 7 * 60);
            bundle.settings.resumeAfterQuietHours = settingsObj.optBoolean("resumeAfterQuietHours", false);
            bundle.settings.maxRetryCount = settingsObj.optInt("maxRetryCount", 6);
            bundle.settings.themeMode = settingsObj.optInt("themeMode", AppSettings.THEME_SYSTEM);
            bundle.settings.languageMode = settingsObj.optInt("languageMode", AppSettings.LANG_SYSTEM);
            bundle.settings.keepAliveNotificationEnabled =
                    settingsObj.optBoolean("keepAliveNotificationEnabled", true);
            bundle.settings.morningDigestEnabled =
                    settingsObj.optBoolean("morningDigestEnabled", true);
            bundle.settings.morningDigestMinutes =
                    settingsObj.optInt("morningDigestMinutes", 8 * 60);
            bundle.settings.autoBackupEnabled =
                    settingsObj.optBoolean("autoBackupEnabled", false);
            bundle.settings.autoBackupTreeUri =
                    settingsObj.optString("autoBackupTreeUri", "");
            bundle.settings.lastAutoBackupAt =
                    settingsObj.optLong("lastAutoBackupAt", 0L);
        }

        JSONArray tagsArr = root.optJSONArray("tags");
        if (tagsArr != null) {
            for (int i = 0; i < tagsArr.length(); i++) {
                JSONObject obj = tagsArr.getJSONObject(i);
                Tag tag = new Tag();
                tag.id = obj.optLong("id", 0L);
                tag.uuid = obj.optString("uuid", UUID.randomUUID().toString());
                tag.name = obj.optString("name", "");
                tag.colorHex = obj.optInt("colorHex", 0xFF6366F1);
                bundle.tags.add(tag);
            }
        }

        JSONArray itemsArr = root.optJSONArray("items");
        if (itemsArr != null) {
            for (int i = 0; i < itemsArr.length(); i++) {
                JSONObject obj = itemsArr.getJSONObject(i);
                ReminderItem item = new ReminderItem();
                item.id = obj.optLong("id", 0L);
                item.uuid = obj.optString("uuid", UUID.randomUUID().toString());
                item.isInbox = obj.optBoolean("isInbox", true);
                item.title = obj.optString("title", "");
                item.notes = obj.optString("notes", "");
                item.tagId = obj.optLong("tagId", 0L);
                item.createdAt = obj.optLong("createdAt", System.currentTimeMillis());
                item.updatedAt = obj.optLong("updatedAt", item.createdAt);
                item.isCompleted = obj.optBoolean("isCompleted", false);
                item.completedAt = obj.optLong("completedAt", 0L);
                item.nextTriggerAt = obj.optLong("nextTriggerAt", 0L);
                item.hourOfDay = obj.optInt("hourOfDay", 9);
                item.minute = obj.optInt("minute", 0);
                item.repeatType = ReminderItem.RepeatType.fromCode(obj.optInt("repeatType", 0));
                item.repeatDaysMask = obj.optInt("repeatDaysMask", 0);
                item.repeatIntervalDays = obj.optInt("repeatIntervalDays", 14);
                item.retryIntervalMinutes = obj.optInt("retryIntervalMinutes", ReminderItem.RETRY_USE_DEFAULT);
                item.isSticky = obj.optBoolean("isSticky", false);
                item.escalateToAlarm = obj.optBoolean("escalateToAlarm", false);
                item.remindOnUnlock = obj.optBoolean("remindOnUnlock", false);
                item.retryCount = obj.optInt("retryCount", 0);
                item.nextRetryAt = obj.optLong("nextRetryAt", 0L);
                item.isActiveNotification = obj.optBoolean("isActiveNotification", false);
                item.snoozedUntil = obj.optLong("snoozedUntil", 0L);
                bundle.items.add(item);
            }
        }

        JSONArray attachArr = root.optJSONArray("attachments");
        if (attachArr != null) {
            for (int i = 0; i < attachArr.length(); i++) {
                JSONObject obj = attachArr.getJSONObject(i);
                Attachment att = new Attachment();
                att.id = obj.optLong("id", 0L);
                att.uuid = obj.optString("uuid", UUID.randomUUID().toString());
                att.itemId = obj.optLong("itemId", 0L);
                att.type = Attachment.Type.fromCode(obj.optInt("type", 1));
                att.displayName = obj.optString("displayName", "");
                att.uriOrPath = obj.optString("uriOrPath", "");
                att.mimeType = obj.optString("mimeType", "");
                att.contextNote = obj.optString("contextNote", "");
                att.createdAt = obj.optLong("createdAt", System.currentTimeMillis());
                bundle.attachments.add(att);
            }
        }

        JSONArray checkArr = root.optJSONArray("checklists");
        if (checkArr != null) {
            for (int i = 0; i < checkArr.length(); i++) {
                JSONObject obj = checkArr.getJSONObject(i);
                ChecklistItem ci = new ChecklistItem();
                ci.id = obj.optLong("id", 0L);
                ci.uuid = obj.optString("uuid", UUID.randomUUID().toString());
                ci.itemId = obj.optLong("itemId", 0L);
                ci.text = obj.optString("text", "");
                ci.isChecked = obj.optBoolean("isChecked", false);
                ci.sortOrder = obj.optInt("sortOrder", i);
                bundle.checklists.add(ci);
            }
        }

        JSONArray compArr = root.optJSONArray("completions");
        if (compArr != null) {
            for (int i = 0; i < compArr.length(); i++) {
                JSONObject obj = compArr.getJSONObject(i);
                CompletionRecord rec = new CompletionRecord();
                rec.itemUuid = obj.optString("itemUuid", "");
                rec.title = obj.optString("title", "");
                rec.tagName = obj.optString("tagName", "");
                rec.tagColor = obj.optInt("tagColor", 0);
                rec.completedAt = obj.optLong("completedAt", 0L);
                rec.wasEarly = obj.optBoolean("wasEarly", false);
                rec.wasRepeating = obj.optBoolean("wasRepeating", false);
                bundle.completions.add(rec);
            }
        }

        return bundle;
    }
}
