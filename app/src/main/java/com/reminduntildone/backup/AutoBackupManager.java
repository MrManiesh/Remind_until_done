package com.reminduntildone.backup;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import com.reminduntildone.data.SettingsStore;
import com.reminduntildone.model.AppSettings;

public final class AutoBackupManager {
    private static final String AUTO_BACKUP_FILENAME = "remind-until-done-auto-backup.zip";
    private static final long MIN_INTERVAL_MS = 23L * 60 * 60 * 1000L;

    private AutoBackupManager() {}

    public static boolean runIfDue(Context context) {
        AppSettings settings = SettingsStore.load(context);
        if (!settings.autoBackupEnabled || settings.autoBackupTreeUri == null || settings.autoBackupTreeUri.isEmpty()) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - settings.lastAutoBackupAt < MIN_INTERVAL_MS) {
            return false;
        }
        try {
            runNow(context);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static void runNow(Context context) throws Exception {
        AppSettings settings = SettingsStore.load(context);
        if (settings.autoBackupTreeUri == null || settings.autoBackupTreeUri.isEmpty()) {
            throw new IllegalStateException("No auto-backup folder selected");
        }
        Uri treeUri = Uri.parse(settings.autoBackupTreeUri);
        Uri targetFileUri = findOrCreateBackupFile(context.getContentResolver(), treeUri);
        BackupManager.exportZip(context, targetFileUri);

        settings.lastAutoBackupAt = System.currentTimeMillis();
        SettingsStore.save(context, settings);
    }

    private static Uri findOrCreateBackupFile(ContentResolver cr, Uri treeUri) throws Exception {
        String parentDocId = DocumentsContract.getTreeDocumentId(treeUri);
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId);
        String[] proj = new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
        };

        try (Cursor c = cr.query(childrenUri, proj, null, null, null)) {
            if (c != null) {
                while (c.moveToNext()) {
                    String docId = c.getString(0);
                    String name = c.getString(1);
                    if (AUTO_BACKUP_FILENAME.equals(name)) {
                        return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId);
                    }
                }
            }
        }

        Uri parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId);
        Uri created = DocumentsContract.createDocument(
                cr,
                parentDocUri,
                "application/zip",
                AUTO_BACKUP_FILENAME
        );
        if (created == null) {
            throw new IllegalStateException("Could not create backup file in selected folder");
        }
        return created;
    }
}
