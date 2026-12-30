package com.reminduntildone.ui;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.reminduntildone.model.Attachment;
import com.reminduntildone.provider.AttachmentFileProvider;

public final class AttachmentOpener {
    private AttachmentOpener() {}

    public static void open(Context context, Attachment att) {
        if (att == null) return;
        if (att.type == Attachment.Type.WEB_LINK) {
            openExternal(context, att);
            return;
        }
        String mime = att.mimeType != null ? att.mimeType.toLowerCase() : "";
        String name = att.displayName != null ? att.displayName.toLowerCase() : "";
        boolean supportsBuiltinPreview = mime.startsWith("image/")
                || mime.startsWith("text/")
                || mime.equals("application/pdf")
                || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png")
                || name.endsWith(".txt") || name.endsWith(".md") || name.endsWith(".pdf");

        if (supportsBuiltinPreview && att.itemId > 0) {
            Intent viewer = new Intent(context, AttachmentViewerActivity.class);
            viewer.putExtra(AttachmentViewerActivity.EXTRA_ITEM_ID, att.itemId);
            viewer.putExtra(AttachmentViewerActivity.EXTRA_ATTACHMENT_UUID, att.uuid);
            viewer.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(viewer);
        } else {
            openExternal(context, att);
        }
    }

    public static void openExternal(Context context, Attachment att) {
        if (att == null) return;
        try {
            if (att.type == Attachment.Type.WEB_LINK) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(att.uriOrPath));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(i);
                return;
            }

            Uri targetUri = att.type == Attachment.Type.INTERNAL_COPY
                    ? AttachmentFileProvider.uriForStoredName(att.uriOrPath)
                    : Uri.parse(att.uriOrPath);

            String mime = (att.mimeType != null && !att.mimeType.isEmpty()) ? att.mimeType : "*/*";

            Intent view = new Intent(Intent.ACTION_VIEW);
            view.setDataAndType(targetUri, mime);
            view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(Intent.createChooser(view, "Open attachment"));
        } catch (SecurityException e) {
            Toast.makeText(context,
                    "Original file is no longer accessible (moved or permission expired).",
                    Toast.LENGTH_LONG).show();
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context,
                    "No app installed to open this file type.",
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(context,
                    "Could not open attachment: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }
}
