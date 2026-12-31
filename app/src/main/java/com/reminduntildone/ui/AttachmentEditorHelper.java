package com.reminduntildone.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import com.reminduntildone.R;
import com.reminduntildone.data.AttachmentStorage;
import com.reminduntildone.model.Attachment;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

public final class AttachmentEditorHelper {
    public interface OnAttachmentCreated {
        void onCreated(Attachment attachment);
    }

    public interface OnContextUpdated {
        void onUpdated(String newContext);
    }

    private AttachmentEditorHelper() {}

    public static void promptForPickedFile(Context ctx, Uri uri, OnAttachmentCreated listener) {
        String name = AttachmentStorage.queryDisplayName(ctx, uri);
        long sizeBytes = AttachmentStorage.queryFileSizeBytes(ctx, uri);
        String sizeStr = AttachmentStorage.formatSize(sizeBytes);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiTheme.dp(ctx, 20);
        root.setPadding(pad, UiTheme.dp(ctx, 12), pad, UiTheme.dp(ctx, 4));

        TextView fileTv = new TextView(ctx);
        fileTv.setText(name);
        fileTv.setTextSize(15f);
        fileTv.setTextColor(UiTheme.textPrimary(ctx));
        root.addView(fileTv);

        if (!sizeStr.isEmpty()) {
            TextView sizeTv = new TextView(ctx);
            sizeTv.setText(ctx.getString(R.string.att_size_hint, sizeStr));
            sizeTv.setTextSize(12.5f);
            sizeTv.setTextColor(UiTheme.textSecondary(ctx));
            root.addView(sizeTv);
        }

        RadioGroup rg = new RadioGroup(ctx);
        LinearLayout.LayoutParams rgLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rgLp.topMargin = UiTheme.dp(ctx, 12);
        rg.setLayoutParams(rgLp);

        RadioButton rbCopy = new RadioButton(ctx);
        rbCopy.setId(101);
        rbCopy.setText(ctx.getString(R.string.att_copy_opt));
        rbCopy.setChecked(true);
        rg.addView(rbCopy);

        RadioButton rbRef = new RadioButton(ctx);
        rbRef.setId(102);
        rbRef.setText(ctx.getString(R.string.att_ref_opt));
        rg.addView(rbRef);
        root.addView(rg);

        EditText contextEt = new EditText(ctx);
        contextEt.setHint(ctx.getString(R.string.att_ctx_hint));
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        etLp.topMargin = UiTheme.dp(ctx, 12);
        root.addView(contextEt, etLp);

        new AlertDialog.Builder(ctx)
                .setTitle(R.string.att_dialog_title)
                .setView(root)
                .setPositiveButton(R.string.att_btn_attach, (d, w) -> {
                    boolean copy = rg.getCheckedRadioButtonId() == 101;
                    String note = contextEt.getText().toString().trim();
                    try {
                        Attachment att = AttachmentStorage.createFromUri(ctx, uri, copy, note);
                        listener.onCreated(att);
                    } catch (Exception e) {
                        Toast.makeText(ctx, e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    public static void promptAddWebLink(Context ctx, OnAttachmentCreated listener) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiTheme.dp(ctx, 20);
        root.setPadding(pad, UiTheme.dp(ctx, 12), pad, UiTheme.dp(ctx, 4));

        EditText urlEt = new EditText(ctx);
        urlEt.setHint(ctx.getString(R.string.att_link_url_hint));
        urlEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        root.addView(urlEt);

        EditText titleEt = new EditText(ctx);
        titleEt.setHint(ctx.getString(R.string.att_link_label_hint));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiTheme.dp(ctx, 8);
        root.addView(titleEt, lp);

        EditText contextEt = new EditText(ctx);
        contextEt.setHint(ctx.getString(R.string.att_link_ctx_hint));
        root.addView(contextEt, lp);

        new AlertDialog.Builder(ctx)
                .setTitle(R.string.att_link_title)
                .setView(root)
                .setPositiveButton(R.string.att_btn_attach, (d, w) -> {
                    String url = urlEt.getText().toString().trim();
                    if (url.isEmpty()) {
                        return;
                    }
                    Attachment att = AttachmentStorage.createWebLink(
                            url,
                            titleEt.getText().toString().trim(),
                            contextEt.getText().toString().trim()
                    );
                    listener.onCreated(att);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    public static void promptEditContext(Context ctx, Attachment att, OnContextUpdated listener) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiTheme.dp(ctx, 20);
        root.setPadding(pad, UiTheme.dp(ctx, 12), pad, UiTheme.dp(ctx, 4));

        EditText contextEt = new EditText(ctx);
        contextEt.setHint(ctx.getString(R.string.att_ctx_dialog_hint));
        contextEt.setText(att.contextNote != null ? att.contextNote : "");
        root.addView(contextEt);

        new AlertDialog.Builder(ctx)
                .setTitle(R.string.att_ctx_dialog_title)
                .setView(root)
                .setPositiveButton(R.string.btn_save, (d, w) -> listener.onUpdated(contextEt.getText().toString().trim()))
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    public static void promptCapturedMedia(Context ctx, File captureFile, String mimeType, OnAttachmentCreated listener) {
        if (captureFile == null || !captureFile.exists() || captureFile.length() <= 0) {
            return;
        }
        String sizeStr = AttachmentStorage.formatSize(captureFile.length());

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiTheme.dp(ctx, 20);
        root.setPadding(pad, UiTheme.dp(ctx, 12), pad, UiTheme.dp(ctx, 4));

        TextView fileTv = new TextView(ctx);
        fileTv.setText(captureFile.getName());
        fileTv.setTextSize(15f);
        fileTv.setTextColor(UiTheme.textPrimary(ctx));
        root.addView(fileTv);

        if (!sizeStr.isEmpty()) {
            TextView sizeTv = new TextView(ctx);
            sizeTv.setText(ctx.getString(R.string.att_size_hint, sizeStr));
            sizeTv.setTextSize(12.5f);
            sizeTv.setTextColor(UiTheme.textSecondary(ctx));
            root.addView(sizeTv);
        }

        EditText contextEt = new EditText(ctx);
        contextEt.setHint(ctx.getString(R.string.att_ctx_hint));
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        etLp.topMargin = UiTheme.dp(ctx, 12);
        root.addView(contextEt, etLp);

        new AlertDialog.Builder(ctx)
                .setTitle(R.string.att_dialog_title)
                .setView(root)
                .setPositiveButton(R.string.att_btn_attach, (d, w) -> {
                    String attUuid = UUID.randomUUID().toString();
                    String storedName = attUuid + "_" + captureFile.getName();
                    File dest = new File(AttachmentStorage.getAttachmentsDir(ctx), storedName);
                    try (FileInputStream in = new FileInputStream(captureFile);
                         java.io.FileOutputStream out = new java.io.FileOutputStream(dest)) {
                        byte[] buf = new byte[8192];
                        int len;
                        while ((len = in.read(buf)) != -1) {
                            out.write(buf, 0, len);
                        }
                        out.flush();
                    } catch (Exception e) {
                        Toast.makeText(ctx, e.getMessage(), Toast.LENGTH_LONG).show();
                        return;
                    } finally {
                        //noinspection ResultOfMethodCallIgnored
                        captureFile.delete();
                    }
                    Attachment att = new Attachment();
                    att.uuid = attUuid;
                    att.type = Attachment.Type.INTERNAL_COPY;
                    att.displayName = captureFile.getName();
                    att.uriOrPath = storedName;
                    att.mimeType = mimeType;
                    att.contextNote = contextEt.getText().toString().trim();
                    att.createdAt = System.currentTimeMillis();
                    listener.onCreated(att);
                })
                .setNegativeButton(R.string.btn_cancel, (d, w) -> {
                    //noinspection ResultOfMethodCallIgnored
                    captureFile.delete();
                })
                .show();
    }

    public static void promptRecordVoiceMemo(Activity activity, OnAttachmentCreated listener) {
        String attUuid = UUID.randomUUID().toString();
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String displayName = "Voice_Memo_" + stamp + ".m4a";
        String storedName = attUuid + "_" + displayName;
        File outFile = new File(AttachmentStorage.getAttachmentsDir(activity), storedName);

        final MediaRecorder recorder = Build.VERSION.SDK_INT >= 31
                ? new MediaRecorder(activity)
                : new MediaRecorder();
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioEncodingBitRate(96000);
            recorder.setAudioSamplingRate(44100);
            recorder.setOutputFile(outFile.getAbsolutePath());
            recorder.prepare();
            recorder.start();
        } catch (Exception e) {
            try {
                recorder.release();
            } catch (Exception ignored) {}
            if (outFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                outFile.delete();
            }
            Toast.makeText(activity, activity.getString(R.string.voice_err_start), Toast.LENGTH_LONG).show();
            return;
        }

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiTheme.dp(activity, 20);
        root.setPadding(pad, UiTheme.dp(activity, 14), pad, UiTheme.dp(activity, 4));

        TextView statusTv = new TextView(activity);
        statusTv.setText(activity.getString(R.string.voice_recording, "00:00"));
        statusTv.setTextSize(16f);
        statusTv.setGravity(Gravity.CENTER);
        statusTv.setTextColor(UiTheme.primary(activity));
        root.addView(statusTv);

        EditText noteEt = new EditText(activity);
        noteEt.setHint(R.string.voice_ctx_hint);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        np.topMargin = UiTheme.dp(activity, 14);
        root.addView(noteEt, np);

        final long startMs = System.currentTimeMillis();
        final Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] active = {true};
        Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (!active[0]) return;
                long secs = Math.max(0L, (System.currentTimeMillis() - startMs) / 1000L);
                String t = String.format(Locale.US, "%02d:%02d", secs / 60, secs % 60);
                statusTv.setText(activity.getString(R.string.voice_recording, t));
                handler.postDelayed(this, 500L);
            }
        };
        handler.post(tick);

        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle(R.string.voice_dialog_title)
                .setView(root)
                .setCancelable(false)
                .setPositiveButton(R.string.voice_stop_attach, (d, w) -> {
                    active[0] = false;
                    handler.removeCallbacksAndMessages(null);
                    try {
                        recorder.stop();
                    } catch (Exception ignored) {
                    } finally {
                        recorder.release();
                    }
                    if (outFile.exists() && outFile.length() > 0) {
                        Attachment att = new Attachment();
                        att.uuid = attUuid;
                        att.type = Attachment.Type.INTERNAL_COPY;
                        att.displayName = displayName;
                        att.uriOrPath = storedName;
                        att.mimeType = "audio/mp4";
                        att.contextNote = noteEt.getText().toString().trim();
                        att.createdAt = System.currentTimeMillis();
                        listener.onCreated(att);
                    }
                })
                .setNegativeButton(R.string.btn_cancel, (d, w) -> {
                    active[0] = false;
                    handler.removeCallbacksAndMessages(null);
                    try {
                        recorder.stop();
                    } catch (Exception ignored) {
                    } finally {
                        recorder.release();
                    }
                    if (outFile.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        outFile.delete();
                    }
                })
                .create();
        dlg.show();
    }

    public static String formatKindLabel(Context ctx, Attachment att) {
        if (att.type == Attachment.Type.WEB_LINK) {
            return ctx.getString(R.string.att_kind_link);
        }
        if (AttachmentStorage.isImage(att)) return ctx.getString(R.string.att_kind_photo);
        if (AttachmentStorage.isVideo(att)) return ctx.getString(R.string.att_kind_video);
        if (AttachmentStorage.isAudio(att)) return ctx.getString(R.string.att_kind_audio);
        return att.type == Attachment.Type.INTERNAL_COPY
                ? ctx.getString(R.string.att_kind_saved_copy)
                : ctx.getString(R.string.att_kind_file_ref);
    }

    public static Bitmap loadSmallThumbnail(Context ctx, Attachment att, int targetPx) {
        if (!AttachmentStorage.isImage(att)) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = openAttachmentStream(ctx, att)) {
                if (is == null) return null;
                BitmapFactory.decodeStream(is, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sample > targetPx * 2) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            try (InputStream is = openAttachmentStream(ctx, att)) {
                if (is == null) return null;
                return BitmapFactory.decodeStream(is, null, opts);
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private static InputStream openAttachmentStream(Context ctx, Attachment att) throws Exception {
        if (att.type == Attachment.Type.INTERNAL_COPY) {
            File f = AttachmentStorage.getInternalFile(ctx, att.uriOrPath);
            return (f != null && f.exists()) ? new FileInputStream(f) : null;
        }
        if (att.type == Attachment.Type.LOCAL_REFERENCE) {
            return ctx.getContentResolver().openInputStream(Uri.parse(att.uriOrPath));
        }
        return null;
    }
}
