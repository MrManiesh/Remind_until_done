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
        try {
            if (att.type == Attachment.Type.WEB_LINK) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(att.uriOrPath));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(i);
                return;
            }

            Uri targetUri;
            if (att.type == Attachment.Type.INTERNAL_COPY) {
                targetUri = AttachmentFileProvider.uriForStoredName(att.uriOrPath);
            } else {
                targetUri = Uri.parse(att.uriOrPath);
            }

            String mime = (att.mimeType != null && !att.mimeType.isEmpty())
                    ? att.mimeType
                    : "*/*";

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
