package com.reminduntildone.backup;

import android.content.Context;
import android.net.Uri;

import com.reminduntildone.alarm.AlarmScheduler;
import com.reminduntildone.data.AttachmentStorage;
import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.data.SettingsStore;
import com.reminduntildone.logic.BackupJsonCodec;
import com.reminduntildone.model.Attachment;
import com.reminduntildone.model.ChecklistItem;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class BackupManager {
    private static final String ENTRY_JSON = "backup.json";
    private static final String ENTRY_ATTACH_PREFIX = "attachments/";

    public static final class RestoreResult {
        public final int itemsCount;
        public final int tagsCount;
        public final int attachmentsCount;

        public RestoreResult(int itemsCount, int tagsCount, int attachmentsCount) {
            this.itemsCount = itemsCount;
            this.tagsCount = tagsCount;
            this.attachmentsCount = attachmentsCount;
        }
    }

    private BackupManager() {}

    public static void exportZip(Context context, Uri destinationUri) throws Exception {
        ReminderRepository repo = ReminderRepository.getInstance(context);
        BackupJsonCodec.BackupBundle bundle = new BackupJsonCodec.BackupBundle();
        bundle.settings = SettingsStore.load(context);
        bundle.tags = repo.getAllTags();
        bundle.items = repo.getAllItems();
        bundle.attachments = repo.getAllAttachments();
        bundle.checklists = repo.getAllChecklists();
        bundle.completions = repo.getCompletionRecords(null);

        String json = BackupJsonCodec.encode(bundle);

        try (OutputStream rawOut = context.getContentResolver().openOutputStream(destinationUri)) {
            if (rawOut == null) {
                throw new IOException("Cannot open export file for writing");
            }
            try (ZipOutputStream zos = new ZipOutputStream(rawOut)) {
                zos.putNextEntry(new ZipEntry(ENTRY_JSON));
                zos.write(json.getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();

                byte[] buf = new byte[8192];
                for (Attachment att : bundle.attachments) {
                    if (att.type == Attachment.Type.INTERNAL_COPY) {
                        File f = AttachmentStorage.getInternalFile(context, att.uriOrPath);
                        if (f != null && f.exists() && f.isFile()) {
                            zos.putNextEntry(new ZipEntry(ENTRY_ATTACH_PREFIX + f.getName()));
                            try (FileInputStream fis = new FileInputStream(f)) {
                                int len;
                                while ((len = fis.read(buf)) != -1) {
                                    zos.write(buf, 0, len);
                                }
                            }
                            zos.closeEntry();
                        }
                    }
                }
                zos.finish();
            }
        }
    }

    public static RestoreResult importBackup(Context context, Uri sourceUri, boolean replaceExisting) throws Exception {
        byte[] rawBytes;
        try (InputStream is = context.getContentResolver().openInputStream(sourceUri)) {
            if (is == null) throw new IOException("Cannot open backup file");
            rawBytes = readAllBytes(is);
        }

        String jsonText = null;
        File attachDir = AttachmentStorage.getAttachmentsDir(context);

        if (isZipHeader(rawBytes)) {
            // First validate backup.json exists before mutating anything
            try (InputStream is = context.getContentResolver().openInputStream(sourceUri);
                 ZipInputStream zis = new ZipInputStream(is)) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (ENTRY_JSON.equals(entry.getName())) {
                        jsonText = new String(readAllBytes(zis), StandardCharsets.UTF_8);
                        break;
                    }
                }
            }
            if (jsonText == null) {
                throw new IOException("Invalid backup ZIP: missing backup.json");
            }
            BackupJsonCodec.BackupBundle bundle = BackupJsonCodec.decode(jsonText);

            if (replaceExisting) {
                File[] existingFiles = attachDir.listFiles();
                if (existingFiles != null) {
                    for (File f : existingFiles) {
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            }

            try (InputStream is = context.getContentResolver().openInputStream(sourceUri);
                 ZipInputStream zis = new ZipInputStream(is)) {
                ZipEntry entry;
                byte[] buf = new byte[8192];
                while ((entry = zis.getNextEntry()) != null) {
                    String name = entry.getName();
                    if (!entry.isDirectory() && name.startsWith(ENTRY_ATTACH_PREFIX)) {
                        String fileName = name.substring(ENTRY_ATTACH_PREFIX.length());
                        if (!fileName.isEmpty() && !fileName.contains("..") && !fileName.contains("/")) {
                            File outFile = new File(attachDir, fileName);
                            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                                int len;
                                while ((len = zis.read(buf)) != -1) {
                                    fos.write(buf, 0, len);
                                }
                            }
                        }
                    }
                }
            }
            applyBundle(context, bundle, replaceExisting);
            return new RestoreResult(bundle.items.size(), bundle.tags.size(), bundle.attachments.size());
        } else {
            jsonText = new String(rawBytes, StandardCharsets.UTF_8);
            BackupJsonCodec.BackupBundle bundle = BackupJsonCodec.decode(jsonText);
            applyBundle(context, bundle, replaceExisting);
            return new RestoreResult(bundle.items.size(), bundle.tags.size(), bundle.attachments.size());
        }
    }

    private static void applyBundle(Context context, BackupJsonCodec.BackupBundle bundle, boolean replaceExisting) {
        ReminderRepository repo = ReminderRepository.getInstance(context);
        if (replaceExisting) {
            for (com.reminduntildone.model.ReminderItem old : repo.getAllItems()) {
                AlarmScheduler.cancelAllAlarmsForItem(context, old.id);
            }
            repo.replaceAllFromBackup(bundle.tags, bundle.items, bundle.attachments, bundle.checklists, bundle.completions);
            SettingsStore.save(context, bundle.settings);
        } else {
            repo.mergeFromBackup(bundle.tags, bundle.items, bundle.attachments, bundle.checklists, bundle.completions);
        }
        AlarmScheduler.rescheduleAll(context, false);
    }

    private static boolean isZipHeader(byte[] bytes) {
        return bytes.length >= 4 && bytes[0] == 'P' && bytes[1] == 'K';
    }

    private static byte[] readAllBytes(InputStream is) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int len;
        while ((len = is.read(buf)) != -1) {
            bos.write(buf, 0, len);
        }
        return bos.toByteArray();
    }
}
