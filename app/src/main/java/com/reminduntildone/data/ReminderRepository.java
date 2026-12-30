package com.reminduntildone.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.reminduntildone.model.Attachment;
import com.reminduntildone.model.ChecklistItem;
import com.reminduntildone.model.CompletionRecord;
import com.reminduntildone.model.ReminderItem;
import com.reminduntildone.model.Tag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ReminderRepository {
    private static volatile ReminderRepository instance;
    private final AppDatabaseHelper dbHelper;
    private final Context appContext;

    private ReminderRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.dbHelper = new AppDatabaseHelper(this.appContext);
    }

    public static ReminderRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (ReminderRepository.class) {
                if (instance == null) {
                    instance = new ReminderRepository(context);
                }
            }
        }
        return instance;
    }

    public synchronized List<Tag> getAllTags() {
        List<Tag> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.query(AppDatabaseHelper.TABLE_TAGS, null, null, null, null, null, "id ASC")) {
            while (c.moveToNext()) {
                Tag t = new Tag();
                t.id = c.getLong(c.getColumnIndexOrThrow("id"));
                t.uuid = c.getString(c.getColumnIndexOrThrow("uuid"));
                t.name = c.getString(c.getColumnIndexOrThrow("name"));
                t.colorHex = c.getInt(c.getColumnIndexOrThrow("color_hex"));
                list.add(t);
            }
        }
        return list;
    }

    public synchronized Map<Long, Tag> getTagMap() {
        Map<Long, Tag> map = new HashMap<>();
        for (Tag t : getAllTags()) {
            map.put(t.id, t);
        }
        return map;
    }

    public synchronized Tag saveTag(Tag tag) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        if (tag.uuid == null || tag.uuid.isEmpty()) {
            tag.uuid = UUID.randomUUID().toString();
        }
        ContentValues cv = new ContentValues();
        cv.put("uuid", tag.uuid);
        cv.put("name", tag.name.trim());
        cv.put("color_hex", tag.colorHex);
        if (tag.id > 0) {
            db.update(AppDatabaseHelper.TABLE_TAGS, cv, "id = ?", new String[]{String.valueOf(tag.id)});
        } else {
            tag.id = db.insert(AppDatabaseHelper.TABLE_TAGS, null, cv);
        }
        return tag;
    }

    public synchronized void deleteTag(long tagId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("tag_id", 0L);
            db.update(AppDatabaseHelper.TABLE_ITEMS, cv, "tag_id = ?", new String[]{String.valueOf(tagId)});
            db.delete(AppDatabaseHelper.TABLE_TAGS, "id = ?", new String[]{String.valueOf(tagId)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public synchronized ReminderItem getItem(long id) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.query(AppDatabaseHelper.TABLE_ITEMS, null, "id = ?",
                new String[]{String.valueOf(id)}, null, null, null)) {
            if (c.moveToFirst()) {
                return readItem(c);
            }
        }
        return null;
    }

    public synchronized List<ReminderItem> getInboxItems(String query, long tagFilterId) {
        return queryItems(true, false, query, tagFilterId, "updated_at DESC");
    }

    public synchronized List<ReminderItem> getActiveReminders(String query, long tagFilterId) {
        return queryItems(false, false, query, tagFilterId,
                "is_active_notification DESC, next_trigger_at ASC");
    }

    public synchronized List<ReminderItem> getCompletedItems(String query, long tagFilterId) {
        StringBuilder where = new StringBuilder("is_completed = 1");
        List<String> args = new ArrayList<>();
        if (tagFilterId > 0) {
            where.append(" AND tag_id = ?");
            args.add(String.valueOf(tagFilterId));
        }
        if (query != null && !query.trim().isEmpty()) {
            where.append(" AND (LOWER(title) LIKE ? OR LOWER(notes) LIKE ?)");
            String like = "%" + query.trim().toLowerCase() + "%";
            args.add(like);
            args.add(like);
        }
        return runItemQuery(where.toString(), args.toArray(new String[0]), "completed_at DESC");
    }

    public synchronized List<ReminderItem> getAllScheduledForReschedule() {
        return runItemQuery("is_completed = 0 AND is_inbox = 0", null, "next_trigger_at ASC");
    }

    public synchronized List<ReminderItem> getActiveUnlockReminders() {
        return runItemQuery("is_completed = 0 AND is_inbox = 0 AND is_active_notification = 1 AND remind_on_unlock = 1",
                null, "next_trigger_at ASC");
    }

    public synchronized List<ReminderItem> getAllItems() {
        return runItemQuery(null, null, "id ASC");
    }

    private List<ReminderItem> queryItems(
            boolean isInbox,
            boolean isCompleted,
            String query,
            long tagFilterId,
            String orderBy
    ) {
        StringBuilder where = new StringBuilder("is_inbox = ? AND is_completed = ?");
        List<String> args = new ArrayList<>();
        args.add(isInbox ? "1" : "0");
        args.add(isCompleted ? "1" : "0");
        if (tagFilterId > 0) {
            where.append(" AND tag_id = ?");
            args.add(String.valueOf(tagFilterId));
        }
        if (query != null && !query.trim().isEmpty()) {
            String like = "%" + query.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(title) LIKE ? OR LOWER(notes) LIKE ? "
                    + "OR EXISTS (SELECT 1 FROM " + AppDatabaseHelper.TABLE_ATTACHMENTS
                    + " a WHERE a.item_id = " + AppDatabaseHelper.TABLE_ITEMS + ".id "
                    + "AND (LOWER(a.display_name) LIKE ? OR LOWER(a.context_note) LIKE ? OR LOWER(a.uri_or_path) LIKE ?)))");
            args.add(like);
            args.add(like);
            args.add(like);
            args.add(like);
            args.add(like);
        }
        return runItemQuery(where.toString(), args.toArray(new String[0]), orderBy);
    }

    private List<ReminderItem> runItemQuery(String selection, String[] args, String orderBy) {
        List<ReminderItem> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.query(AppDatabaseHelper.TABLE_ITEMS, null, selection, args, null, null, orderBy)) {
            while (c.moveToNext()) {
                list.add(readItem(c));
            }
        }
        return list;
    }

    public synchronized ReminderItem saveItem(ReminderItem item) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        long now = System.currentTimeMillis();
        if (item.uuid == null || item.uuid.isEmpty()) {
            item.uuid = UUID.randomUUID().toString();
        }
        if (item.createdAt <= 0) {
            item.createdAt = now;
        }
        if (item.updatedAt <= 0) {
            item.updatedAt = now;
        }

        ContentValues cv = toItemValues(item);
        if (item.id > 0) {
            db.update(AppDatabaseHelper.TABLE_ITEMS, cv, "id = ?", new String[]{String.valueOf(item.id)});
        } else {
            item.id = db.insert(AppDatabaseHelper.TABLE_ITEMS, null, cv);
        }
        return item;
    }

    public synchronized void deleteItem(long itemId) {
        List<Attachment> attachments = getAttachmentsForItem(itemId);
        for (Attachment att : attachments) {
            AttachmentStorage.deleteInternalFileIfExists(appContext, att);
        }
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete(AppDatabaseHelper.TABLE_ITEMS, "id = ?", new String[]{String.valueOf(itemId)});
    }

    public synchronized List<Attachment> getAttachmentsForItem(long itemId) {
        List<Attachment> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.query(AppDatabaseHelper.TABLE_ATTACHMENTS, null, "item_id = ?",
                new String[]{String.valueOf(itemId)}, null, null, "created_at ASC")) {
            while (c.moveToNext()) {
                list.add(readAttachment(c));
            }
        }
        return list;
    }

    public synchronized List<Attachment> getAllAttachments() {
        List<Attachment> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.query(AppDatabaseHelper.TABLE_ATTACHMENTS, null, null, null, null, null, "id ASC")) {
            while (c.moveToNext()) {
                list.add(readAttachment(c));
            }
        }
        return list;
    }

    public synchronized Map<Long, List<Attachment>> getAttachmentsGroupedByItem() {
        Map<Long, List<Attachment>> map = new HashMap<>();
        for (Attachment att : getAllAttachments()) {
            map.computeIfAbsent(att.itemId, k -> new ArrayList<>()).add(att);
        }
        return map;
    }

    public synchronized Attachment saveAttachment(Attachment att) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        if (att.uuid == null || att.uuid.isEmpty()) {
            att.uuid = UUID.randomUUID().toString();
        }
        if (att.createdAt <= 0) {
            att.createdAt = System.currentTimeMillis();
        }
        ContentValues cv = new ContentValues();
        cv.put("uuid", att.uuid);
        cv.put("item_id", att.itemId);
        cv.put("type", att.type.code);
        cv.put("display_name", att.displayName);
        cv.put("uri_or_path", att.uriOrPath);
        cv.put("mime_type", att.mimeType != null ? att.mimeType : "");
        cv.put("context_note", att.contextNote != null ? att.contextNote : "");
        cv.put("created_at", att.createdAt);

        if (att.id > 0) {
            db.update(AppDatabaseHelper.TABLE_ATTACHMENTS, cv, "id = ?", new String[]{String.valueOf(att.id)});
        } else {
            att.id = db.insert(AppDatabaseHelper.TABLE_ATTACHMENTS, null, cv);
        }
        return att;
    }

    public synchronized void replaceItemAttachments(long itemId, List<Attachment> desired) {
        List<Attachment> existing = getAttachmentsForItem(itemId);
        Map<String, Attachment> desiredByUuid = new HashMap<>();
        for (Attachment a : desired) {
            desiredByUuid.put(a.uuid, a);
        }
        for (Attachment old : existing) {
            if (!desiredByUuid.containsKey(old.uuid)) {
                AttachmentStorage.deleteInternalFileIfExists(appContext, old);
            }
        }
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(AppDatabaseHelper.TABLE_ATTACHMENTS, "item_id = ?", new String[]{String.valueOf(itemId)});
            for (Attachment att : desired) {
                att.id = 0;
                att.itemId = itemId;
                saveAttachment(att);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public synchronized List<ChecklistItem> getChecklistForItem(long itemId) {
        List<ChecklistItem> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.query(AppDatabaseHelper.TABLE_CHECKLISTS, null, "item_id = ?",
                new String[]{String.valueOf(itemId)}, null, null, "sort_order ASC, id ASC")) {
            while (c.moveToNext()) {
                list.add(readChecklist(c));
            }
        }
        return list;
    }

    public synchronized List<ChecklistItem> getAllChecklists() {
        List<ChecklistItem> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.query(AppDatabaseHelper.TABLE_CHECKLISTS, null, null, null, null, null, "item_id ASC, sort_order ASC, id ASC")) {
            while (c.moveToNext()) {
                list.add(readChecklist(c));
            }
        }
        return list;
    }

    public synchronized Map<Long, List<ChecklistItem>> getChecklistsGroupedByItem() {
        Map<Long, List<ChecklistItem>> map = new HashMap<>();
        for (ChecklistItem ci : getAllChecklists()) {
            map.computeIfAbsent(ci.itemId, k -> new ArrayList<>()).add(ci);
        }
        return map;
    }

    public synchronized ChecklistItem saveChecklistItem(ChecklistItem ci) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        if (ci.uuid == null || ci.uuid.isEmpty()) {
            ci.uuid = UUID.randomUUID().toString();
        }
        ContentValues cv = new ContentValues();
        cv.put("uuid", ci.uuid);
        cv.put("item_id", ci.itemId);
        cv.put("text", ci.text != null ? ci.text.trim() : "");
        cv.put("is_checked", ci.isChecked ? 1 : 0);
        cv.put("sort_order", ci.sortOrder);
        if (ci.id > 0) {
            db.update(AppDatabaseHelper.TABLE_CHECKLISTS, cv, "id = ?", new String[]{String.valueOf(ci.id)});
        } else {
            ci.id = db.insert(AppDatabaseHelper.TABLE_CHECKLISTS, null, cv);
        }
        return ci;
    }

    public synchronized void replaceItemChecklist(long itemId, List<ChecklistItem> desired) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(AppDatabaseHelper.TABLE_CHECKLISTS, "item_id = ?", new String[]{String.valueOf(itemId)});
            for (int i = 0; i < desired.size(); i++) {
                ChecklistItem ci = desired.get(i);
                ci.id = 0;
                ci.itemId = itemId;
                ci.sortOrder = i;
                saveChecklistItem(ci);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public synchronized void toggleChecklistItem(long checklistId, boolean checked) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("is_checked", checked ? 1 : 0);
        db.update(AppDatabaseHelper.TABLE_CHECKLISTS, cv, "id = ?", new String[]{String.valueOf(checklistId)});
    }

    public synchronized void addCompletionRecord(ReminderItem item, Tag tag, long completedAt, boolean wasEarly) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("item_uuid", item.uuid);
        cv.put("title", item.title);
        cv.put("tag_name", tag != null ? tag.name : "");
        cv.put("tag_color", tag != null ? tag.colorHex : 0);
        cv.put("completed_at", completedAt);
        cv.put("was_early", wasEarly ? 1 : 0);
        cv.put("was_repeating", item.repeatType != ReminderItem.RepeatType.NONE ? 1 : 0);
        db.insert(AppDatabaseHelper.TABLE_COMPLETIONS, null, cv);
    }

    public synchronized List<CompletionRecord> getCompletionRecords(String query) {
        List<CompletionRecord> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String where = null;
        String[] args = null;
        if (query != null && !query.trim().isEmpty()) {
            where = "LOWER(title) LIKE ?";
            args = new String[]{"%" + query.trim().toLowerCase() + "%"};
        }
        try (Cursor c = db.query(AppDatabaseHelper.TABLE_COMPLETIONS, null, where, args, null, null, "completed_at DESC")) {
            while (c.moveToNext()) {
                CompletionRecord r = new CompletionRecord();
                r.id = c.getLong(c.getColumnIndexOrThrow("id"));
                r.itemUuid = c.getString(c.getColumnIndexOrThrow("item_uuid"));
                r.title = c.getString(c.getColumnIndexOrThrow("title"));
                r.tagName = c.getString(c.getColumnIndexOrThrow("tag_name"));
                r.tagColor = c.getInt(c.getColumnIndexOrThrow("tag_color"));
                r.completedAt = c.getLong(c.getColumnIndexOrThrow("completed_at"));
                r.wasEarly = c.getInt(c.getColumnIndexOrThrow("was_early")) == 1;
                r.wasRepeating = c.getInt(c.getColumnIndexOrThrow("was_repeating")) == 1;
                list.add(r);
            }
        }
        return list;
    }

    public synchronized void clearHistory() {
        List<ReminderItem> completed = getCompletedItems(null, 0L);
        for (ReminderItem item : completed) {
            deleteItem(item.id);
        }
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete(AppDatabaseHelper.TABLE_COMPLETIONS, null, null);
    }

    public synchronized void replaceAllFromBackup(
            List<Tag> tags,
            List<ReminderItem> items,
            List<Attachment> attachments,
            List<ChecklistItem> checklists,
            List<CompletionRecord> completions
    ) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(AppDatabaseHelper.TABLE_CHECKLISTS, null, null);
            db.delete(AppDatabaseHelper.TABLE_ATTACHMENTS, null, null);
            db.delete(AppDatabaseHelper.TABLE_ITEMS, null, null);
            db.delete(AppDatabaseHelper.TABLE_TAGS, null, null);
            db.delete(AppDatabaseHelper.TABLE_COMPLETIONS, null, null);

            Map<Long, Long> tagIdMap = new HashMap<>();
            if (tags.isEmpty()) {
                AppDatabaseHelper.seedDefaultTags(db);
            } else {
                for (Tag t : tags) {
                    long oldId = t.id;
                    t.id = 0;
                    Tag saved = saveTag(t);
                    tagIdMap.put(oldId, saved.id);
                }
            }

            Map<Long, Long> itemIdMap = new HashMap<>();
            for (ReminderItem item : items) {
                long oldId = item.id;
                item.id = 0;
                if (item.tagId > 0 && tagIdMap.containsKey(item.tagId)) {
                    item.tagId = tagIdMap.get(item.tagId);
                } else if (item.tagId > 0) {
                    item.tagId = 0;
                }
                ReminderItem saved = saveItem(item);
                itemIdMap.put(oldId, saved.id);
            }

            for (Attachment att : attachments) {
                Long newItemId = itemIdMap.get(att.itemId);
                if (newItemId != null) {
                    att.id = 0;
                    att.itemId = newItemId;
                    saveAttachment(att);
                }
            }

            if (checklists != null) {
                for (ChecklistItem ci : checklists) {
                    Long newItemId = itemIdMap.get(ci.itemId);
                    if (newItemId != null) {
                        ci.id = 0;
                        ci.itemId = newItemId;
                        saveChecklistItem(ci);
                    }
                }
            }

            for (CompletionRecord rec : completions) {
                ContentValues cv = new ContentValues();
                cv.put("item_uuid", rec.itemUuid);
                cv.put("title", rec.title);
                cv.put("tag_name", rec.tagName);
                cv.put("tag_color", rec.tagColor);
                cv.put("completed_at", rec.completedAt);
                cv.put("was_early", rec.wasEarly ? 1 : 0);
                cv.put("was_repeating", rec.wasRepeating ? 1 : 0);
                db.insert(AppDatabaseHelper.TABLE_COMPLETIONS, null, cv);
            }

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public synchronized void mergeFromBackup(
            List<Tag> tags,
            List<ReminderItem> items,
            List<Attachment> attachments,
            List<ChecklistItem> checklists,
            List<CompletionRecord> completions
    ) {
        Map<String, Tag> existingTagsByName = new HashMap<>();
        for (Tag t : getAllTags()) {
            existingTagsByName.put(t.name.toLowerCase(), t);
        }
        Map<Long, Long> tagIdMap = new HashMap<>();
        for (Tag t : tags) {
            Tag match = existingTagsByName.get(t.name.toLowerCase());
            if (match != null) {
                tagIdMap.put(t.id, match.id);
            } else {
                long oldId = t.id;
                t.id = 0;
                t.uuid = UUID.randomUUID().toString();
                Tag saved = saveTag(t);
                tagIdMap.put(oldId, saved.id);
                existingTagsByName.put(saved.name.toLowerCase(), saved);
            }
        }

        Map<String, ReminderItem> existingByUuid = new HashMap<>();
        for (ReminderItem existing : getAllItems()) {
            existingByUuid.put(existing.uuid, existing);
        }

        Map<Long, Long> itemIdMap = new HashMap<>();
        for (ReminderItem item : items) {
            long oldId = item.id;
            if (item.tagId > 0 && tagIdMap.containsKey(item.tagId)) {
                item.tagId = tagIdMap.get(item.tagId);
            } else {
                item.tagId = 0;
            }
            ReminderItem existing = existingByUuid.get(item.uuid);
            if (existing != null) {
                item.id = existing.id;
                if (item.updatedAt >= existing.updatedAt) {
                    saveItem(item);
                }
                itemIdMap.put(oldId, existing.id);
            } else {
                item.id = 0;
                ReminderItem saved = saveItem(item);
                itemIdMap.put(oldId, saved.id);
            }
        }

        Map<String, Attachment> existingAttByUuid = new HashMap<>();
        for (Attachment a : getAllAttachments()) {
            existingAttByUuid.put(a.uuid, a);
        }
        for (Attachment att : attachments) {
            Long mappedItemId = itemIdMap.get(att.itemId);
            if (mappedItemId == null) continue;
            if (!existingAttByUuid.containsKey(att.uuid)) {
                att.id = 0;
                att.itemId = mappedItemId;
                saveAttachment(att);
            }
        }

        if (checklists != null) {
            Map<String, ChecklistItem> existingCheckByUuid = new HashMap<>();
            for (ChecklistItem ci : getAllChecklists()) {
                existingCheckByUuid.put(ci.uuid, ci);
            }
            for (ChecklistItem ci : checklists) {
                Long mappedItemId = itemIdMap.get(ci.itemId);
                if (mappedItemId == null) continue;
                if (!existingCheckByUuid.containsKey(ci.uuid)) {
                    ci.id = 0;
                    ci.itemId = mappedItemId;
                    saveChecklistItem(ci);
                }
            }
        }

        SQLiteDatabase db = dbHelper.getWritableDatabase();
        for (CompletionRecord rec : completions) {
            ContentValues cv = new ContentValues();
            cv.put("item_uuid", rec.itemUuid);
            cv.put("title", rec.title);
            cv.put("tag_name", rec.tagName);
            cv.put("tag_color", rec.tagColor);
            cv.put("completed_at", rec.completedAt);
            cv.put("was_early", rec.wasEarly ? 1 : 0);
            cv.put("was_repeating", rec.wasRepeating ? 1 : 0);
            db.insert(AppDatabaseHelper.TABLE_COMPLETIONS, null, cv);
        }
    }

    private ContentValues toItemValues(ReminderItem item) {
        ContentValues cv = new ContentValues();
        cv.put("uuid", item.uuid);
        cv.put("is_inbox", item.isInbox ? 1 : 0);
        cv.put("title", item.title);
        cv.put("notes", item.notes != null ? item.notes : "");
        cv.put("tag_id", item.tagId);
        cv.put("created_at", item.createdAt);
        cv.put("updated_at", item.updatedAt);
        cv.put("is_completed", item.isCompleted ? 1 : 0);
        cv.put("completed_at", item.completedAt);
        cv.put("next_trigger_at", item.nextTriggerAt);
        cv.put("hour_of_day", item.hourOfDay);
        cv.put("minute", item.minute);
        cv.put("repeat_type", item.repeatType.code);
        cv.put("repeat_days_mask", item.repeatDaysMask);
        cv.put("repeat_interval_days", item.repeatIntervalDays);
        cv.put("retry_interval_minutes", item.retryIntervalMinutes);
        cv.put("is_sticky", item.isSticky ? 1 : 0);
        cv.put("escalate_to_alarm", item.escalateToAlarm ? 1 : 0);
        cv.put("remind_on_unlock", item.remindOnUnlock ? 1 : 0);
        cv.put("retry_count", item.retryCount);
        cv.put("next_retry_at", item.nextRetryAt);
        cv.put("is_active_notification", item.isActiveNotification ? 1 : 0);
        cv.put("snoozed_until", item.snoozedUntil);
        return cv;
    }

    private ReminderItem readItem(Cursor c) {
        ReminderItem item = new ReminderItem();
        item.id = c.getLong(c.getColumnIndexOrThrow("id"));
        item.uuid = c.getString(c.getColumnIndexOrThrow("uuid"));
        item.isInbox = c.getInt(c.getColumnIndexOrThrow("is_inbox")) == 1;
        item.title = c.getString(c.getColumnIndexOrThrow("title"));
        item.notes = c.getString(c.getColumnIndexOrThrow("notes"));
        item.tagId = c.getLong(c.getColumnIndexOrThrow("tag_id"));
        item.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        item.updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"));
        item.isCompleted = c.getInt(c.getColumnIndexOrThrow("is_completed")) == 1;
        item.completedAt = c.getLong(c.getColumnIndexOrThrow("completed_at"));
        item.nextTriggerAt = c.getLong(c.getColumnIndexOrThrow("next_trigger_at"));
        item.hourOfDay = c.getInt(c.getColumnIndexOrThrow("hour_of_day"));
        item.minute = c.getInt(c.getColumnIndexOrThrow("minute"));
        item.repeatType = ReminderItem.RepeatType.fromCode(c.getInt(c.getColumnIndexOrThrow("repeat_type")));
        item.repeatDaysMask = c.getInt(c.getColumnIndexOrThrow("repeat_days_mask"));
        item.repeatIntervalDays = c.getInt(c.getColumnIndexOrThrow("repeat_interval_days"));
        item.retryIntervalMinutes = c.getInt(c.getColumnIndexOrThrow("retry_interval_minutes"));
        item.isSticky = c.getInt(c.getColumnIndexOrThrow("is_sticky")) == 1;
        item.escalateToAlarm = c.getInt(c.getColumnIndexOrThrow("escalate_to_alarm")) == 1;
        item.remindOnUnlock = c.getInt(c.getColumnIndexOrThrow("remind_on_unlock")) == 1;
        item.retryCount = c.getInt(c.getColumnIndexOrThrow("retry_count"));
        item.nextRetryAt = c.getLong(c.getColumnIndexOrThrow("next_retry_at"));
        item.isActiveNotification = c.getInt(c.getColumnIndexOrThrow("is_active_notification")) == 1;
        item.snoozedUntil = c.getLong(c.getColumnIndexOrThrow("snoozed_until"));
        return item;
    }

    private Attachment readAttachment(Cursor c) {
        Attachment att = new Attachment();
        att.id = c.getLong(c.getColumnIndexOrThrow("id"));
        att.uuid = c.getString(c.getColumnIndexOrThrow("uuid"));
        att.itemId = c.getLong(c.getColumnIndexOrThrow("item_id"));
        att.type = Attachment.Type.fromCode(c.getInt(c.getColumnIndexOrThrow("type")));
        att.displayName = c.getString(c.getColumnIndexOrThrow("display_name"));
        att.uriOrPath = c.getString(c.getColumnIndexOrThrow("uri_or_path"));
        att.mimeType = c.getString(c.getColumnIndexOrThrow("mime_type"));
        att.contextNote = c.getString(c.getColumnIndexOrThrow("context_note"));
        att.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        return att;
    }

    private ChecklistItem readChecklist(Cursor c) {
        ChecklistItem ci = new ChecklistItem();
        ci.id = c.getLong(c.getColumnIndexOrThrow("id"));
        ci.uuid = c.getString(c.getColumnIndexOrThrow("uuid"));
        ci.itemId = c.getLong(c.getColumnIndexOrThrow("item_id"));
        ci.text = c.getString(c.getColumnIndexOrThrow("text"));
        ci.isChecked = c.getInt(c.getColumnIndexOrThrow("is_checked")) == 1;
        ci.sortOrder = c.getInt(c.getColumnIndexOrThrow("sort_order"));
        return ci;
    }
}
