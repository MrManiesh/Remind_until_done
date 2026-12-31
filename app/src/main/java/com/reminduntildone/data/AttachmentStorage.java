package com.reminduntildone.data;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import com.reminduntildone.model.Attachment;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AttachmentStorage {
    private static final String DIR_ATTACHMENTS = "attachments";
    private static final Pattern URL_PATTERN = Pattern.compile("(https?://[^\\s<>\"']+)");

    private AttachmentStorage() {}

    public static File getAttachmentsDir(Context context) {
        File dir = new File(context.getApplicationContext().getFilesDir(), DIR_ATTACHMENTS);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static File getInternalFile(Context context, String storedName) {
        if (storedName == null || storedName.contains("..") || storedName.contains("/")) {
            return null;
        }
        return new File(getAttachmentsDir(context), storedName);
    }

    public static void deleteInternalFileIfExists(Context context, Attachment attachment) {
        if (attachment != null && attachment.type == Attachment.Type.INTERNAL_COPY) {
            File file = getInternalFile(context, attachment.uriOrPath);
            if (file != null && file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
    }

    public static String queryDisplayName(Context context, Uri uri) {
        ContentResolver cr = context.getContentResolver();
        try (Cursor cursor = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String name = cursor.getString(idx);
                    if (name != null && !name.trim().isEmpty()) {
                        return name.trim();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        String last = uri.getLastPathSegment();
        return (last != null && !last.trim().isEmpty()) ? last.trim() : "Attachment";
    }

    public static long queryFileSizeBytes(Context context, Uri uri) {
        ContentResolver cr = context.getContentResolver();
        try (Cursor cursor = cr.query(uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (idx >= 0 && !cursor.isNull(idx)) {
                    return cursor.getLong(idx);
                }
            }
        } catch (Exception ignored) {
        }
        return -1L;
    }

    public static String formatSize(long bytes) {
        if (bytes < 0) return "";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    public static boolean isImage(Attachment att) {
        if (att == null) return false;
        String m = att.mimeType != null ? att.mimeType.toLowerCase(Locale.US) : "";
        String n = att.displayName != null ? att.displayName.toLowerCase(Locale.US) : "";
        return m.startsWith("image/") || n.endsWith(".jpg") || n.endsWith(".jpeg")
                || n.endsWith(".png") || n.endsWith(".webp") || n.endsWith(".gif");
    }

    public static boolean isVideo(Attachment att) {
        if (att == null) return false;
        String m = att.mimeType != null ? att.mimeType.toLowerCase(Locale.US) : "";
        String n = att.displayName != null ? att.displayName.toLowerCase(Locale.US) : "";
        return m.startsWith("video/") || n.endsWith(".mp4") || n.endsWith(".mkv")
                || n.endsWith(".webm") || n.endsWith(".3gp") || n.endsWith(".mov");
    }

    public static boolean isAudio(Attachment att) {
        if (att == null) return false;
        String m = att.mimeType != null ? att.mimeType.toLowerCase(Locale.US) : "";
        String n = att.displayName != null ? att.displayName.toLowerCase(Locale.US) : "";
        return m.startsWith("audio/") || n.endsWith(".m4a") || n.endsWith(".aac")
                || n.endsWith(".mp3") || n.endsWith(".ogg") || n.endsWith(".wav");
    }

    public static boolean isPdf(Attachment att) {
        if (att == null) return false;
        String m = att.mimeType != null ? att.mimeType.toLowerCase(Locale.US) : "";
        String n = att.displayName != null ? att.displayName.toLowerCase(Locale.US) : "";
        return m.equals("application/pdf") || n.endsWith(".pdf");
    }

    public static boolean isText(Attachment att) {
        if (att == null) return false;
        String m = att.mimeType != null ? att.mimeType.toLowerCase(Locale.US) : "";
        String n = att.displayName != null ? att.displayName.toLowerCase(Locale.US) : "";
        return m.startsWith("text/") || n.endsWith(".txt") || n.endsWith(".md") || n.endsWith(".json");
    }

    public static String resolveMimeType(Context context, Uri uri, String displayName) {
        String mime = context.getContentResolver().getType(uri);
        if (mime != null && !mime.isEmpty()) return mime;
        if (displayName != null) {
            int dot = displayName.lastIndexOf('.');
            if (dot >= 0 && dot + 1 < displayName.length()) {
                String ext = displayName.substring(dot + 1).toLowerCase();
                String guessed = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                if (guessed != null) return guessed;
            }
        }
        return "application/octet-stream";
    }

    public static Attachment createFromUri(
            Context context,
            Uri uri,
            boolean saveInternalCopy,
            String contextNote
    ) throws IOException {
        String displayName = queryDisplayName(context, uri);
        String mimeType = resolveMimeType(context, uri, displayName);

        Attachment att = new Attachment();
        att.uuid = UUID.randomUUID().toString();
        att.displayName = displayName;
        att.mimeType = mimeType;
        att.contextNote = contextNote != null ? contextNote.trim() : "";
        att.createdAt = System.currentTimeMillis();

        if (saveInternalCopy) {
            String safeBase = displayName.replaceAll("[^a-zA-Z0-9._-]", "_");
            if (!safeBase.contains(".") && mimeType != null && mimeType.contains("/")) {
                String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType);
                if (ext != null && !ext.isEmpty()) {
                    safeBase = safeBase + "." + ext;
                }
            }
            if (safeBase.length() > 64) {
                safeBase = safeBase.substring(safeBase.length() - 64);
            }
            String storedName = att.uuid + "_" + safeBase;
            File outFile = new File(getAttachmentsDir(context), storedName);
            try (InputStream in = context.getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(outFile)) {
                if (in == null) {
                    throw new IOException("Unable to read selected file");
                }
                byte[] buf = new byte[8192];
                int len;
                while ((len = in.read(buf)) != -1) {
                    out.write(buf, 0, len);
                }
                out.flush();
            }
            att.type = Attachment.Type.INTERNAL_COPY;
            att.uriOrPath = storedName;
        } else {
            try {
                context.getContentResolver().takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                );
            } catch (Exception ignored) {
                // Some providers (e.g. share intents) do not support persistable permissions
            }
            att.type = Attachment.Type.LOCAL_REFERENCE;
            att.uriOrPath = uri.toString();
        }
        return att;
    }

    public static Attachment createWebLink(String url, String title, String contextNote) {
        Attachment att = new Attachment();
        att.uuid = UUID.randomUUID().toString();
        String cleanUrl = url.trim();
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            cleanUrl = "https://" + cleanUrl;
        }
        att.type = Attachment.Type.WEB_LINK;
        att.uriOrPath = cleanUrl;
        att.displayName = (title != null && !title.trim().isEmpty()) ? title.trim() : cleanUrl;
        att.mimeType = "text/uri-list";
        att.contextNote = contextNote != null ? contextNote.trim() : "";
        att.createdAt = System.currentTimeMillis();
        return att;
    }

    public static String extractFirstUrl(String text) {
        if (text == null) return null;
        Matcher m = URL_PATTERN.matcher(text);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }
}
