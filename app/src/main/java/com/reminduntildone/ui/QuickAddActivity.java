package com.reminduntildone.ui;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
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
import java.time.ZonedDateTime;
import java.util.List;

public class QuickAddActivity extends Activity {
    private ReminderRepository repo;
    private long selectedTagId = 0L;
    private boolean isReminderMode = false;
    private LocalDate pickedDate = LocalDate.now();
    private int pickedHour = 19;
    private int pickedMinute = 0;

    private EditText titleEt;
    private EditText noteEt;
    private CheckBox scheduleCb;
    private LinearLayout presetsRow;
    private TextView schedulePreviewTv;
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

        ZonedDateTime def = ZonedDateTime.now().plusHours(1).withSecond(0).withNano(0);
        pickedDate = def.toLocalDate();
        pickedHour = def.getHour();
        pickedMinute = def.getMinute();

        buildUi();
    }

    private void buildUi() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER);
        int op = UiTheme.dp(this, 18);
        outer.setPadding(op, op, op, op);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCard(this), UiTheme.borderSubtle(this), 20));
        int p = UiTheme.dp(this, 18);
        card.setPadding(p, p, p, p);

        TextView header = new TextView(this);
        header.setText(R.string.title_quick_add);
        header.setTextSize(18f);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setTextColor(UiTheme.textPrimary(this));
        card.addView(header);

        titleEt = new EditText(this);
        titleEt.setHint(R.string.quick_add_hint_title);
        titleEt.setTextSize(16f);
        titleEt.setTextColor(UiTheme.textPrimary(this));
        titleEt.setHintTextColor(UiTheme.textMuted(this));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = UiTheme.dp(this, 10);
        card.addView(titleEt, tlp);

        noteEt = new EditText(this);
        noteEt.setHint(R.string.quick_add_hint_notes);
        noteEt.setTextSize(14f);
        noteEt.setTextColor(UiTheme.textPrimary(this));
        noteEt.setTextColor(UiTheme.textPrimary(this));
        noteEt.setHintTextColor(UiTheme.textMuted(this));
        card.addView(noteEt);

        HorizontalScrollView tagScroll = new HorizontalScrollView(this);
        tagScroll.setHorizontalScrollBarEnabled(false);
        tagsRow = new LinearLayout(this);
        tagsRow.setOrientation(LinearLayout.HORIZONTAL);
        tagsRow.setPadding(0, UiTheme.dp(this, 10), 0, UiTheme.dp(this, 6));
        tagScroll.addView(tagsRow);
        card.addView(tagScroll);
        rebuildTags();

        scheduleCb = new CheckBox(this);
        scheduleCb.setText(R.string.quick_add_sched_cb);
        scheduleCb.setTextColor(UiTheme.textPrimary(this));
        scheduleCb.setOnCheckedChangeListener((b, checked) -> {
            isReminderMode = checked;
            presetsRow.setVisibility(checked ? View.VISIBLE : View.GONE);
            schedulePreviewTv.setVisibility(checked ? View.VISIBLE : View.GONE);
            updateSchedulePreview();
        });
        card.addView(scheduleCb);

        presetsRow = new LinearLayout(this);
        presetsRow.setOrientation(LinearLayout.HORIZONTAL);
        presetsRow.setVisibility(View.GONE);
        presetsRow.addView(makePreset(getString(R.string.preset_30m), v -> setRelativeMinutes(30)));
        presetsRow.addView(makePreset(getString(R.string.preset_7pm), v -> setDayTime(LocalDate.now(), 19, 0)));
        presetsRow.addView(makePreset(getString(R.string.preset_tom_9am), v -> setDayTime(LocalDate.now().plusDays(1), 9, 0)));
        presetsRow.addView(makePreset(getString(R.string.preset_pick_time), v -> pickCustomTime()));
        card.addView(presetsRow);

        schedulePreviewTv = new TextView(this);
        schedulePreviewTv.setTextSize(12.5f);
        schedulePreviewTv.setTextColor(UiTheme.primary(this));
        schedulePreviewTv.setVisibility(View.GONE);
        schedulePreviewTv.setPadding(0, UiTheme.dp(this, 6), 0, UiTheme.dp(this, 2));
        card.addView(schedulePreviewTv);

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
        cancelBtn.setPadding(UiTheme.dp(this, 14), UiTheme.dp(this, 10), UiTheme.dp(this, 14), UiTheme.dp(this, 10));
        cancelBtn.setOnClickListener(v -> finish());
        actions.addView(cancelBtn);

        TextView saveBtn = new TextView(this);
        saveBtn.setText(R.string.btn_save);
        saveBtn.setTextSize(14.5f);
        saveBtn.setTypeface(Typeface.DEFAULT_BOLD);
        saveBtn.setTextColor(0xFFFFFFFF);
        saveBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primary(this), 0, 12));
        saveBtn.setPadding(UiTheme.dp(this, 20), UiTheme.dp(this, 10), UiTheme.dp(this, 20), UiTheme.dp(this, 10));
        saveBtn.setOnClickListener(v -> save());
        actions.addView(saveBtn);

        card.addView(actions, alp);
        outer.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(outer);
        titleEt.requestFocus();
    }

    private void rebuildTags() {
        tagsRow.removeAllViews();
        List<Tag> tags = repo.getAllTags();
        for (Tag tag : tags) {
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

    private TextView makePreset(String label, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(UiTheme.primary(this));
        tv.setBackground(UiTheme.rippleCard(this, UiTheme.primarySoft(this), 0, 10));
        tv.setPadding(UiTheme.dp(this, 9), UiTheme.dp(this, 6), UiTheme.dp(this, 9), UiTheme.dp(this, 6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = UiTheme.dp(this, 6);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(click);
        return tv;
    }

    private void setRelativeMinutes(int mins) {
        ZonedDateTime t = ZonedDateTime.now().plusMinutes(mins).withSecond(0).withNano(0);
        pickedDate = t.toLocalDate();
        pickedHour = t.getHour();
        pickedMinute = t.getMinute();
        updateSchedulePreview();
    }

    private void setDayTime(LocalDate d, int h, int m) {
        pickedDate = d;
        pickedHour = h;
        pickedMinute = m;
        updateSchedulePreview();
    }

    private void pickCustomTime() {
        new TimePickerDialog(this, (v, h, m) -> {
            pickedHour = h;
            pickedMinute = m;
            updateSchedulePreview();
        }, pickedHour, pickedMinute, false).show();
    }

    private void updateSchedulePreview() {
        long trigger = RecurrenceEngine.computeInitialTrigger(
                pickedDate, pickedHour, pickedMinute, ReminderItem.RepeatType.NONE, 0,
                System.currentTimeMillis(), false, ZoneId.systemDefault());
        schedulePreviewTv.setText(getString(R.string.quick_add_scheduled_prefix,
                LocalizedFormat.formatTrigger(this, trigger, System.currentTimeMillis(), ZoneId.systemDefault())));
    }

    private void save() {
        String title = titleEt.getText().toString().trim();
        if (title.isEmpty()) {
            Toast.makeText(this, getString(R.string.toast_enter_title), Toast.LENGTH_SHORT).show();
            return;
        }
        long now = System.currentTimeMillis();
        ReminderItem item = new ReminderItem();
        item.title = title;
        item.notes = noteEt.getText().toString().trim();
        item.tagId = selectedTagId;
        item.createdAt = now;
        item.updatedAt = now;
        item.isInbox = !isReminderMode;

        if (isReminderMode) {
            item.hourOfDay = pickedHour;
            item.minute = pickedMinute;
            item.nextTriggerAt = RecurrenceEngine.computeInitialTrigger(
                    pickedDate, pickedHour, pickedMinute, ReminderItem.RepeatType.NONE, 0,
                    now, false, ZoneId.systemDefault());
        }

        ReminderItem saved = repo.saveItem(item);
        String url = AttachmentStorage.extractFirstUrl(item.notes);
        if (url == null) url = AttachmentStorage.extractFirstUrl(item.title);
        if (url != null) {
            Attachment link = AttachmentStorage.createWebLink(url, null, "");
            link.itemId = saved.id;
            repo.saveAttachment(link);
        }

        if (!saved.isInbox) {
            AlarmScheduler.scheduleItemAlarms(this, saved);
        }
        com.reminduntildone.service.KeepAliveService.sync(this);
        Intent uiRefresh = new Intent(RemindApp.ACTION_DATA_CHANGED);
        uiRefresh.setPackage(getPackageName());
        sendBroadcast(uiRefresh);

        Toast.makeText(this,
                getString(saved.isInbox ? R.string.toast_saved_inbox : R.string.toast_sched_ok),
                Toast.LENGTH_SHORT).show();
        finish();
    }
}
