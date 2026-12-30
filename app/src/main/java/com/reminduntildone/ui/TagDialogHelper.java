package com.reminduntildone.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.reminduntildone.R;
import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.model.Tag;

public final class TagDialogHelper {
    public interface OnTagSavedListener {
        void onTagSaved(Tag tag);
    }

    private TagDialogHelper() {}

    public static void showTagDialog(Context ctx, Tag existing, OnTagSavedListener listener) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiTheme.dp(ctx, 20);
        root.setPadding(pad, UiTheme.dp(ctx, 12), pad, UiTheme.dp(ctx, 4));

        EditText nameEt = new EditText(ctx);
        nameEt.setHint(ctx.getString(R.string.tag_hint_name));
        if (existing != null) {
            nameEt.setText(existing.name);
        }
        root.addView(nameEt);

        TextView colorLabel = new TextView(ctx);
        colorLabel.setText(ctx.getString(R.string.tag_label_color));
        colorLabel.setTextSize(13f);
        colorLabel.setTextColor(UiTheme.textSecondary(ctx));
        LinearLayout.LayoutParams lpLabel = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lpLabel.topMargin = UiTheme.dp(ctx, 14);
        lpLabel.bottomMargin = UiTheme.dp(ctx, 8);
        root.addView(colorLabel, lpLabel);

        final int[] selectedColor = {existing != null ? existing.colorHex : UiTheme.TAG_PALETTE[0]};

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.START);
        final View[] swatches = new View[UiTheme.TAG_PALETTE.length];

        for (int i = 0; i < UiTheme.TAG_PALETTE.length; i++) {
            final int color = UiTheme.TAG_PALETTE[i];
            View swatch = new View(ctx);
            int size = UiTheme.dp(ctx, 30);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.rightMargin = UiTheme.dp(ctx, 8);
            swatch.setLayoutParams(lp);
            swatches[i] = swatch;
            updateSwatch(ctx, swatch, color, color == selectedColor[0]);
            swatch.setOnClickListener(v -> {
                selectedColor[0] = color;
                for (int j = 0; j < UiTheme.TAG_PALETTE.length; j++) {
                    updateSwatch(ctx, swatches[j], UiTheme.TAG_PALETTE[j], UiTheme.TAG_PALETTE[j] == color);
                }
            });
            row.addView(swatch);
        }
        root.addView(row);

        new AlertDialog.Builder(ctx)
                .setTitle(ctx.getString(existing == null ? R.string.tag_dialog_new : R.string.tag_dialog_edit))
                .setView(root)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    String name = nameEt.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(ctx, ctx.getString(R.string.tag_err_empty), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Tag tag = existing != null ? existing : new Tag();
                    tag.name = name;
                    tag.colorHex = selectedColor[0];
                    Tag saved = ReminderRepository.getInstance(ctx).saveTag(tag);
                    if (listener != null) listener.onTagSaved(saved);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private static void updateSwatch(Context ctx, View swatch, int color, boolean selected) {
        int stroke = selected ? UiTheme.textPrimary(ctx) : Color.TRANSPARENT;
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
        gd.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        gd.setColor(color);
        if (selected) {
            gd.setStroke(UiTheme.dp(ctx, 3), stroke);
        }
        swatch.setBackground(gd);
    }
}
