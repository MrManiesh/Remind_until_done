package com.reminduntildone.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.reminduntildone.RemindApp;
import com.reminduntildone.alarm.AlarmScheduler;
import com.reminduntildone.alarm.NotificationHelper;
import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.logic.RecurrenceEngine;
import com.reminduntildone.logic.RetryPolicy;
import com.reminduntildone.model.Attachment;
import com.reminduntildone.model.ChecklistItem;
import com.reminduntildone.model.ReminderItem;
import com.reminduntildone.model.ReminderItem.RepeatType;
import com.reminduntildone.model.Tag;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ItemEditorActivity extends Activity {
    public static final String EXTRA_ITEM_ID = "item_id";
    public static final String EXTRA_INITIAL_INBOX = "initial_inbox";
    public static final String EXTRA_INITIAL_TITLE = "initial_title";
    public static final String EXTRA_INITIAL_NOTES = "initial_notes";
    public static final String EXTRA_INITIAL_TAG_ID = "initial_tag_id";

    private static final int REQ_PICK_FILE = 2001;
    private static final int[] RETRY_VALUES = {
            ReminderItem.RETRY_USE_DEFAULT, ReminderItem.RETRY_OFF, 15, 30, 60, 120
    };

    private ReminderRepository repo;
    private ReminderItem item;
    private final List<Attachment> attachments = new ArrayList<>();
    private final List<ChecklistItem> checklist = new ArrayList<>();

    private LocalDate selectedDate;
    private int selectedHour = 19;
    private int selectedMinute = 0;

    private EditText titleEt;
    private EditText notesEt;
    private TextView modeInboxBtn;
    private TextView modeReminderBtn;
    private LinearLayout tagChipsRow;
    private LinearLayout scheduleSection;
    private TextView dateBtn;
    private TextView timeBtn;
    private TextView repeatOnceBtn;
    private TextView repeatDailyBtn;
    private TextView repeatCustomBtn;
    private TextView repeatMonthlyBtn;
    private TextView repeatAfterBtn;
    private LinearLayout customDaysRow;
    private LinearLayout intervalAfterRow;
    private LinearLayout intervalChipsRow;
    private final TextView[] dayBtns = new TextView[7];
    private LinearLayout retryChipsRow;
    private Switch stickySwitch;
    private Switch escalateSwitch;
    private Switch unlockSwitch;
    private LinearLayout checklistContainer;
    private EditText newStepEt;
    private LinearLayout attachmentsList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        UiTheme.applyActivityTheme(this, false);
        super.onCreate(savedInstanceState);
        repo = ReminderRepository.getInstance(this);

        long itemId = getIntent().getLongExtra(EXTRA_ITEM_ID, -1L);
        if (itemId > 0) {
            item = repo.getItem(itemId);
            if (item != null) {
                attachments.addAll(repo.getAttachmentsForItem(item.id));
                checklist.addAll(repo.getChecklistForItem(item.id));
            }
        }
        if (item == null) {
            item = new ReminderItem();
            item.isInbox = getIntent().getBooleanExtra(EXTRA_INITIAL_INBOX, true);
            String initTitle = getIntent().getStringExtra(EXTRA_INITIAL_TITLE);
            String initNotes = getIntent().getStringExtra(EXTRA_INITIAL_NOTES);
            if (initTitle != null) item.title = initTitle;
            if (initNotes != null) item.notes = initNotes;
            item.tagId = getIntent().getLongExtra(EXTRA_INITIAL_TAG_ID, 0L);
            item.hourOfDay = 19;
            item.minute = 0;
        }

        ZoneId zone = ZoneId.systemDefault();
        if (item.nextTriggerAt > 0) {
            ZonedDateTime zdt = Instant.ofEpochMilli(item.nextTriggerAt).atZone(zone);
            selectedDate = zdt.toLocalDate();
            selectedHour = item.hourOfDay;
            selectedMinute = item.minute;
        } else {
            selectedDate = LocalDate.now(zone);
            selectedHour = item.hourOfDay;
            selectedMinute = item.minute;
        }

        buildUi();
        refreshAllDynamicSections();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiTheme.bgScreen(this));
        root.setFitsSystemWindows(true);

        // Top Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(UiTheme.bgBar(this));
        int hPad = UiTheme.dp(this, 16);
        topBar.setPadding(hPad, UiTheme.dp(this, 12), hPad, UiTheme.dp(this, 12));

        TextView cancelBtn = new TextView(this);
        cancelBtn.setText("Cancel");
        cancelBtn.setTextSize(15f);
        cancelBtn.setTextColor(UiTheme.textSecondary(this));
        cancelBtn.setPadding(0, UiTheme.dp(this, 4), UiTheme.dp(this, 12), UiTheme.dp(this, 4));
        cancelBtn.setOnClickListener(v -> finish());
        topBar.addView(cancelBtn);

        TextView headerTv = new TextView(this);
        headerTv.setText(item.id > 0 ? "Edit Item" : "New Item");
        headerTv.setTextSize(18f);
        headerTv.setTypeface(Typeface.DEFAULT_BOLD);
        headerTv.setTextColor(UiTheme.textPrimary(this));
        headerTv.setGravity(Gravity.CENTER);
        topBar.addView(headerTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (item.id > 0) {
            TextView delBtn = new TextView(this);
            delBtn.setText("Delete");
            delBtn.setTextSize(14f);
            delBtn.setTextColor(UiTheme.urgent(this));
            delBtn.setPadding(UiTheme.dp(this, 8), UiTheme.dp(this, 4), UiTheme.dp(this, 12), UiTheme.dp(this, 4));
            delBtn.setOnClickListener(v -> confirmDelete());
            topBar.addView(delBtn);
        }

        TextView saveBtn = new TextView(this);
        saveBtn.setText("Save");
        saveBtn.setTextSize(14.5f);
        saveBtn.setTypeface(Typeface.DEFAULT_BOLD);
        saveBtn.setTextColor(0xFFFFFFFF);
        saveBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primary(this), 0, 10));
        saveBtn.setPadding(UiTheme.dp(this, 16), UiTheme.dp(this, 8), UiTheme.dp(this, 16), UiTheme.dp(this, 8));
        saveBtn.setOnClickListener(v -> saveAndExit());
        topBar.addView(saveBtn);

        root.addView(topBar);

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(hPad, UiTheme.dp(this, 14), hPad, UiTheme.dp(this, 36));

        // Mode toggle: Inbox vs Scheduled Reminder
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCardAlt(this), UiTheme.borderSubtle(this), 14));
        modeRow.setPadding(UiTheme.dp(this, 4), UiTheme.dp(this, 4), UiTheme.dp(this, 4), UiTheme.dp(this, 4));

        modeInboxBtn = makeSegmentButton("Inbox Note", v -> {
            item.isInbox = true;
            refreshModeUi();
        });
        modeReminderBtn = makeSegmentButton("Scheduled Reminder", v -> {
            item.isInbox = false;
            refreshModeUi();
        });
        modeRow.addView(modeInboxBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        modeRow.addView(modeReminderBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(modeRow);

        // Title & Notes Card
        LinearLayout textCard = makeCard();
        titleEt = new EditText(this);
        titleEt.setHint("Title (what to remember or read later)");
        titleEt.setText(item.title);
        titleEt.setTextSize(17f);
        titleEt.setTypeface(Typeface.DEFAULT_BOLD);
        titleEt.setTextColor(UiTheme.textPrimary(this));
        titleEt.setHintTextColor(UiTheme.textMuted(this));
        titleEt.setBackground(null);
        textCard.addView(titleEt);

        notesEt = new EditText(this);
        notesEt.setHint("Notes, details, or thoughts...");
        notesEt.setText(item.notes);
        notesEt.setTextSize(14.5f);
        notesEt.setTextColor(UiTheme.textPrimary(this));
        notesEt.setHintTextColor(UiTheme.textMuted(this));
        notesEt.setMinLines(2);
        notesEt.setGravity(Gravity.TOP | Gravity.START);
        notesEt.setBackground(null);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = UiTheme.dp(this, 8);
        textCard.addView(notesEt, nlp);
        body.addView(textCard);

        // Tags Card
        LinearLayout tagCard = makeCard();
        tagCard.addView(makeSectionLabel("Tag"));
        HorizontalScrollView tagScroll = new HorizontalScrollView(this);
        tagScroll.setHorizontalScrollBarEnabled(false);
        tagChipsRow = new LinearLayout(this);
        tagChipsRow.setOrientation(LinearLayout.HORIZONTAL);
        tagScroll.addView(tagChipsRow);
        tagCard.addView(tagScroll);
        body.addView(tagCard);

        // Checklist / Subtasks Card
        LinearLayout checkCard = makeCard();
        checkCard.addView(makeSectionLabel("Checklist / Subtasks"));
        checklistContainer = new LinearLayout(this);
        checklistContainer.setOrientation(LinearLayout.VERTICAL);
        checkCard.addView(checklistContainer);

        LinearLayout addStepRow = new LinearLayout(this);
        addStepRow.setOrientation(LinearLayout.HORIZONTAL);
        addStepRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams asLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        asLp.topMargin = UiTheme.dp(this, 6);

        newStepEt = new EditText(this);
        newStepEt.setHint("Add a step or checklist item...");
        newStepEt.setTextSize(13.5f);
        newStepEt.setTextColor(UiTheme.textPrimary(this));
        newStepEt.setHintTextColor(UiTheme.textMuted(this));
        addStepRow.addView(newStepEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView addStepBtn = makeActionChip("+ Add", v -> {
            String txt = newStepEt.getText().toString().trim();
            if (!txt.isEmpty()) {
                checklist.add(new ChecklistItem(txt, false));
                newStepEt.setText("");
                refreshChecklistUi();
            }
        });
        addStepRow.addView(addStepBtn);
        checkCard.addView(addStepRow, asLp);
        body.addView(checkCard);

        // Schedule & Smart Retry Section
        scheduleSection = new LinearLayout(this);
        scheduleSection.setOrientation(LinearLayout.VERTICAL);

        LinearLayout whenCard = makeCard();
        whenCard.addView(makeSectionLabel("Date & Time"));

        LinearLayout dtRow = new LinearLayout(this);
        dtRow.setOrientation(LinearLayout.HORIZONTAL);
        dateBtn = makePillButton(v -> pickDate());
        timeBtn = makePillButton(v -> pickTime());
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        dLp.rightMargin = UiTheme.dp(this, 8);
        dtRow.addView(dateBtn, dLp);
        dtRow.addView(timeBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        whenCard.addView(dtRow);

        // Quick time presets
        LinearLayout presetsRow = new LinearLayout(this);
        presetsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.topMargin = UiTheme.dp(this, 10);
        presetsRow.addView(makePresetChip("+1 hr", v -> applyPresetHours(1)));
        presetsRow.addView(makePresetChip("7:00 PM", v -> applyPresetTime(LocalDate.now(), 19, 0)));
        presetsRow.addView(makePresetChip("Tom. 9 AM", v -> applyPresetTime(LocalDate.now().plusDays(1), 9, 0)));
        whenCard.addView(presetsRow, prLp);

        // Repeat selector
        TextView repLabel = makeSectionLabel("Repeat");
        LinearLayout.LayoutParams rlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlLp.topMargin = UiTheme.dp(this, 14);
        whenCard.addView(repLabel, rlLp);

        HorizontalScrollView repeatScroll = new HorizontalScrollView(this);
        repeatScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout repeatRow = new LinearLayout(this);
        repeatRow.setOrientation(LinearLayout.HORIZONTAL);
        repeatOnceBtn = makeChoiceChip("One-time", v -> setRepeatType(RepeatType.NONE));
        repeatDailyBtn = makeChoiceChip("Daily", v -> setRepeatType(RepeatType.DAILY));
        repeatCustomBtn = makeChoiceChip("Custom days", v -> setRepeatType(RepeatType.CUSTOM_DAYS));
        repeatMonthlyBtn = makeChoiceChip("Monthly", v -> setRepeatType(RepeatType.MONTHLY));
        repeatAfterBtn = makeChoiceChip("After Done", v -> setRepeatType(RepeatType.INTERVAL_AFTER_COMPLETION));
        repeatRow.addView(repeatOnceBtn);
        repeatRow.addView(repeatDailyBtn);
        repeatRow.addView(repeatCustomBtn);
        repeatRow.addView(repeatMonthlyBtn);
        repeatRow.addView(repeatAfterBtn);
        repeatScroll.addView(repeatRow);
        whenCard.addView(repeatScroll);

        intervalAfterRow = new LinearLayout(this);
        intervalAfterRow.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams iaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        iaLp.topMargin = UiTheme.dp(this, 10);
        TextView iaLbl = new TextView(this);
        iaLbl.setText("Repeat N days after completion:");
        iaLbl.setTextSize(12.5f);
        iaLbl.setTextColor(UiTheme.textSecondary(this));
        intervalAfterRow.addView(iaLbl);
        intervalChipsRow = new LinearLayout(this);
        intervalChipsRow.setOrientation(LinearLayout.HORIZONTAL);
        intervalChipsRow.setPadding(0, UiTheme.dp(this, 6), 0, 0);
        intervalAfterRow.addView(intervalChipsRow);
        whenCard.addView(intervalAfterRow, iaLp);

        customDaysRow = new LinearLayout(this);
        customDaysRow.setOrientation(LinearLayout.HORIZONTAL);
        customDaysRow.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams cdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cdLp.topMargin = UiTheme.dp(this, 10);
        String[] dayLabels = {"M", "T", "W", "T", "F", "S", "S"};
        for (int i = 0; i < 7; i++) {
            final int bit = 1 << i;
            TextView db = new TextView(this);
            db.setText(dayLabels[i]);
            db.setGravity(Gravity.CENTER);
            db.setTextSize(13f);
            db.setTypeface(Typeface.DEFAULT_BOLD);
            int size = UiTheme.dp(this, 36);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(size, size);
            blp.rightMargin = UiTheme.dp(this, 6);
            db.setOnClickListener(v -> {
                item.repeatDaysMask ^= bit;
                refreshRepeatUi();
            });
            dayBtns[i] = db;
            customDaysRow.addView(db, blp);
        }
        whenCard.addView(customDaysRow, cdLp);
        scheduleSection.addView(whenCard);

        // Smart Retry Card
        LinearLayout retryCard = makeCard();
        retryCard.addView(makeSectionLabel("Persistent Retry / Nagging Interval"));
        HorizontalScrollView retryScroll = new HorizontalScrollView(this);
        retryScroll.setHorizontalScrollBarEnabled(false);
        retryChipsRow = new LinearLayout(this);
        retryChipsRow.setOrientation(LinearLayout.HORIZONTAL);
        retryScroll.addView(retryChipsRow);
        retryCard.addView(retryScroll);

        LinearLayout stickyRow = new LinearLayout(this);
        stickyRow.setOrientation(LinearLayout.HORIZONTAL);
        stickyRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = UiTheme.dp(this, 14);

        LinearLayout stickyTextCol = new LinearLayout(this);
        stickyTextCol.setOrientation(LinearLayout.VERTICAL);
        TextView stTitle = new TextView(this);
        stTitle.setText("Ongoing / Sticky Notification");
        stTitle.setTextSize(14.5f);
        stTitle.setTypeface(Typeface.DEFAULT_BOLD);
        stTitle.setTextColor(UiTheme.textPrimary(this));
        stickyTextCol.addView(stTitle);

        TextView stSub = new TextView(this);
        stSub.setText("Non-dismissible until you tap Mark Done");
        stSub.setTextSize(12f);
        stSub.setTextColor(UiTheme.textSecondary(this));
        stickyTextCol.addView(stSub);
        stickyRow.addView(stickyTextCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        stickySwitch = new Switch(this);
        stickySwitch.setChecked(item.isSticky);
        stickySwitch.setOnCheckedChangeListener((buttonView, isChecked) -> item.isSticky = isChecked);
        stickyRow.addView(stickySwitch);
        retryCard.addView(stickyRow, srLp);

        escalateSwitch = addToggleRow(retryCard,
                "Urgent Alarm Escalation",
                "Play louder alarm alert & wake screen after 2 missed retries",
                item.escalateToAlarm,
                (b, checked) -> item.escalateToAlarm = checked);

        unlockSwitch = addToggleRow(retryCard,
                "Re-alert on Phone Unlock",
                "Surface missed active alert the moment you unlock your phone",
                item.remindOnUnlock,
                (b, checked) -> item.remindOnUnlock = checked);

        scheduleSection.addView(retryCard);

        body.addView(scheduleSection);

        // Attachments Card
        LinearLayout attCard = makeCard();
        attCard.addView(makeSectionLabel("Documents & Read Later Attachments"));

        LinearLayout attBtnsRow = new LinearLayout(this);
        attBtnsRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView addFileBtn = makeActionChip("+ Attach File", v -> openFilePicker());
        TextView addLinkBtn = makeActionChip("+ Add Web Link", v ->
                AttachmentEditorHelper.promptAddWebLink(this, att -> {
                    attachments.add(att);
                    refreshAttachmentsList();
                }));
        attBtnsRow.addView(addFileBtn);
        attBtnsRow.addView(addLinkBtn);
        attCard.addView(attBtnsRow);

        attachmentsList = new LinearLayout(this);
        attachmentsList.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams alLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alLp.topMargin = UiTheme.dp(this, 10);
        attCard.addView(attachmentsList, alLp);
        body.addView(attCard);

        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCard(this), UiTheme.borderSubtle(this), 16));
        int p = UiTheme.dp(this, 14);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiTheme.dp(this, 12);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView makeSectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(UiTheme.textSecondary(this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiTheme.dp(this, 8);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeSegmentButton(String label, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(13.5f);
        tv.setPadding(UiTheme.dp(this, 8), UiTheme.dp(this, 10), UiTheme.dp(this, 8), UiTheme.dp(this, 10));
        tv.setOnClickListener(click);
        return tv;
    }

    private TextView makePillButton(View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setTextSize(14f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(UiTheme.textPrimary(this));
        tv.setBackground(UiTheme.rippleCard(this, UiTheme.bgCardAlt(this), UiTheme.borderSubtle(this), 12));
        tv.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 11), UiTheme.dp(this, 12), UiTheme.dp(this, 11));
        tv.setOnClickListener(click);
        return tv;
    }

    private TextView makePresetChip(String label, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(UiTheme.primary(this));
        tv.setBackground(UiTheme.rippleCard(this, UiTheme.primarySoft(this), 0, 12));
        tv.setPadding(UiTheme.dp(this, 11), UiTheme.dp(this, 6), UiTheme.dp(this, 11), UiTheme.dp(this, 6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = UiTheme.dp(this, 8);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(click);
        return tv;
    }

    private TextView makeChoiceChip(String label, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12.5f);
        tv.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 7), UiTheme.dp(this, 12), UiTheme.dp(this, 7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = UiTheme.dp(this, 8);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(click);
        return tv;
    }

    private TextView makeActionChip(String label, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(UiTheme.primary(this));
        tv.setBackground(UiTheme.rippleCard(this, UiTheme.primarySoft(this), 0, 10));
        tv.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 8), UiTheme.dp(this, 12), UiTheme.dp(this, 8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = UiTheme.dp(this, 10);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(click);
        return tv;
    }

    private void refreshAllDynamicSections() {
        refreshModeUi();
        refreshTagsRow();
        refreshChecklistUi();
        refreshDateTimeButtons();
        refreshRepeatUi();
        refreshRetryRow();
        refreshAttachmentsList();
    }

    private Switch addToggleRow(LinearLayout parent, String title, String subtitle, boolean checked,
                                android.widget.CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiTheme.dp(this, 12);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(UiTheme.textPrimary(this));
        col.addView(t);
        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextSize(12f);
        s.setTextColor(UiTheme.textSecondary(this));
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw);
        parent.addView(row, lp);
        return sw;
    }

    private void refreshChecklistUi() {
        checklistContainer.removeAllViews();
        for (int i = 0; i < checklist.size(); i++) {
            final int idx = i;
            ChecklistItem ci = checklist.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, UiTheme.dp(this, 2), 0, UiTheme.dp(this, 2));

            android.widget.CheckBox cb = new android.widget.CheckBox(this);
            cb.setChecked(ci.isChecked);
            cb.setText(ci.text);
            cb.setTextSize(13.5f);
            cb.setTextColor(ci.isChecked ? UiTheme.textMuted(this) : UiTheme.textPrimary(this));
            cb.setOnCheckedChangeListener((b, isChecked) -> {
                ci.isChecked = isChecked;
                cb.setTextColor(isChecked ? UiTheme.textMuted(this) : UiTheme.textPrimary(this));
            });
            row.addView(cb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView rm = new TextView(this);
            rm.setText("Remove");
            rm.setTextSize(12f);
            rm.setTextColor(UiTheme.urgent(this));
            rm.setPadding(UiTheme.dp(this, 8), UiTheme.dp(this, 4), UiTheme.dp(this, 4), UiTheme.dp(this, 4));
            rm.setOnClickListener(v -> {
                checklist.remove(idx);
                refreshChecklistUi();
            });
            row.addView(rm);
            checklistContainer.addView(row);
        }
    }

    private void refreshModeUi() {
        if (item.isInbox) {
            modeInboxBtn.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCard(this), UiTheme.borderSubtle(this), 10));
            modeInboxBtn.setTypeface(Typeface.DEFAULT_BOLD);
            modeInboxBtn.setTextColor(UiTheme.primary(this));
            modeReminderBtn.setBackground(null);
            modeReminderBtn.setTypeface(Typeface.DEFAULT);
            modeReminderBtn.setTextColor(UiTheme.textSecondary(this));
            scheduleSection.setVisibility(View.GONE);
        } else {
            modeReminderBtn.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCard(this), UiTheme.borderSubtle(this), 10));
            modeReminderBtn.setTypeface(Typeface.DEFAULT_BOLD);
            modeReminderBtn.setTextColor(UiTheme.primary(this));
            modeInboxBtn.setBackground(null);
            modeInboxBtn.setTypeface(Typeface.DEFAULT);
            modeInboxBtn.setTextColor(UiTheme.textSecondary(this));
            scheduleSection.setVisibility(View.VISIBLE);
        }
    }

    private void refreshTagsRow() {
        tagChipsRow.removeAllViews();
        for (Tag tag : repo.getAllTags()) {
            boolean selected = item.tagId == tag.id;
            TextView chip = new TextView(this);
            chip.setText(tag.name);
            chip.setTextSize(12.5f);
            chip.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            chip.setTextColor(selected ? 0xFFFFFFFF : UiTheme.textPrimary(this));
            chip.setBackground(UiTheme.cardDrawable(this,
                    selected ? tag.colorHex : UiTheme.bgCardAlt(this),
                    selected ? 0 : UiTheme.borderSubtle(this), 14));
            chip.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 6), UiTheme.dp(this, 12), UiTheme.dp(this, 6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = UiTheme.dp(this, 8);
            chip.setOnClickListener(v -> {
                item.tagId = (item.tagId == tag.id) ? 0L : tag.id;
                refreshTagsRow();
            });
            tagChipsRow.addView(chip, lp);
        }
        TextView newTag = new TextView(this);
        newTag.setText("+ New Tag");
        newTag.setTextSize(12.5f);
        newTag.setTextColor(UiTheme.textSecondary(this));
        newTag.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCard(this), UiTheme.borderSubtle(this), 14));
        newTag.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 6), UiTheme.dp(this, 12), UiTheme.dp(this, 6));
        newTag.setOnClickListener(v -> TagDialogHelper.showTagDialog(this, null, t -> {
            item.tagId = t.id;
            refreshTagsRow();
        }));
        tagChipsRow.addView(newTag);
    }

    private void refreshDateTimeButtons() {
        dateBtn.setText(selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())));
        timeBtn.setText(RecurrenceEngine.formatTime(selectedHour, selectedMinute));
    }

    private void setRepeatType(RepeatType type) {
        item.repeatType = type;
        if (type == RepeatType.CUSTOM_DAYS && item.repeatDaysMask == 0) {
            item.repeatDaysMask = RecurrenceEngine.dayOfWeekToBit(selectedDate.getDayOfWeek());
        }
        refreshRepeatUi();
    }

    private void refreshRepeatUi() {
        styleChoice(repeatOnceBtn, item.repeatType == RepeatType.NONE);
        styleChoice(repeatDailyBtn, item.repeatType == RepeatType.DAILY);
        styleChoice(repeatCustomBtn, item.repeatType == RepeatType.CUSTOM_DAYS);
        styleChoice(repeatMonthlyBtn, item.repeatType == RepeatType.MONTHLY);
        styleChoice(repeatAfterBtn, item.repeatType == RepeatType.INTERVAL_AFTER_COMPLETION);

        customDaysRow.setVisibility(item.repeatType == RepeatType.CUSTOM_DAYS ? View.VISIBLE : View.GONE);
        intervalAfterRow.setVisibility(item.repeatType == RepeatType.INTERVAL_AFTER_COMPLETION ? View.VISIBLE : View.GONE);

        for (int i = 0; i < 7; i++) {
            boolean on = (item.repeatDaysMask & (1 << i)) != 0;
            dayBtns[i].setTextColor(on ? 0xFFFFFFFF : UiTheme.textPrimary(this));
            dayBtns[i].setBackground(UiTheme.cardDrawable(this,
                    on ? UiTheme.primary(this) : UiTheme.bgCardAlt(this),
                    on ? 0 : UiTheme.borderSubtle(this), 18));
        }

        if (item.repeatType == RepeatType.INTERVAL_AFTER_COMPLETION) {
            intervalChipsRow.removeAllViews();
            int[] dayChoices = {3, 7, 14, 30};
            for (int d : dayChoices) {
                TextView ch = makeChoiceChip(d + "d", v -> {
                    item.repeatIntervalDays = d;
                    refreshRepeatUi();
                });
                styleChoice(ch, item.repeatIntervalDays == d);
                intervalChipsRow.addView(ch);
            }
            TextView customCh = makeChoiceChip("Custom", v -> {
                EditText et = new EditText(this);
                et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
                et.setText(String.valueOf(Math.max(1, item.repeatIntervalDays)));
                new AlertDialog.Builder(this)
                        .setTitle("Repeat Every N Days After Done")
                        .setView(et)
                        .setPositiveButton("OK", (dlg, w) -> {
                            try {
                                int n = Integer.parseInt(et.getText().toString().trim());
                                item.repeatIntervalDays = Math.max(1, n);
                                refreshRepeatUi();
                            } catch (NumberFormatException ignored) {}
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });
            boolean isCustom = item.repeatIntervalDays != 3 && item.repeatIntervalDays != 7
                    && item.repeatIntervalDays != 14 && item.repeatIntervalDays != 30;
            if (isCustom) {
                customCh.setText(item.repeatIntervalDays + "d");
            }
            styleChoice(customCh, isCustom);
            intervalChipsRow.addView(customCh);
        }
    }

    private void styleChoice(TextView tv, boolean active) {
        tv.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setTextColor(active ? 0xFFFFFFFF : UiTheme.textPrimary(this));
        tv.setBackground(UiTheme.cardDrawable(this,
                active ? UiTheme.primary(this) : UiTheme.bgCardAlt(this),
                active ? 0 : UiTheme.borderSubtle(this), 14));
    }

    private void refreshRetryRow() {
        retryChipsRow.removeAllViews();
        for (int val : RETRY_VALUES) {
            boolean selected = item.retryIntervalMinutes == val;
            TextView chip = new TextView(this);
            chip.setText(RetryPolicy.formatIntervalLabel(val));
            chip.setTextSize(12.5f);
            styleChoice(chip, selected);
            chip.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 7), UiTheme.dp(this, 12), UiTheme.dp(this, 7));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = UiTheme.dp(this, 8);
            chip.setOnClickListener(v -> {
                item.retryIntervalMinutes = val;
                refreshRetryRow();
            });
            retryChipsRow.addView(chip, lp);
        }
    }

    private void refreshAttachmentsList() {
        attachmentsList.removeAllViews();
        if (attachments.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No attachments yet. Add PDFs, images, documents, or web links.");
            empty.setTextSize(12.5f);
            empty.setTextColor(UiTheme.textMuted(this));
            attachmentsList.addView(empty);
            return;
        }
        for (int i = 0; i < attachments.size(); i++) {
            final int idx = i;
            Attachment att = attachments.get(i);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCardAlt(this), UiTheme.borderSubtle(this), 12));
            int p = UiTheme.dp(this, 10);
            row.setPadding(p, p, p, p);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = UiTheme.dp(this, 8);
            row.setLayoutParams(rlp);

            String kind = att.type == Attachment.Type.WEB_LINK ? "Web Link"
                    : (att.type == Attachment.Type.INTERNAL_COPY ? "Saved Copy" : "Local Reference");
            TextView nameTv = new TextView(this);
            nameTv.setText(kind + " · " + att.displayName);
            nameTv.setTextSize(13.5f);
            nameTv.setTypeface(Typeface.DEFAULT_BOLD);
            nameTv.setTextColor(UiTheme.textPrimary(this));
            row.addView(nameTv);

            TextView ctxTv = new TextView(this);
            String noteText = (att.contextNote != null && !att.contextNote.trim().isEmpty())
                    ? "Where I left off: " + att.contextNote.trim()
                    : "Tap 'Context Note' to save page number or where you left off";
            ctxTv.setText(noteText);
            ctxTv.setTextSize(12f);
            ctxTv.setTextColor(UiTheme.textSecondary(this));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = UiTheme.dp(this, 4);
            row.addView(ctxTv, clp);

            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            btns.setGravity(Gravity.END);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = UiTheme.dp(this, 8);

            btns.addView(makeSmallBtn("Open", UiTheme.primary(this), v -> AttachmentOpener.open(this, att)));
            btns.addView(makeSmallBtn("Context Note", UiTheme.textPrimary(this), v ->
                    AttachmentEditorHelper.promptEditContext(this, att, newCtx -> {
                        att.contextNote = newCtx;
                        refreshAttachmentsList();
                    })));
            btns.addView(makeSmallBtn("Remove", UiTheme.urgent(this), v -> {
                attachments.remove(idx);
                refreshAttachmentsList();
            }));
            row.addView(btns, blp);

            attachmentsList.addView(row);
        }
    }

    private TextView makeSmallBtn(String text, int color, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(color);
        tv.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 4), UiTheme.dp(this, 4), UiTheme.dp(this, 4));
        tv.setOnClickListener(click);
        return tv;
    }

    private void pickDate() {
        new DatePickerDialog(this, (view, y, m, d) -> {
            selectedDate = LocalDate.of(y, m + 1, d);
            refreshDateTimeButtons();
        }, selectedDate.getYear(), selectedDate.getMonthValue() - 1, selectedDate.getDayOfMonth()).show();
    }

    private void pickTime() {
        new TimePickerDialog(this, (view, h, m) -> {
            selectedHour = h;
            selectedMinute = m;
            refreshDateTimeButtons();
        }, selectedHour, selectedMinute, false).show();
    }

    private void applyPresetHours(int hours) {
        ZonedDateTime target = ZonedDateTime.now().plusHours(hours).withSecond(0).withNano(0);
        selectedDate = target.toLocalDate();
        selectedHour = target.getHour();
        selectedMinute = target.getMinute();
        refreshDateTimeButtons();
    }

    private void applyPresetTime(LocalDate date, int hour, int minute) {
        selectedDate = date;
        selectedHour = hour;
        selectedMinute = minute;
        refreshDateTimeButtons();
    }

    private void openFilePicker() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, REQ_PICK_FILE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            AttachmentEditorHelper.promptForPickedFile(this, uri, att -> {
                attachments.add(att);
                refreshAttachmentsList();
            });
        }
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("Delete Item?")
                .setMessage("This will cancel its alarms and remove saved copies of attachments.")
                .setPositiveButton("Delete", (d, w) -> {
                    AlarmScheduler.cancelAllAlarmsForItem(this, item.id);
                    NotificationHelper.cancelNotification(this, item.id);
                    repo.deleteItem(item.id);
                    sendRefreshBroadcast();
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void saveAndExit() {
        String title = titleEt.getText().toString().trim();
        if (title.isEmpty()) {
            Toast.makeText(this, "Please enter a title", Toast.LENGTH_SHORT).show();
            return;
        }
        long now = System.currentTimeMillis();
        item.title = title;
        item.notes = notesEt.getText().toString().trim();
        item.updatedAt = now;
        if (item.createdAt <= 0) item.createdAt = now;

        if (item.isInbox) {
            item.nextTriggerAt = 0L;
            item.isActiveNotification = false;
            item.nextRetryAt = 0L;
            item.snoozedUntil = 0L;
            item.retryCount = 0;
        } else {
            item.isCompleted = false;
            item.hourOfDay = selectedHour;
            item.minute = selectedMinute;
            item.isActiveNotification = false;
            item.nextRetryAt = 0L;
            item.snoozedUntil = 0L;
            item.retryCount = 0;
            item.nextTriggerAt = RecurrenceEngine.computeInitialTrigger(
                    selectedDate,
                    selectedHour,
                    selectedMinute,
                    item.repeatType,
                    item.repeatDaysMask,
                    now,
                    false,
                    ZoneId.systemDefault()
            );
        }

        ReminderItem saved = repo.saveItem(item);
        repo.replaceItemAttachments(saved.id, attachments);
        repo.replaceItemChecklist(saved.id, checklist);

        NotificationHelper.cancelNotification(this, saved.id);
        if (saved.isInbox) {
            AlarmScheduler.cancelAllAlarmsForItem(this, saved.id);
        } else {
            AlarmScheduler.scheduleItemAlarms(this, saved);
        }
        com.reminduntildone.service.KeepAliveService.sync(this);
        sendRefreshBroadcast();
        finish();
    }

    private void sendRefreshBroadcast() {
        Intent uiRefresh = new Intent(RemindApp.ACTION_DATA_CHANGED);
        uiRefresh.setPackage(getPackageName());
        sendBroadcast(uiRefresh);
    }
}
