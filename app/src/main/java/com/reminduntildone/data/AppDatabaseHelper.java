package com.reminduntildone.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.UUID;

public class AppDatabaseHelper extends SQLiteOpenHelper {
    public static final String DB_NAME = "remind_until_done.db";
    public static final int DB_VERSION = 2;

    public static final String TABLE_TAGS = "tags";
    public static final String TABLE_ITEMS = "items";
    public static final String TABLE_ATTACHMENTS = "attachments";
    public static final String TABLE_CHECKLISTS = "checklist_items";
    public static final String TABLE_COMPLETIONS = "completion_history";

    public AppDatabaseHelper(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_TAGS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "uuid TEXT NOT NULL UNIQUE,"
                + "name TEXT NOT NULL,"
                + "color_hex INTEGER NOT NULL"
                + ")");

        db.execSQL("CREATE TABLE " + TABLE_ITEMS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "uuid TEXT NOT NULL UNIQUE,"
                + "is_inbox INTEGER NOT NULL DEFAULT 1,"
                + "title TEXT NOT NULL,"
                + "notes TEXT NOT NULL DEFAULT '',"
                + "tag_id INTEGER NOT NULL DEFAULT 0,"
                + "created_at INTEGER NOT NULL,"
                + "updated_at INTEGER NOT NULL,"
                + "is_completed INTEGER NOT NULL DEFAULT 0,"
                + "completed_at INTEGER NOT NULL DEFAULT 0,"
                + "next_trigger_at INTEGER NOT NULL DEFAULT 0,"
                + "hour_of_day INTEGER NOT NULL DEFAULT 9,"
                + "minute INTEGER NOT NULL DEFAULT 0,"
                + "repeat_type INTEGER NOT NULL DEFAULT 0,"
                + "repeat_days_mask INTEGER NOT NULL DEFAULT 0,"
                + "repeat_interval_days INTEGER NOT NULL DEFAULT 14,"
                + "retry_interval_minutes INTEGER NOT NULL DEFAULT -1,"
                + "is_sticky INTEGER NOT NULL DEFAULT 0,"
                + "escalate_to_alarm INTEGER NOT NULL DEFAULT 0,"
                + "remind_on_unlock INTEGER NOT NULL DEFAULT 0,"
                + "retry_count INTEGER NOT NULL DEFAULT 0,"
                + "next_retry_at INTEGER NOT NULL DEFAULT 0,"
                + "is_active_notification INTEGER NOT NULL DEFAULT 0,"
                + "snoozed_until INTEGER NOT NULL DEFAULT 0"
                + ")");

        db.execSQL("CREATE TABLE " + TABLE_ATTACHMENTS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "uuid TEXT NOT NULL UNIQUE,"
                + "item_id INTEGER NOT NULL,"
                + "type INTEGER NOT NULL,"
                + "display_name TEXT NOT NULL,"
                + "uri_or_path TEXT NOT NULL,"
                + "mime_type TEXT NOT NULL DEFAULT '',"
                + "context_note TEXT NOT NULL DEFAULT '',"
                + "created_at INTEGER NOT NULL,"
                + "FOREIGN KEY(item_id) REFERENCES " + TABLE_ITEMS + "(id) ON DELETE CASCADE"
                + ")");

        db.execSQL("CREATE TABLE " + TABLE_CHECKLISTS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "uuid TEXT NOT NULL UNIQUE,"
                + "item_id INTEGER NOT NULL,"
                + "text TEXT NOT NULL,"
                + "is_checked INTEGER NOT NULL DEFAULT 0,"
                + "sort_order INTEGER NOT NULL DEFAULT 0,"
                + "FOREIGN KEY(item_id) REFERENCES " + TABLE_ITEMS + "(id) ON DELETE CASCADE"
                + ")");

        db.execSQL("CREATE TABLE " + TABLE_COMPLETIONS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "item_uuid TEXT NOT NULL,"
                + "title TEXT NOT NULL,"
                + "tag_name TEXT NOT NULL DEFAULT '',"
                + "tag_color INTEGER NOT NULL DEFAULT 0,"
                + "completed_at INTEGER NOT NULL,"
                + "was_early INTEGER NOT NULL DEFAULT 0,"
                + "was_repeating INTEGER NOT NULL DEFAULT 0"
                + ")");

        db.execSQL("CREATE INDEX idx_items_state ON " + TABLE_ITEMS + "(is_completed, is_inbox, next_trigger_at)");
        db.execSQL("CREATE INDEX idx_attachments_item ON " + TABLE_ATTACHMENTS + "(item_id)");
        db.execSQL("CREATE INDEX idx_checklists_item ON " + TABLE_CHECKLISTS + "(item_id)");

        seedDefaultTags(db);
    }

    public static void seedDefaultTags(SQLiteDatabase db) {
        insertDefaultTag(db, "Idea", 0xFFFF5A36); // Coral Orange
        insertDefaultTag(db, "Task", 0xFF12B896); // Mint Teal
        insertDefaultTag(db, "Read", 0xFFF59E0B); // Warm Amber
    }

    private static void insertDefaultTag(SQLiteDatabase db, String name, int colorHex) {
        ContentValues cv = new ContentValues();
        cv.put("uuid", UUID.randomUUID().toString());
        cv.put("name", name);
        cv.put("color_hex", colorHex);
        db.insert(TABLE_TAGS, null, cv);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE " + TABLE_ITEMS + " ADD COLUMN repeat_interval_days INTEGER NOT NULL DEFAULT 14");
            db.execSQL("ALTER TABLE " + TABLE_ITEMS + " ADD COLUMN escalate_to_alarm INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE " + TABLE_ITEMS + " ADD COLUMN remind_on_unlock INTEGER NOT NULL DEFAULT 0");
            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_CHECKLISTS + " ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "uuid TEXT NOT NULL UNIQUE,"
                    + "item_id INTEGER NOT NULL,"
                    + "text TEXT NOT NULL,"
                    + "is_checked INTEGER NOT NULL DEFAULT 0,"
                    + "sort_order INTEGER NOT NULL DEFAULT 0,"
                    + "FOREIGN KEY(item_id) REFERENCES " + TABLE_ITEMS + "(id) ON DELETE CASCADE"
                    + ")");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_checklists_item ON " + TABLE_CHECKLISTS + "(item_id)");
        }
    }
}
