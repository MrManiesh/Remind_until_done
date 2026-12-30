package com.reminduntildone.provider;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import com.reminduntildone.data.AttachmentStorage;

import java.io.File;
import java.io.FileNotFoundException;

public class AttachmentFileProvider extends ContentProvider {
    public static final String AUTHORITY = "com.reminduntildone.files";

    public static Uri uriForStoredName(String storedName) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath("attachments")
                .appendPath(storedName)
                .build();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    private File resolveFile(Uri uri) throws FileNotFoundException {
        if (getContext() == null) throw new FileNotFoundException("No context");
        java.util.List<String> segments = uri.getPathSegments();
        if (segments.size() != 2 || !"attachments".equals(segments.get(0))) {
            throw new FileNotFoundException("Invalid path");
        }
        String fileName = segments.get(1);
        File f = AttachmentStorage.getInternalFile(getContext(), fileName);
        if (f == null || !f.exists() || !f.isFile()) {
            throw new FileNotFoundException("File not found: " + fileName);
        }
        return f;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File file;
        try {
            file = resolveFile(uri);
        } catch (FileNotFoundException e) {
            return null;
        }
        String[] cols = projection != null
                ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) {
                String name = file.getName();
                int idx = name.indexOf('_');
                row[i] = (idx > 0 && idx + 1 < name.length()) ? name.substring(idx + 1) : name;
            } else if (OpenableColumns.SIZE.equals(cols[i])) {
                row[i] = file.length();
            } else {
                row[i] = null;
            }
        }
        cursor.addRow(row);
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        String last = uri.getLastPathSegment();
        if (last != null) {
            int dot = last.lastIndexOf('.');
            if (dot >= 0 && dot + 1 < last.length()) {
                String mime = MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(last.substring(dot + 1).toLowerCase());
                if (mime != null) return mime;
            }
        }
        return "application/octet-stream";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) {
            throw new FileNotFoundException("Read-only provider");
        }
        File file = resolveFile(uri);
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Read-only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only");
    }
}
