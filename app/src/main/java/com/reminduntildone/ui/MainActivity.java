package com.reminduntildone.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.reminduntildone.R;
import com.reminduntildone.RemindApp;
import com.reminduntildone.alarm.AlarmScheduler;
import com.reminduntildone.alarm.NotificationHelper;
import com.reminduntildone.data.AttachmentStorage;
import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.data.SettingsStore;
import com.reminduntildone.logic.RecurrenceEngine;
import com.reminduntildone.logic.ReminderStateMachine;
import com.reminduntildone.logic.RetryPolicy;
import com.reminduntildone.model.AppSettings;
import com.reminduntildone.model.Attachment;
import com.reminduntildone.model.ChecklistItem;
import com.reminduntildone.model.CompletionRecord;
import com.reminduntildone.model.ReminderItem;
import com.reminduntildone.model.Tag;
import com.reminduntildone.service.KeepAliveService;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {
    public static final String EXTRA_OPEN_ITEM_ID = "open_item_id";
    private static final int TAB_INBOX = 0;
    private static final int TAB_REMINDERS = 1;
    private static final int TAB_HISTORY = 2;
    private static final int REQ_NOTIF_PERM = 1001;

    private ReminderRepository repo;
    private int appliedThemeMode;
    private int appliedLanguageMode;
    private int currentTab = TAB_REMINDERS;
    private long selectedTagId = 0L;
    private String searchQuery = "";
    private boolean searchVisible = false;

    private LinearLayout rootLayout;
    private LinearLayout searchBarContainer;
    private EditText searchEt;
    private LinearLayout permissionBanner;
    private TextView permissionText;
    private LinearLayout tagChipsContainer;
    private ListView listView;
    private LinearLayout emptyStateView;
    private TextView emptyTitleTv;
    private TextView emptyBodyTv;
    private TextView clearHistoryBtn;

    private TextView tabInboxBtn;
    private TextView tabRemindersBtn;
    private TextView tabHistoryBtn;
    private TextView fabBtn;

    private final List<Object> displayedEntries = new ArrayList<>();
    private Map<Long, Tag> tagMap;
    private Map<Long, List<Attachment>> attachMap;
    private Map<Long, List<ChecklistItem>> checklistMap;
    private ItemsAdapter adapter;

    private final BroadcastReceiver dataChangedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshData();
        }
    };

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        UiTheme.applyActivityTheme(this, false);
        appliedThemeMode = SettingsStore.getThemeMode(this);
        appliedLanguageMode = SettingsStore.getLanguageMode(this);
        super.onCreate(savedInstanceState);
        repo = ReminderRepository.getInstance(this);

        buildUi();
        handleLaunchIntent(getIntent());

        if (Build.VERSION.SDK_INT >= 33 && !NotificationHelper.hasNotificationPermission(this)) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF_PERM);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchIntent(intent);
    }

    private void handleLaunchIntent(Intent intent) {
        if (intent == null) return;
        long openId = intent.getLongExtra(EXTRA_OPEN_ITEM_ID, -1L);
        if (openId > 0) {
            intent.removeExtra(EXTRA_OPEN_ITEM_ID);
            Intent edit = new Intent(this, ItemEditorActivity.class);
            edit.putExtra(ItemEditorActivity.EXTRA_ITEM_ID, openId);
            startActivity(edit);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (SettingsStore.getThemeMode(this) != appliedThemeMode
                || SettingsStore.getLanguageMode(this) != appliedLanguageMode) {
            recreate();
            return;
        }
        IntentFilter filter = new IntentFilter(RemindApp.ACTION_DATA_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(dataChangedReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(dataChangedReceiver, filter);
        }
        updatePermissionBanner();
        refreshData();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(dataChangedReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }

    private void buildUi() {
        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(UiTheme.bgScreen(this));
        rootLayout.setFitsSystemWindows(true);

        // Top Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(UiTheme.bgBar(this));
        int hPad = UiTheme.dp(this, 16);
        int vPad = UiTheme.dp(this, 12);
        topBar.setPadding(hPad, vPad, UiTheme.dp(this, 8), vPad);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView appTitle = new TextView(this);
        appTitle.setText(R.string.launcher_label);
        appTitle.setTextSize(21f);
        appTitle.setTypeface(Typeface.DEFAULT_BOLD);
        appTitle.setTextColor(UiTheme.textPrimary(this));
        titleCol.addView(appTitle);

        TextView tagline = new TextView(this);
        tagline.setText(R.string.tagline);
        tagline.setTextSize(12f);
        tagline.setTextColor(UiTheme.textSecondary(this));
        titleCol.addView(tagline);
        topBar.addView(titleCol);

        ImageButton themeBtn = makeIconButton(R.drawable.ic_theme, getString(R.string.set_appearance));
        themeBtn.setOnClickListener(v -> toggleThemeMode());
        topBar.addView(themeBtn);

        ImageButton searchBtn = makeIconButton(R.drawable.ic_search, getString(R.string.hint_search));
        searchBtn.setOnClickListener(v -> toggleSearch());
        topBar.addView(searchBtn);

        ImageButton settingsBtn = makeIconButton(R.drawable.ic_settings, getString(R.string.title_settings));
        settingsBtn.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        topBar.addView(settingsBtn);

        rootLayout.addView(topBar);
        rootLayout.addView(makeDivider());

        // Search Bar
        searchBarContainer = new LinearLayout(this);
        searchBarContainer.setOrientation(LinearLayout.HORIZONTAL);
        searchBarContainer.setGravity(Gravity.CENTER_VERTICAL);
        searchBarContainer.setBackgroundColor(UiTheme.bgBar(this));
        searchBarContainer.setPadding(hPad, UiTheme.dp(this, 6), hPad, UiTheme.dp(this, 10));
        searchBarContainer.setVisibility(View.GONE);

        searchEt = new EditText(this);
        searchEt.setHint(R.string.hint_search);
        searchEt.setTextSize(14f);
        searchEt.setTextColor(UiTheme.textPrimary(this));
        searchEt.setHintTextColor(UiTheme.textMuted(this));
        searchEt.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCardAlt(this), UiTheme.borderSubtle(this), 12));
        searchEt.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 9), UiTheme.dp(this, 12), UiTheme.dp(this, 9));
        searchEt.setSingleLine(true);
        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString() : "";
                refreshListOnly();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        searchBarContainer.addView(searchEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView clearSearchBtn = new TextView(this);
        clearSearchBtn.setText(R.string.btn_clear);
        clearSearchBtn.setTextSize(13f);
        clearSearchBtn.setTextColor(UiTheme.primary(this));
        clearSearchBtn.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 8), UiTheme.dp(this, 4), UiTheme.dp(this, 8));
        clearSearchBtn.setOnClickListener(v -> {
            searchEt.setText("");
            toggleSearch();
        });
        searchBarContainer.addView(clearSearchBtn);
        rootLayout.addView(searchBarContainer);

        // Permission Banner
        permissionBanner = new LinearLayout(this);
        permissionBanner.setOrientation(LinearLayout.HORIZONTAL);
        permissionBanner.setGravity(Gravity.CENTER_VERTICAL);
        permissionBanner.setBackgroundColor(UiTheme.warnSoft(this));
        permissionBanner.setPadding(hPad, UiTheme.dp(this, 10), hPad, UiTheme.dp(this, 10));
        permissionBanner.setVisibility(View.GONE);

        permissionText = new TextView(this);
        permissionText.setTextSize(13f);
        permissionText.setTextColor(UiTheme.textPrimary(this));
        permissionBanner.addView(permissionText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView fixPermBtn = new TextView(this);
        fixPermBtn.setText(R.string.btn_enable);
        fixPermBtn.setTypeface(Typeface.DEFAULT_BOLD);
        fixPermBtn.setTextSize(13f);
        fixPermBtn.setTextColor(0xFFFFFFFF);
        fixPermBtn.setBackground(UiTheme.cardDrawable(this, UiTheme.warn(this), 0, 8));
        fixPermBtn.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 6), UiTheme.dp(this, 12), UiTheme.dp(this, 6));
        fixPermBtn.setOnClickListener(v -> handlePermissionFix());
        permissionBanner.addView(fixPermBtn);
        rootLayout.addView(permissionBanner);

        // Tag Filter Strip
        HorizontalScrollView tagScroll = new HorizontalScrollView(this);
        tagScroll.setHorizontalScrollBarEnabled(false);
        tagScroll.setBackgroundColor(UiTheme.bgScreen(this));
        tagChipsContainer = new LinearLayout(this);
        tagChipsContainer.setOrientation(LinearLayout.HORIZONTAL);
        tagChipsContainer.setPadding(hPad, UiTheme.dp(this, 10), hPad, UiTheme.dp(this, 6));
        tagScroll.addView(tagChipsContainer);
        rootLayout.addView(tagScroll);

        // Clear history bar
        clearHistoryBtn = new TextView(this);
        clearHistoryBtn.setText(R.string.btn_clear_history);
        clearHistoryBtn.setTextSize(13f);
        clearHistoryBtn.setTypeface(Typeface.DEFAULT_BOLD);
        clearHistoryBtn.setTextColor(UiTheme.urgent(this));
        clearHistoryBtn.setGravity(Gravity.END);
        clearHistoryBtn.setPadding(hPad, UiTheme.dp(this, 4), hPad, UiTheme.dp(this, 6));
        clearHistoryBtn.setVisibility(View.GONE);
        clearHistoryBtn.setOnClickListener(v -> confirmClearHistory());
        rootLayout.addView(clearHistoryBtn);

        // Center FrameLayout
        android.widget.FrameLayout contentFrame = new android.widget.FrameLayout(this);
        LinearLayout.LayoutParams frameLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        contentFrame.setLayoutParams(frameLp);

        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setClipToPadding(false);
        listView.setPadding(hPad, UiTheme.dp(this, 4), hPad, UiTheme.dp(this, 88));
        adapter = new ItemsAdapter();
        listView.setAdapter(adapter);
        contentFrame.addView(listView, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Empty State
        emptyStateView = new LinearLayout(this);
        emptyStateView.setOrientation(LinearLayout.VERTICAL);
        emptyStateView.setGravity(Gravity.CENTER);
        emptyStateView.setPadding(UiTheme.dp(this, 32), UiTheme.dp(this, 32), UiTheme.dp(this, 32), UiTheme.dp(this, 72));
        emptyTitleTv = new TextView(this);
        emptyTitleTv.setTextSize(17f);
        emptyTitleTv.setTypeface(Typeface.DEFAULT_BOLD);
        emptyTitleTv.setTextColor(UiTheme.textPrimary(this));
        emptyTitleTv.setGravity(Gravity.CENTER);
        emptyStateView.addView(emptyTitleTv);

        emptyBodyTv = new TextView(this);
        emptyBodyTv.setTextSize(14f);
        emptyBodyTv.setTextColor(UiTheme.textSecondary(this));
        emptyBodyTv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ebLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ebLp.topMargin = UiTheme.dp(this, 8);
        emptyStateView.addView(emptyBodyTv, ebLp);
        contentFrame.addView(emptyStateView);

        // FAB
        fabBtn = new TextView(this);
        fabBtn.setText(R.string.btn_fast_add);
        fabBtn.setTextSize(15f);
        fabBtn.setTypeface(Typeface.DEFAULT_BOLD);
        fabBtn.setTextColor(0xFFFFFFFF);
        fabBtn.setGravity(Gravity.CENTER);
        fabBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primary(this), 0, 26));
        fabBtn.setElevation(UiTheme.dp(this, 6));
        fabBtn.setPadding(UiTheme.dp(this, 20), UiTheme.dp(this, 13), UiTheme.dp(this, 20), UiTheme.dp(this, 13));
        android.widget.FrameLayout.LayoutParams fabLp = new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fabLp.gravity = Gravity.BOTTOM | Gravity.END;
        fabLp.rightMargin = UiTheme.dp(this, 18);
        fabLp.bottomMargin = UiTheme.dp(this, 16);
        fabBtn.setOnClickListener(v -> showFastAddDialog());
        contentFrame.addView(fabBtn, fabLp);

        rootLayout.addView(contentFrame);
        rootLayout.addView(makeDivider());

        // Bottom Navigation Bar
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setBackgroundColor(UiTheme.bgBar(this));
        bottomBar.setPadding(UiTheme.dp(this, 8), UiTheme.dp(this, 8), UiTheme.dp(this, 8), UiTheme.dp(this, 10));

        tabInboxBtn = makeBottomTab(getString(R.string.tab_inbox), TAB_INBOX);
        tabRemindersBtn = makeBottomTab(getString(R.string.tab_reminders), TAB_REMINDERS);
        tabHistoryBtn = makeBottomTab(getString(R.string.tab_history), TAB_HISTORY);

        bottomBar.addView(tabInboxBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bottomBar.addView(tabRemindersBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bottomBar.addView(tabHistoryBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rootLayout.addView(bottomBar);

        setContentView(rootLayout);
        updateTabStyles();
    }

    private ImageButton makeIconButton(int iconRes, String desc) {
        ImageButton btn = new ImageButton(this);
        btn.setImageResource(iconRes);
        btn.setContentDescription(desc);
        btn.setColorFilter(UiTheme.textPrimary(this));
        btn.setBackground(UiTheme.rippleCard(this, 0x00000000, 0, 20));
        int p = UiTheme.dp(this, 10);
        btn.setPadding(p, p, p, p);
        btn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        return btn;
    }

    private View makeDivider() {
        View v = new View(this);
        v.setBackgroundColor(UiTheme.borderSubtle(this));
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiTheme.dp(this, 1)));
        return v;
    }

    private TextView makeBottomTab(String label, int tabIndex) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(13.5f);
        tv.setPadding(UiTheme.dp(this, 6), UiTheme.dp(this, 10), UiTheme.dp(this, 6), UiTheme.dp(this, 10));
        tv.setOnClickListener(v -> {
            currentTab = tabIndex;
            updateTabStyles();
            refreshListOnly();
        });
        return tv;
    }

    private void updateTabStyles() {
        styleTab(tabInboxBtn, currentTab == TAB_INBOX);
        styleTab(tabRemindersBtn, currentTab == TAB_REMINDERS);
        styleTab(tabHistoryBtn, currentTab == TAB_HISTORY);
        fabBtn.setVisibility(currentTab == TAB_HISTORY ? View.GONE : View.VISIBLE);
    }

    private void styleTab(TextView tv, boolean active) {
        if (active) {
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setTextColor(UiTheme.primary(this));
            tv.setBackground(UiTheme.cardDrawable(this, UiTheme.primarySoft(this), 0, 14));
        } else {
            tv.setTypeface(Typeface.DEFAULT);
            tv.setTextColor(UiTheme.textSecondary(this));
            tv.setBackground(null);
        }
    }

    private void toggleThemeMode() {
        AppSettings s = SettingsStore.load(this);
        boolean currentlyDark = UiTheme.isDark(this);
        s.themeMode = currentlyDark ? AppSettings.THEME_LIGHT : AppSettings.THEME_DARK;
        SettingsStore.save(this, s);
        Toast.makeText(this,
                getString(s.themeMode == AppSettings.THEME_DARK ? R.string.theme_dark : R.string.theme_light),
                Toast.LENGTH_SHORT).show();
        recreate();
    }

    private void toggleSearch() {
        searchVisible = !searchVisible;
        searchBarContainer.setVisibility(searchVisible ? View.VISIBLE : View.GONE);
        if (searchVisible) {
            searchEt.requestFocus();
        } else {
            searchQuery = "";
            searchEt.setText("");
            refreshListOnly();
        }
    }

    private void updatePermissionBanner() {
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
        boolean batteryExempt = pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());

        if (Build.VERSION.SDK_INT >= 33 && !NotificationHelper.hasNotificationPermission(this)) {
            permissionText.setText(R.string.perm_notif_missing);
            permissionBanner.setVisibility(View.VISIBLE);
        } else if (!AlarmScheduler.canScheduleExact(this)) {
            permissionText.setText(R.string.perm_exact_missing);
            permissionBanner.setVisibility(View.VISIBLE);
        } else if (!batteryExempt) {
            permissionText.setText(R.string.perm_battery_restricted);
            permissionBanner.setVisibility(View.VISIBLE);
        } else {
            permissionBanner.setVisibility(View.GONE);
        }
    }

    private void handlePermissionFix() {
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
        boolean batteryExempt = pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());

        if (Build.VERSION.SDK_INT >= 33 && !NotificationHelper.hasNotificationPermission(this)) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF_PERM);
        } else if (Build.VERSION.SDK_INT >= 31 && !AlarmScheduler.canScheduleExact(this)) {
            Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } else if (!batteryExempt) {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF_PERM) {
            KeepAliveService.sync(this);
            updatePermissionBanner();
        }
    }

    private void refreshData() {
        tagMap = repo.getTagMap();
        attachMap = repo.getAttachmentsGroupedByItem();
        checklistMap = repo.getChecklistsGroupedByItem();
        rebuildTagChips();
        refreshListOnly();
        KeepAliveService.sync(this);
    }

    private void rebuildTagChips() {
        tagChipsContainer.removeAllViews();
        addTagChip(0L, getString(R.string.tag_all), UiTheme.primary(this));
        for (Tag tag : repo.getAllTags()) {
            addTagChip(tag.id, tag.name, tag.colorHex);
        }
        TextView addTag = new TextView(this);
        addTag.setText(R.string.tag_add_short);
        addTag.setTextSize(12.5f);
        addTag.setTextColor(UiTheme.textSecondary(this));
        addTag.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCard(this), UiTheme.borderSubtle(this), 16));
        addTag.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 6), UiTheme.dp(this, 12), UiTheme.dp(this, 6));
        addTag.setOnClickListener(v -> TagDialogHelper.showTagDialog(this, null, tag -> refreshData()));
        tagChipsContainer.addView(addTag);
    }

    private void addTagChip(long tagId, String label, int color) {
        boolean selected = selectedTagId == tagId;
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(12.5f);
        chip.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        if (selected) {
            chip.setTextColor(0xFFFFFFFF);
            chip.setBackground(UiTheme.cardDrawable(this, color, 0, 16));
        } else {
            chip.setTextColor(UiTheme.textPrimary(this));
            chip.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCard(this), UiTheme.borderSubtle(this), 16));
        }
        chip.setPadding(UiTheme.dp(this, 13), UiTheme.dp(this, 6), UiTheme.dp(this, 13), UiTheme.dp(this, 6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = UiTheme.dp(this, 8);
        chip.setOnClickListener(v -> {
            selectedTagId = tagId;
            rebuildTagChips();
            refreshListOnly();
        });
        tagChipsContainer.addView(chip, lp);
    }

    private void refreshListOnly() {
        tagMap = repo.getTagMap();
        attachMap = repo.getAttachmentsGroupedByItem();
        checklistMap = repo.getChecklistsGroupedByItem();
        displayedEntries.clear();

        int inboxCount = repo.getInboxItems(null, 0L).size();
        int remCount = repo.getActiveReminders(null, 0L).size();
        tabInboxBtn.setText(inboxCount > 0
                ? getString(R.string.tab_inbox_count, inboxCount)
                : getString(R.string.tab_inbox));
        tabRemindersBtn.setText(remCount > 0
                ? getString(R.string.tab_reminders_count, remCount)
                : getString(R.string.tab_reminders));

        if (currentTab == TAB_INBOX) {
            displayedEntries.addAll(repo.getInboxItems(searchQuery, selectedTagId));
            clearHistoryBtn.setVisibility(View.GONE);
            emptyTitleTv.setText(R.string.empty_inbox_title);
            emptyBodyTv.setText(R.string.empty_inbox_body);
        } else if (currentTab == TAB_REMINDERS) {
            displayedEntries.addAll(repo.getActiveReminders(searchQuery, selectedTagId));
            clearHistoryBtn.setVisibility(View.GONE);
            emptyTitleTv.setText(R.string.empty_reminders_title);
            emptyBodyTv.setText(R.string.empty_reminders_body);
        } else {
            List<ReminderItem> completed = repo.getCompletedItems(searchQuery, selectedTagId);
            List<CompletionRecord> logs = repo.getCompletionRecords(searchQuery);
            displayedEntries.addAll(completed);
            for (CompletionRecord rec : logs) {
                if (rec.wasRepeating) {
                    displayedEntries.add(rec);
                }
            }
            clearHistoryBtn.setVisibility(displayedEntries.isEmpty() ? View.GONE : View.VISIBLE);
            emptyTitleTv.setText(R.string.empty_history_title);
            emptyBodyTv.setText(R.string.empty_history_body);
        }

        emptyStateView.setVisibility(displayedEntries.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void showFastAddDialog() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiTheme.dp(this, 18);
        root.setPadding(pad, UiTheme.dp(this, 12), pad, UiTheme.dp(this, 6));

        EditText titleEt = new EditText(this);
        titleEt.setHint(currentTab == TAB_INBOX
                ? getString(R.string.fast_add_hint_inbox)
                : getString(R.string.fast_add_hint_rem));
        titleEt.setTextSize(16f);
        root.addView(titleEt);

        EditText noteEt = new EditText(this);
        noteEt.setHint(R.string.fast_add_note_hint);
        noteEt.setTextSize(14f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiTheme.dp(this, 8);
        root.addView(noteEt, lp);

        CheckBox scheduleCb = new CheckBox(this);
        scheduleCb.setText(R.string.fast_add_sched_cb);
        scheduleCb.setChecked(currentTab == TAB_REMINDERS);
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cbLp.topMargin = UiTheme.dp(this, 10);
        root.addView(scheduleCb, cbLp);

        List<Tag> tags = repo.getAllTags();
        final long[] chosenTagId = {selectedTagId};
        HorizontalScrollView tagHs = new HorizontalScrollView(this);
        tagHs.setHorizontalScrollBarEnabled(false);
        LinearLayout tagRow = new LinearLayout(this);
        tagRow.setOrientation(LinearLayout.HORIZONTAL);
        tagRow.setPadding(0, UiTheme.dp(this, 8), 0, UiTheme.dp(this, 4));
        final List<TextView> tagBtns = new ArrayList<>();
        for (Tag t : tags) {
            TextView b = new TextView(this);
            b.setText(t.name);
            b.setTextSize(12f);
            b.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 5), UiTheme.dp(this, 10), UiTheme.dp(this, 5));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.rightMargin = UiTheme.dp(this, 6);
            b.setTag(t);
            styleFastTag(b, t, chosenTagId[0] == t.id);
            b.setOnClickListener(v -> {
                chosenTagId[0] = (chosenTagId[0] == t.id) ? 0L : t.id;
                for (TextView other : tagBtns) {
                    Tag ot = (Tag) other.getTag();
                    styleFastTag(other, ot, chosenTagId[0] == ot.id);
                }
            });
            tagBtns.add(b);
            tagRow.addView(b, blp);
        }
        tagHs.addView(tagRow);
        root.addView(tagHs);

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(currentTab == TAB_INBOX ? R.string.title_quick_add : R.string.btn_fast_add)
                .setView(root)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    String title = titleEt.getText().toString().trim();
                    if (title.isEmpty()) {
                        Toast.makeText(this, getString(R.string.toast_enter_title), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    ReminderItem item = new ReminderItem();
                    item.title = title;
                    item.notes = noteEt.getText().toString().trim();
                    item.tagId = chosenTagId[0];
                    long now = System.currentTimeMillis();
                    item.createdAt = now;
                    item.updatedAt = now;

                    if (scheduleCb.isChecked()) {
                        item.isInbox = false;
                        java.time.ZonedDateTime zdt = java.time.Instant.ofEpochMilli(now)
                                .atZone(ZoneId.systemDefault())
                                .plusHours(1)
                                .withSecond(0)
                                .withNano(0);
                        item.hourOfDay = zdt.getHour();
                        item.minute = zdt.getMinute();
                        item.nextTriggerAt = zdt.toInstant().toEpochMilli();
                    } else {
                        item.isInbox = true;
                    }
                    ReminderItem saved = repo.saveItem(item);
                    String url = AttachmentStorage.extractFirstUrl(item.notes);
                    if (url != null) {
                        Attachment link = AttachmentStorage.createWebLink(url, null, "");
                        link.itemId = saved.id;
                        repo.saveAttachment(link);
                    }
                    if (!saved.isInbox) {
                        AlarmScheduler.scheduleItemAlarms(this, saved);
                    }
                    refreshData();
                })
                .setNeutralButton(R.string.fast_add_full_editor, (d, w) -> {
                    Intent edit = new Intent(this, ItemEditorActivity.class);
                    edit.putExtra(ItemEditorActivity.EXTRA_INITIAL_INBOX, !scheduleCb.isChecked());
                    edit.putExtra(ItemEditorActivity.EXTRA_INITIAL_TITLE, titleEt.getText().toString());
                    edit.putExtra(ItemEditorActivity.EXTRA_INITIAL_NOTES, noteEt.getText().toString());
                    edit.putExtra(ItemEditorActivity.EXTRA_INITIAL_TAG_ID, chosenTagId[0]);
                    startActivity(edit);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .create();
        dlg.show();
    }

    private void styleFastTag(TextView tv, Tag tag, boolean selected) {
        if (selected) {
            tv.setTextColor(0xFFFFFFFF);
            tv.setBackground(UiTheme.cardDrawable(this, tag.colorHex, 0, 14));
        } else {
            tv.setTextColor(UiTheme.textPrimary(this));
            tv.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCardAlt(this), UiTheme.borderSubtle(this), 14));
        }
    }

    private void convertInboxToReminderOneTap(ReminderItem item) {
        LocalDate today = LocalDate.now();
        DatePickerDialog dp = new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            LocalDate pickedDate = LocalDate.of(year, month + 1, dayOfMonth);
            int defHour = 19;
            int defMin = 0;
            TimePickerDialog tp = new TimePickerDialog(this, (tView, hourOfDay, minute) -> {
                ReminderItem updated = item.copy();
                updated.isInbox = false;
                updated.isCompleted = false;
                updated.hourOfDay = hourOfDay;
                updated.minute = minute;
                updated.repeatType = ReminderItem.RepeatType.NONE;
                updated.nextTriggerAt = RecurrenceEngine.computeInitialTrigger(
                        pickedDate, hourOfDay, minute, ReminderItem.RepeatType.NONE, 0,
                        System.currentTimeMillis(), false, ZoneId.systemDefault()
                );
                updated.updatedAt = System.currentTimeMillis();
                repo.saveItem(updated);
                AlarmScheduler.scheduleItemAlarms(this, updated);
                Toast.makeText(this,
                        getString(R.string.quick_add_scheduled_prefix,
                                LocalizedFormat.formatTrigger(this, updated.nextTriggerAt, System.currentTimeMillis(), ZoneId.systemDefault())),
                        Toast.LENGTH_SHORT).show();
                refreshData();
            }, defHour, defMin, false);
            tp.show();
        }, today.getYear(), today.getMonthValue() - 1, today.getDayOfMonth());
        dp.show();
    }

    private void handleMarkDone(ReminderItem item) {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        ReminderStateMachine.TransitionResult res = ReminderStateMachine.markDone(item, now, zone);
        repo.saveItem(res.item);
        Tag tag = item.tagId > 0 ? tagMap.get(item.tagId) : null;
        repo.addCompletionRecord(item, tag, now, res.wasEarlyCompletion);

        NotificationHelper.cancelNotification(this, item.id);
        AlarmScheduler.scheduleItemAlarms(this, res.item);

        if (res.rescheduledNextOccurrence) {
            String when = LocalizedFormat.formatTrigger(this, res.nextPrimaryAlarmAt, now, zone);
            String msg = res.wasEarlyCompletion
                    ? getString(R.string.toast_done_early, when)
                    : getString(R.string.toast_done_next, when);
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, getString(R.string.toast_marked_done), Toast.LENGTH_SHORT).show();
        }
        refreshData();
    }

    private void showDeferPicker(ReminderItem item) {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        java.time.ZonedDateTime nowZdt = java.time.Instant.ofEpochMilli(now).atZone(zone);

        java.time.ZonedDateTime tonight = nowZdt.toLocalDate().atTime(20, 0).atZone(zone);
        if (tonight.toInstant().toEpochMilli() <= now) {
            tonight = tonight.plusDays(1);
        }
        java.time.ZonedDateTime tomorrow9 = nowZdt.toLocalDate().plusDays(1).atTime(9, 0).atZone(zone);

        LocalDate sat = nowZdt.toLocalDate();
        while (sat.getDayOfWeek() != java.time.DayOfWeek.SATURDAY || !sat.isAfter(nowZdt.toLocalDate())) {
            sat = sat.plusDays(1);
        }
        java.time.ZonedDateTime weekend = sat.atTime(10, 0).atZone(zone);

        String[] labels = {
                getString(R.string.defer_15m),
                getString(R.string.defer_1h),
                getString(R.string.defer_tonight),
                getString(R.string.defer_tomorrow),
                getString(R.string.defer_weekend),
                getString(R.string.defer_custom)
        };
        long[] targets = {
                now + 15 * 60_000L,
                now + 60 * 60_000L,
                tonight.toInstant().toEpochMilli(),
                tomorrow9.toInstant().toEpochMilli(),
                weekend.toInstant().toEpochMilli(),
                -1L
        };

        new AlertDialog.Builder(this)
                .setTitle(R.string.defer_title)
                .setItems(labels, (d, which) -> {
                    if (targets[which] > 0) {
                        applyDefer(item, targets[which]);
                    } else {
                        convertInboxToReminderOneTap(item);
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void applyDefer(ReminderItem item, long targetMillis) {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        ReminderStateMachine.TransitionResult res =
                ReminderStateMachine.deferUntil(item, targetMillis, now, zone);
        repo.saveItem(res.item);
        NotificationHelper.cancelNotification(this, item.id);
        AlarmScheduler.scheduleItemAlarms(this, res.item);
        Toast.makeText(this,
                getString(R.string.toast_deferred, LocalizedFormat.formatTrigger(this, targetMillis, now, zone)),
                Toast.LENGTH_SHORT).show();
        refreshData();
    }

    private void handleTomorrow(ReminderItem item) {
        long now = System.currentTimeMillis();
        ReminderStateMachine.TransitionResult res =
                ReminderStateMachine.moveToTomorrow(item, now, ZoneId.systemDefault());
        repo.saveItem(res.item);
        NotificationHelper.cancelNotification(this, item.id);
        AlarmScheduler.scheduleItemAlarms(this, res.item);
        Toast.makeText(this, getString(R.string.toast_tomorrow), Toast.LENGTH_SHORT).show();
        refreshData();
    }

    private void handleRestoreItem(ReminderItem item) {
        ReminderItem restored = item.copy();
        restored.isCompleted = false;
        restored.completedAt = 0L;
        restored.isActiveNotification = false;
        restored.retryCount = 0;
        restored.nextRetryAt = 0L;
        restored.snoozedUntil = 0L;
        restored.updatedAt = System.currentTimeMillis();

        if (!restored.isInbox) {
            long now = System.currentTimeMillis();
            if (restored.nextTriggerAt <= now) {
                restored.nextTriggerAt = RecurrenceEngine.computeInitialTrigger(
                        LocalDate.now(), restored.hourOfDay, restored.minute,
                        restored.repeatType, restored.repeatDaysMask, now, true, ZoneId.systemDefault());
            }
        }
        repo.saveItem(restored);
        if (!restored.isInbox) {
            AlarmScheduler.scheduleItemAlarms(this, restored);
        }
        Toast.makeText(this,
                getString(restored.isInbox ? R.string.toast_restored_inbox : R.string.toast_restored_rem),
                Toast.LENGTH_SHORT).show();
        refreshData();
    }

    private void confirmClearHistory() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.confirm_clear_history_title)
                .setMessage(R.string.confirm_clear_history_msg)
                .setPositiveButton(R.string.btn_clear, (d, w) -> {
                    repo.clearHistory();
                    refreshData();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private class ItemsAdapter extends BaseAdapter {
        @Override public int getCount() { return displayedEntries.size(); }
        @Override public Object getItem(int position) { return displayedEntries.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Object entry = displayedEntries.get(position);
            if (entry instanceof CompletionRecord) {
                return buildCompletionRecordCard((CompletionRecord) entry);
            }
            return buildItemCard((ReminderItem) entry);
        }
    }

    private View buildCompletionRecordCard(CompletionRecord rec) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setPadding(0, UiTheme.dp(this, 5), 0, UiTheme.dp(this, 5));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCardAlt(this), UiTheme.borderSubtle(this), 14));
        int p = UiTheme.dp(this, 14);
        card.setPadding(p, p, p, p);

        TextView title = new TextView(this);
        title.setText(rec.title);
        title.setTextSize(15f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(UiTheme.textPrimary(this));
        card.addView(title);

        StringBuilder sub = new StringBuilder(getString(R.string.hist_completed,
                LocalizedFormat.formatTrigger(this, rec.completedAt, System.currentTimeMillis(), ZoneId.systemDefault())));
        if (rec.wasEarly) sub.append(getString(R.string.hist_early));
        if (rec.wasRepeating) sub.append(getString(R.string.hist_repeating));
        if (rec.tagName != null && !rec.tagName.isEmpty()) sub.append(" · ").append(rec.tagName);

        TextView meta = new TextView(this);
        meta.setText(sub.toString());
        meta.setTextSize(12.5f);
        meta.setTextColor(UiTheme.textSecondary(this));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = UiTheme.dp(this, 4);
        card.addView(meta, mlp);

        wrapper.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrapper;
    }

    private View buildItemCard(ReminderItem item) {
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        AppSettings settings = SettingsStore.load(this);

        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setPadding(0, UiTheme.dp(this, 5), 0, UiTheme.dp(this, 5));

        int strokeColor = item.isActiveNotification ? UiTheme.urgent(this) : UiTheme.borderSubtle(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiTheme.rippleCard(this, UiTheme.bgCard(this), strokeColor, 16));
        int p = UiTheme.dp(this, 14);
        card.setPadding(p, p, p, p);
        card.setOnClickListener(v -> {
            Intent edit = new Intent(this, ItemEditorActivity.class);
            edit.putExtra(ItemEditorActivity.EXTRA_ITEM_ID, item.id);
            startActivity(edit);
        });

        // Top badges row
        LinearLayout badgesRow = new LinearLayout(this);
        badgesRow.setOrientation(LinearLayout.HORIZONTAL);
        badgesRow.setGravity(Gravity.CENTER_VERTICAL);

        Tag tag = item.tagId > 0 ? tagMap.get(item.tagId) : null;
        if (tag != null) {
            badgesRow.addView(makeBadge(tag.name, tag.colorHex, 0xFFFFFFFF));
        }

        if (!item.isInbox && !item.isCompleted) {
            if (item.isActiveNotification) {
                String txt = item.retryCount > 0
                        ? getString(R.string.status_nagging, item.retryCount)
                        : getString(R.string.status_due_now);
                badgesRow.addView(makeBadge(txt, UiTheme.urgentSoft(this), UiTheme.urgent(this)));
            } else if (item.snoozedUntil > now) {
                badgesRow.addView(makeBadge(
                        getString(R.string.status_snoozed, LocalizedFormat.formatTrigger(this, item.snoozedUntil, now, zone)),
                        UiTheme.warnSoft(this), UiTheme.warn(this)));
            } else if (item.nextTriggerAt > 0) {
                badgesRow.addView(makeBadge(
                        LocalizedFormat.formatTrigger(this, item.nextTriggerAt, now, zone),
                        UiTheme.primarySoft(this), UiTheme.primary(this)));
            }

            if (item.repeatType != ReminderItem.RepeatType.NONE) {
                badgesRow.addView(makeBadge(
                        LocalizedFormat.formatRepeatLabel(this, item),
                        UiTheme.bgCardAlt(this), UiTheme.textSecondary(this)));
            }

            if (item.isSticky) {
                badgesRow.addView(makeBadge(getString(R.string.status_sticky), UiTheme.warnSoft(this), UiTheme.warn(this)));
            }
            if (item.escalateToAlarm) {
                badgesRow.addView(makeBadge(getString(R.string.status_alarm), UiTheme.urgentSoft(this), UiTheme.urgent(this)));
            }
            if (item.remindOnUnlock) {
                badgesRow.addView(makeBadge(getString(R.string.status_unlock), UiTheme.bgCardAlt(this), UiTheme.textSecondary(this)));
            }
        } else if (item.isCompleted) {
            badgesRow.addView(makeBadge(
                    getString(R.string.status_done_at, LocalizedFormat.formatTrigger(this, item.completedAt, now, zone)),
                    UiTheme.tealSoft(this), UiTheme.teal(this)));
        }

        if (badgesRow.getChildCount() > 0) {
            LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            brLp.bottomMargin = UiTheme.dp(this, 8);
            card.addView(badgesRow, brLp);
        }

        TextView titleTv = new TextView(this);
        titleTv.setText(item.title);
        titleTv.setTextSize(16.5f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(UiTheme.textPrimary(this));
        card.addView(titleTv);

        if (item.notes != null && !item.notes.trim().isEmpty()) {
            TextView notesTv = new TextView(this);
            notesTv.setText(item.notes.trim());
            notesTv.setTextSize(13.5f);
            notesTv.setTextColor(UiTheme.textSecondary(this));
            notesTv.setMaxLines(3);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = UiTheme.dp(this, 4);
            card.addView(notesTv, nlp);
        }

        if (!item.isInbox && !item.isCompleted) {
            int retryInterval = RetryPolicy.resolveRetryIntervalMinutes(item, settings);
            if (retryInterval > 0) {
                String retryInfo = getString(R.string.retry_every,
                        LocalizedFormat.formatIntervalLabel(this, retryInterval));
                if (item.isActiveNotification && item.nextRetryAt > now) {
                    retryInfo += getString(R.string.retry_next,
                            LocalizedFormat.formatTrigger(this, item.nextRetryAt, now, zone));
                }
                TextView retryTv = new TextView(this);
                retryTv.setText(retryInfo);
                retryTv.setTextSize(12f);
                retryTv.setTextColor(UiTheme.textMuted(this));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = UiTheme.dp(this, 4);
                card.addView(retryTv, rlp);
            }
        }

        // Checklist inline preview
        List<ChecklistItem> steps = checklistMap != null ? checklistMap.get(item.id) : null;
        if (steps != null && !steps.isEmpty()) {
            int doneCount = 0;
            for (ChecklistItem ci : steps) if (ci.isChecked) doneCount++;
            LinearLayout checkBoxList = new LinearLayout(this);
            checkBoxList.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = UiTheme.dp(this, 6);

            TextView sumTv = new TextView(this);
            sumTv.setText(getString(R.string.checklist_summary, doneCount, steps.size()));
            sumTv.setTextSize(12f);
            sumTv.setTypeface(Typeface.DEFAULT_BOLD);
            sumTv.setTextColor(UiTheme.teal(this));
            checkBoxList.addView(sumTv);

            int maxShown = Math.min(3, steps.size());
            for (int i = 0; i < maxShown; i++) {
                ChecklistItem ci = steps.get(i);
                CheckBox stepCb = new CheckBox(this);
                stepCb.setText(ci.text);
                stepCb.setChecked(ci.isChecked);
                stepCb.setTextSize(13f);
                stepCb.setTextColor(ci.isChecked ? UiTheme.textMuted(this) : UiTheme.textPrimary(this));
                stepCb.setOnCheckedChangeListener((b, isChecked) -> {
                    ci.isChecked = isChecked;
                    repo.toggleChecklistItem(ci.id, isChecked);
                    refreshListOnly();
                });
                checkBoxList.addView(stepCb);
            }
            if (steps.size() > maxShown) {
                TextView moreTv = new TextView(this);
                moreTv.setText(getString(R.string.checklist_more, steps.size() - maxShown));
                moreTv.setTextSize(11.5f);
                moreTv.setTextColor(UiTheme.textMuted(this));
                checkBoxList.addView(moreTv);
            }
            card.addView(checkBoxList, clp);
        }

        // Attachments preview
        List<Attachment> attachments = attachMap.get(item.id);
        if (attachments != null && !attachments.isEmpty()) {
            LinearLayout attList = new LinearLayout(this);
            attList.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.topMargin = UiTheme.dp(this, 8);
            for (Attachment att : attachments) {
                attList.addView(buildAttachmentPill(att));
            }
            card.addView(attList, alp);
        }

        // Actions row
        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = UiTheme.dp(this, 10);

        if (item.isCompleted) {
            actionsRow.addView(makeActionButton(getString(R.string.btn_delete), UiTheme.bgCardAlt(this), UiTheme.urgent(this),
                    v -> {
                        repo.deleteItem(item.id);
                        refreshData();
                    }));
            actionsRow.addView(makeActionButton(getString(R.string.action_restore), UiTheme.primarySoft(this), UiTheme.primary(this),
                    v -> handleRestoreItem(item)));
        } else if (item.isInbox) {
            actionsRow.addView(makeActionButton(getString(R.string.action_done), UiTheme.tealSoft(this), UiTheme.teal(this),
                    v -> handleMarkDone(item)));
            actionsRow.addView(makeActionButton(getString(R.string.action_schedule), UiTheme.primary(this), 0xFFFFFFFF,
                    v -> convertInboxToReminderOneTap(item)));
        } else {
            actionsRow.addView(makeActionButton(getString(R.string.action_defer), UiTheme.bgCardAlt(this), UiTheme.textPrimary(this),
                    v -> showDeferPicker(item)));
            if (item.isActiveNotification) {
                actionsRow.addView(makeActionButton(getString(R.string.action_tomorrow), UiTheme.bgCardAlt(this), UiTheme.textPrimary(this),
                        v -> handleTomorrow(item)));
            }
            boolean isEarly = RecurrenceEngine.isEarlyCompletion(item, now);
            String doneLabel = getString(isEarly ? R.string.action_done_early : R.string.action_mark_done);
            actionsRow.addView(makeActionButton(doneLabel, UiTheme.teal(this), 0xFFFFFFFF,
                    v -> handleMarkDone(item)));
        }

        card.addView(actionsRow, actLp);
        wrapper.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrapper;
    }

    private View buildAttachmentPill(Attachment att) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(UiTheme.rippleCard(this, UiTheme.bgCardAlt(this), UiTheme.borderSubtle(this), 10));
        int p = UiTheme.dp(this, 8);
        box.setPadding(UiTheme.dp(this, 10), p, UiTheme.dp(this, 10), p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiTheme.dp(this, 4);
        box.setLayoutParams(lp);
        box.setOnClickListener(v -> AttachmentOpener.open(this, att));

        android.graphics.Bitmap thumb = AttachmentEditorHelper.loadSmallThumbnail(this, att, UiTheme.dp(this, 38));
        if (thumb != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(thumb);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            int ts = UiTheme.dp(this, 38);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ts, ts);
            tlp.rightMargin = UiTheme.dp(this, 10);
            box.addView(iv, tlp);
        }

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        String kind = AttachmentEditorHelper.formatKindLabel(this, att);
        TextView nameTv = new TextView(this);
        nameTv.setText(kind + " · " + att.displayName);
        nameTv.setTextSize(12.5f);
        nameTv.setTypeface(Typeface.DEFAULT_BOLD);
        nameTv.setTextColor(UiTheme.primary(this));
        nameTv.setSingleLine(true);
        col.addView(nameTv);

        if (att.contextNote != null && !att.contextNote.trim().isEmpty()) {
            TextView ctxTv = new TextView(this);
            ctxTv.setText(getString(R.string.att_left_off, att.contextNote.trim()));
            ctxTv.setTextSize(12f);
            ctxTv.setTextColor(UiTheme.textSecondary(this));
            col.addView(ctxTv);
        }
        box.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return box;
    }

    private TextView makeBadge(String text, int bg, int fg) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(fg);
        tv.setBackground(UiTheme.cardDrawable(this, bg, 0, 8));
        tv.setPadding(UiTheme.dp(this, 8), UiTheme.dp(this, 3), UiTheme.dp(this, 8), UiTheme.dp(this, 3));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = UiTheme.dp(this, 6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeActionButton(String label, int bg, int fg, View.OnClickListener click) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextSize(12.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(fg);
        btn.setBackground(UiTheme.rippleCard(this, bg, 0, 10));
        btn.setPadding(UiTheme.dp(this, 13), UiTheme.dp(this, 7), UiTheme.dp(this, 13), UiTheme.dp(this, 7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = UiTheme.dp(this, 8);
        btn.setLayoutParams(lp);
        btn.setOnClickListener(click);
        return btn;
    }
}
