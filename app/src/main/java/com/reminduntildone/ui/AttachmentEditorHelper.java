package com.reminduntildone.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import com.reminduntildone.R;
import com.reminduntildone.data.AttachmentStorage;
import com.reminduntildone.model.Attachment;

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

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiTheme.dp(ctx, 20);
        root.setPadding(pad, UiTheme.dp(ctx, 12), pad, UiTheme.dp(ctx, 4));

        TextView fileTv = new TextView(ctx);
        fileTv.setText(name);
        fileTv.setTextSize(15f);
        fileTv.setTextColor(UiTheme.textPrimary(ctx));
        root.addView(fileTv);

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
}
