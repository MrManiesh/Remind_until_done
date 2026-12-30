package com.reminduntildone.ui;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.reminduntildone.R;
import com.reminduntildone.RemindApp;
import com.reminduntildone.alarm.AlarmScheduler;
import com.reminduntildone.data.AttachmentStorage;
import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.logic.RecurrenceEngine;
import com.reminduntildone.model.Attachment;
import com.reminduntildone.model.ReminderItem;
import com.reminduntildone.model.Tag;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

public class ShareCaptureActivity extends Activity {
    private ReminderRepository repo;
    private final List<Uri> sharedUris = new ArrayList<>();
    private String extractedUrl = null;
    private long selectedTagId = 0L;

    private EditText titleEt;
    private EditText notesEt;
    private EditText contextEt;
    private CheckBox copyFilesCb;
    private LinearLayout tagsRow;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        UiTheme.applyActivityTheme(this, true);
        super.onCreate(savedInstanceState);
        repo = ReminderRepository.getInstance(this);

        parseIncomingIntent(getIntent());
        buildUi();
    }

    private void parseIncomingIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        String text = intent.getStringExtra(Intent.EXTRA_TEXT);

        if (Intent.ACTION_SEND.equals(action)) {
            Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (stream != null) sharedUris.add(stream);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> streams = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (streams != null) sharedUris.addAll(streams);
        }

        if (sharedUris.isEmpty() && intent.getClipData() != null) {
            android.content.ClipData cd = intent.getClipData();
            for (int i = 0; i < cd.getItemCount(); i++) {
                Uri uri = cd.getItemAt(i).getUri();
                if (uri != null) sharedUris.add(uri);
            }
        }

        if (text != null) {
            extractedUrl = AttachmentStorage.extractFirstUrl(text);
        }

        boolean looksLikeRead = extractedUrl != null || !sharedUris.isEmpty();
        if (looksLikeRead) {
            for (Tag t : repo.getAllTags()) {
                if ("Read".equalsIgnoreCase(t.name)) {
                    selectedTagId = t.id;
                    break;
                }
            }
        }
    }

    private void buildUi() {
        Intent intent = getIntent();
        String subject = intent != null ? intent.getStringExtra(Intent.EXTRA_SUBJECT) : null;
        String text = intent != null ? intent.getStringExtra(Intent.EXTRA_TEXT) : null;

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER);
        int op = UiTheme.dp(this, 16);
        outer.setPadding(op, op, op, op);

        ScrollView scroll = new ScrollView(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCard(this), UiTheme.borderSubtle(this), 20));
        int p = UiTheme.dp(this, 18);
        card.setPadding(p, p, p, p);

        TextView header = new TextView(this);
        header.setText(R.string.title_share_capture);
        header.setTextSize(18f);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setTextColor(UiTheme.textPrimary(this));
        card.addView(header);

        String defaultTitle = "";
        if (subject != null && !subject.trim().isEmpty()) {
            defaultTitle = subject.trim();
        } else if (!sharedUris.isEmpty()) {
            defaultTitle = AttachmentStorage.queryDisplayName(this, sharedUris.get(0));
        } else if (extractedUrl != null) {
            defaultTitle = extractedUrl;
        } else if (text != null && !text.trim().isEmpty()) {
            String firstLine = text.trim().split("\\r?\\n")[0];
            defaultTitle = firstLine.length() > 80 ? firstLine.substring(0, 80) : firstLine;
        }

        titleEt = new EditText(this);
        titleEt.setHint(R.string.share_hint_title);
        titleEt.setText(defaultTitle);
        titleEt.setTextSize(16f);
        titleEt.setTypeface(Typeface.DEFAULT_BOLD);
        titleEt.setTextColor(UiTheme.textPrimary(this));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = UiTheme.dp(this, 10);
        card.addView(titleEt, tlp);

        notesEt = new EditText(this);
        notesEt.setHint(R.string.share_hint_notes);
        if (text != null && !text.trim().equals(defaultTitle)) {
            notesEt.setText(text.trim());
        }
        notesEt.setTextSize(14f);
        notesEt.setTextColor(UiTheme.textPrimary(this));
        card.addView(notesEt);

        if (extractedUrl != null) {
            TextView urlBadge = new TextView(this);
            urlBadge.setText(getString(R.string.share_url_detected, extractedUrl));
            urlBadge.setTextSize(12.5f);
            urlBadge.setTextColor(UiTheme.primary(this));
            urlBadge.setBackground(UiTheme.cardDrawable(this, UiTheme.primarySoft(this), 0, 10));
            urlBadge.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 8), UiTheme.dp(this, 10), UiTheme.dp(this, 8));
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ulp.topMargin = UiTheme.dp(this, 8);
            card.addView(urlBadge, ulp);
        }

        if (!sharedUris.isEmpty()) {
            StringBuilder filesSummary = new StringBuilder();
            for (int i = 0; i < sharedUris.size(); i++) {
                if (i > 0) filesSummary.append(", ");
                filesSummary.append(AttachmentStorage.queryDisplayName(this, sharedUris.get(i)));
            }
            TextView filesTv = new TextView(this);
            filesTv.setText(getString(R.string.share_files_count, sharedUris.size(), filesSummary.toString()));
            filesTv.setTextSize(12.5f);
            filesTv.setTextColor(UiTheme.textPrimary(this));
            filesTv.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCardAlt(this), UiTheme.borderSubtle(this), 10));
            filesTv.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 8), UiTheme.dp(this, 10), UiTheme.dp(this, 8));
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            flp.topMargin = UiTheme.dp(this, 8);
            card.addView(filesTv, flp);

            copyFilesCb = new CheckBox(this);
            copyFilesCb.setText(R.string.share_copy_cb);
            copyFilesCb.setChecked(true);
            copyFilesCb.setTextColor(UiTheme.textPrimary(this));
            card.addView(copyFilesCb);
        }

        if (extractedUrl != null || !sharedUris.isEmpty()) {
            contextEt = new EditText(this);
            contextEt.setHint(R.string.share_ctx_hint);
            contextEt.setTextSize(13.5f);
            contextEt.setTextColor(UiTheme.textPrimary(this));
            card.addView(contextEt);
        }

        HorizontalScrollView tagScroll = new HorizontalScrollView(this);
        tagScroll.setHorizontalScrollBarEnabled(false);
        tagsRow = new LinearLayout(this);
        tagsRow.setOrientation(LinearLayout.HORIZONTAL);
        tagsRow.setPadding(0, UiTheme.dp(this, 10), 0, UiTheme.dp(this, 6));
        tagScroll.addView(tagsRow);
        card.addView(tagScroll);
        rebuildTags();

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = UiTheme.dp(this, 14);

        TextView cancelBtn = new TextView(this);
        cancelBtn.setText(R.string.btn_cancel);
        cancelBtn.setTextSize(14f);
        cancelBtn.setTextColor(UiTheme.textSecondary(this));
        cancelBtn.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 10), UiTheme.dp(this, 10), UiTheme.dp(this, 10));
        cancelBtn.setOnClickListener(v -> finish());
        actions.addView(cancelBtn);

        TextView inboxBtn = new TextView(this);
        inboxBtn.setText(R.string.share_btn_inbox);
        inboxBtn.setTextSize(14f);
        inboxBtn.setTypeface(Typeface.DEFAULT_BOLD);
        inboxBtn.setTextColor(UiTheme.primary(this));
        inboxBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primarySoft(this), 0, 12));
        inboxBtn.setPadding(UiTheme.dp(this, 14), UiTheme.dp(this, 10), UiTheme.dp(this, 14), UiTheme.dp(this, 10));
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ibLp.leftMargin = UiTheme.dp(this, 6);
        inboxBtn.setOnClickListener(v -> saveAsInbox());
        actions.addView(inboxBtn, ibLp);

        TextView remBtn = new TextView(this);
        remBtn.setText(R.string.share_btn_schedule);
        remBtn.setTextSize(14f);
        remBtn.setTypeface(Typeface.DEFAULT_BOLD);
        remBtn.setTextColor(0xFFFFFFFF);
        remBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primary(this), 0, 12));
        remBtn.setPadding(UiTheme.dp(this, 16), UiTheme.dp(this, 10), UiTheme.dp(this, 16), UiTheme.dp(this, 10));
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rbLp.leftMargin = UiTheme.dp(this, 8);
        remBtn.setOnClickListener(v -> pickScheduleAndSave());
        actions.addView(remBtn, rbLp);

        card.addView(actions, alp);
        scroll.addView(card);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(outer);
    }

    private void rebuildTags() {
        tagsRow.removeAllViews();
        for (Tag tag : repo.getAllTags()) {
            boolean selected = selectedTagId == tag.id;
            TextView chip = new TextView(this);
            chip.setText(tag.name);
            chip.setTextSize(12f);
            chip.setTextColor(selected ? 0xFFFFFFFF : UiTheme.textPrimary(this));
            chip.setBackground(UiTheme.cardDrawable(this,
                    selected ? tag.colorHex : UiTheme.bgCardAlt(this),
                    selected ? 0 : UiTheme.borderSubtle(this), 14));
            chip.setPadding(UiTheme.dp(this, 11), UiTheme.dp(this, 5), UiTheme.dp(this, 11), UiTheme.dp(this, 5));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = UiTheme.dp(this, 6);
            chip.setOnClickListener(v -> {
                selectedTagId = (selectedTagId == tag.id) ? 0L : tag.id;
                rebuildTags();
            });
            tagsRow.addView(chip, lp);
        }
    }

    private void saveAsInbox() {
        persistCapturedItem(true, null, 9, 0);
    }

    private void pickScheduleAndSave() {
        LocalDate today = LocalDate.now();
        new DatePickerDialog(this, (dv, y, m, d) -> {
            LocalDate date = LocalDate.of(y, m + 1, d);
            new TimePickerDialog(this, (tv, h, min) -> {
                persistCapturedItem(false, date, h, min);
            }, 19, 0, false).show();
        }, today.getYear(), today.getMonthValue() - 1, today.getDayOfMonth()).show();
    }

    private void persistCapturedItem(boolean isInbox, LocalDate date, int hour, int minute) {
        String title = titleEt.getText().toString().trim();
        if (title.isEmpty()) {
            title = getString(R.string.title_share_capture);
        }
        long now = System.currentTimeMillis();
        ReminderItem item = new ReminderItem();
        item.title = title;
        item.notes = notesEt.getText().toString().trim();
        item.tagId = selectedTagId;
        item.createdAt = now;
        item.updatedAt = now;
        item.isInbox = isInbox;

        if (!isInbox && date != null) {
            item.hourOfDay = hour;
            item.minute = minute;
            item.nextTriggerAt = RecurrenceEngine.computeInitialTrigger(
                    date, hour, minute, ReminderItem.RepeatType.NONE, 0,
                    now, false, ZoneId.systemDefault());
        }

        ReminderItem saved = repo.saveItem(item);
        String ctxNote = contextEt != null ? contextEt.getText().toString().trim() : "";

        if (extractedUrl != null) {
            Attachment link = AttachmentStorage.createWebLink(extractedUrl, null, ctxNote);
            link.itemId = saved.id;
            repo.saveAttachment(link);
        }

        boolean copy = copyFilesCb == null || copyFilesCb.isChecked();
        for (Uri uri : sharedUris) {
            try {
                Attachment att = AttachmentStorage.createFromUri(this, uri, copy, ctxNote);
                att.itemId = saved.id;
                repo.saveAttachment(att);
            } catch (Exception e) {
                Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }

        if (!saved.isInbox) {
            AlarmScheduler.scheduleItemAlarms(this, saved);
        }
        com.reminduntildone.service.KeepAliveService.sync(this);
        Intent uiRefresh = new Intent(RemindApp.ACTION_DATA_CHANGED);
        uiRefresh.setPackage(getPackageName());
        sendBroadcast(uiRefresh);

        Toast.makeText(this,
                getString(isInbox ? R.string.toast_saved_inbox : R.string.toast_sched_ok),
                Toast.LENGTH_SHORT).show();
        finish();
    }
}
