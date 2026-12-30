package com.reminduntildone.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.reminduntildone.R;
import com.reminduntildone.RemindApp;
import com.reminduntildone.alarm.AlarmScheduler;
import com.reminduntildone.alarm.NotificationHelper;
import com.reminduntildone.backup.AutoBackupManager;
import com.reminduntildone.backup.BackupManager;
import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.data.SettingsStore;
import com.reminduntildone.model.AppSettings;
import com.reminduntildone.model.Tag;
import com.reminduntildone.service.KeepAliveService;
import com.reminduntildone.widget.ReminderWidgetProvider;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class SettingsActivity extends Activity {
    private static final int REQ_EXPORT_BACKUP = 3001;
    private static final int REQ_IMPORT_BACKUP = 3002;
    private static final int REQ_PICK_AUTO_BACKUP_DIR = 3003;
    private static final int[] RETRY_OPTIONS = {0, 15, 30, 60, 120};
    private static final int[] SNOOZE_OPTIONS = {5, 10, 15, 30, 60};
    private static final int[] MAX_RETRY_OPTIONS = {0, 3, 5, 6, 10, 20};

    private AppSettings settings;
    private ReminderRepository repo;

    private LinearLayout themeRow;
    private LinearLayout langRow;
    private LinearLayout retryRow;
    private LinearLayout snoozeRow;
    private Switch quietSwitch;
    private Switch digestSwitch;
    private TextView digestTimeBtn;
    private Switch autoBackupSwitch;
    private TextView autoBackupFolderBtn;
    private TextView autoBackupStatusTv;
    private Switch keepAliveSwitch;
    private TextView batteryOptBtn;
    private TextView quietStartBtn;
    private TextView quietEndBtn;
    private Switch resumeQuietSwitch;
    private LinearLayout maxRetryRow;
    private LinearLayout tagsList;
    private TextView permStatusTv;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        UiTheme.applyActivityTheme(this, false);
        super.onCreate(savedInstanceState);
        repo = ReminderRepository.getInstance(this);
        settings = SettingsStore.load(this);
        buildUi();
        refreshUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermStatus();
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

        TextView backBtn = new TextView(this);
        backBtn.setText(R.string.btn_back);
        backBtn.setTextSize(15f);
        backBtn.setTypeface(Typeface.DEFAULT_BOLD);
        backBtn.setTextColor(UiTheme.primary(this));
        backBtn.setPadding(0, UiTheme.dp(this, 4), UiTheme.dp(this, 14), UiTheme.dp(this, 4));
        backBtn.setOnClickListener(v -> finish());
        topBar.addView(backBtn);

        TextView titleTv = new TextView(this);
        titleTv.setText(R.string.title_settings);
        titleTv.setTextSize(18f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(UiTheme.textPrimary(this));
        topBar.addView(titleTv);
        root.addView(topBar);

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(hPad, UiTheme.dp(this, 10), hPad, UiTheme.dp(this, 36));

        // 0. Appearance & Language
        LinearLayout themeCard = makeCard();
        themeCard.addView(makeSectionTitle(getString(R.string.set_appearance)));
        themeCard.addView(makeSubLabel(getString(R.string.set_appearance_sub)));
        themeRow = makeHorizontalChipsContainer(themeCard);

        TextView langTitle = makeSectionTitle(getString(R.string.set_language));
        LinearLayout.LayoutParams ltp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ltp.topMargin = UiTheme.dp(this, 14);
        ltp.bottomMargin = UiTheme.dp(this, 4);
        themeCard.addView(langTitle, ltp);
        themeCard.addView(makeSubLabel(getString(R.string.set_language_sub)));
        langRow = makeHorizontalChipsContainer(themeCard);
        body.addView(themeCard);

        // 1. Retry & Snooze Defaults
        LinearLayout retryCard = makeCard();
        retryCard.addView(makeSectionTitle(getString(R.string.set_nagging)));
        retryCard.addView(makeSubLabel(getString(R.string.set_nagging_retry_sub)));
        retryRow = makeHorizontalChipsContainer(retryCard);

        retryCard.addView(makeSubLabelWithMargin(getString(R.string.set_nagging_snooze_sub)));
        snoozeRow = makeHorizontalChipsContainer(retryCard);
        body.addView(retryCard);

        // 2. Retry Guardrails
        LinearLayout guardCard = makeCard();
        guardCard.addView(makeSectionTitle(getString(R.string.set_guardrails)));

        LinearLayout qRow = new LinearLayout(this);
        qRow.setOrientation(LinearLayout.HORIZONTAL);
        qRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView qLbl = new TextView(this);
        qLbl.setText(R.string.set_quiet_enable);
        qLbl.setTextSize(14.5f);
        qLbl.setTextColor(UiTheme.textPrimary(this));
        qRow.addView(qLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        quietSwitch = new Switch(this);
        quietSwitch.setOnCheckedChangeListener((b, checked) -> {
            settings.quietHoursEnabled = checked;
            SettingsStore.save(this, settings);
            refreshQuietUi();
        });
        qRow.addView(quietSwitch);
        guardCard.addView(qRow);

        LinearLayout qtRow = new LinearLayout(this);
        qtRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams qtp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qtp.topMargin = UiTheme.dp(this, 10);
        quietStartBtn = makePillButton(v -> pickMinutes(true));
        quietEndBtn = makePillButton(v -> pickMinutes(false));
        LinearLayout.LayoutParams qp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        qp1.rightMargin = UiTheme.dp(this, 8);
        qtRow.addView(quietStartBtn, qp1);
        qtRow.addView(quietEndBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        guardCard.addView(qtRow, qtp);

        LinearLayout resRow = new LinearLayout(this);
        resRow.setOrientation(LinearLayout.HORIZONTAL);
        resRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rrp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rrp.topMargin = UiTheme.dp(this, 12);
        TextView resLbl = new TextView(this);
        resLbl.setText(R.string.set_quiet_resume);
        resLbl.setTextSize(13f);
        resLbl.setTextColor(UiTheme.textSecondary(this));
        resRow.addView(resLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        resumeQuietSwitch = new Switch(this);
        resumeQuietSwitch.setOnCheckedChangeListener((b, checked) -> {
            settings.resumeAfterQuietHours = checked;
            SettingsStore.save(this, settings);
        });
        resRow.addView(resumeQuietSwitch);
        guardCard.addView(resRow, rrp);

        guardCard.addView(makeSubLabelWithMargin(getString(R.string.set_max_retries)));
        maxRetryRow = makeHorizontalChipsContainer(guardCard);
        body.addView(guardCard);

        // 2b. Daily Morning Digest
        LinearLayout digestCard = makeCard();
        digestCard.addView(makeSectionTitle(getString(R.string.set_digest)));
        LinearLayout dRow = new LinearLayout(this);
        dRow.setOrientation(LinearLayout.HORIZONTAL);
        dRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView dLbl = new TextView(this);
        dLbl.setText(R.string.set_digest_sub);
        dLbl.setTextSize(14f);
        dLbl.setTextColor(UiTheme.textPrimary(this));
        dRow.addView(dLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        digestSwitch = new Switch(this);
        digestSwitch.setOnCheckedChangeListener((b, checked) -> {
            settings.morningDigestEnabled = checked;
            SettingsStore.save(this, settings);
            AlarmScheduler.scheduleMorningDigest(this);
            refreshDigestUi();
        });
        dRow.addView(digestSwitch);
        digestCard.addView(dRow);

        digestTimeBtn = makePillButton(v -> pickDigestTime());
        LinearLayout.LayoutParams dtp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dtp.topMargin = UiTheme.dp(this, 10);
        digestCard.addView(digestTimeBtn, dtp);
        body.addView(digestCard);

        // 3. Local Backup & Restore
        LinearLayout backupCard = makeCard();
        backupCard.addView(makeSectionTitle(getString(R.string.set_backup)));
        backupCard.addView(makeSubLabel(getString(R.string.set_backup_sub)));

        LinearLayout bBtns = new LinearLayout(this);
        bBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bblp.topMargin = UiTheme.dp(this, 12);

        TextView exportBtn = new TextView(this);
        exportBtn.setText(R.string.set_export_zip);
        exportBtn.setGravity(Gravity.CENTER);
        exportBtn.setTextSize(13.5f);
        exportBtn.setTypeface(Typeface.DEFAULT_BOLD);
        exportBtn.setTextColor(0xFFFFFFFF);
        exportBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primary(this), 0, 12));
        exportBtn.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 11), UiTheme.dp(this, 12), UiTheme.dp(this, 11));
        exportBtn.setOnClickListener(v -> launchExport());

        TextView importBtn = new TextView(this);
        importBtn.setText(R.string.set_restore_btn);
        importBtn.setGravity(Gravity.CENTER);
        importBtn.setTextSize(13.5f);
        importBtn.setTypeface(Typeface.DEFAULT_BOLD);
        importBtn.setTextColor(UiTheme.primary(this));
        importBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primarySoft(this), 0, 12));
        importBtn.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 11), UiTheme.dp(this, 12), UiTheme.dp(this, 11));
        importBtn.setOnClickListener(v -> launchImport());

        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        eLp.rightMargin = UiTheme.dp(this, 8);
        bBtns.addView(exportBtn, eLp);
        bBtns.addView(importBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        backupCard.addView(bBtns, bblp);

        LinearLayout abRow = new LinearLayout(this);
        abRow.setOrientation(LinearLayout.HORIZONTAL);
        abRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams abrp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        abrp.topMargin = UiTheme.dp(this, 14);
        TextView abLbl = new TextView(this);
        abLbl.setText(R.string.set_auto_backup);
        abLbl.setTextSize(14f);
        abLbl.setTextColor(UiTheme.textPrimary(this));
        abRow.addView(abLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        autoBackupSwitch = new Switch(this);
        autoBackupSwitch.setOnCheckedChangeListener((b, checked) -> {
            settings.autoBackupEnabled = checked;
            SettingsStore.save(this, settings);
            if (checked && (settings.autoBackupTreeUri == null || settings.autoBackupTreeUri.isEmpty())) {
                launchPickAutoBackupFolder();
            }
        });
        abRow.addView(autoBackupSwitch);
        backupCard.addView(abRow, abrp);

        LinearLayout abBtns = new LinearLayout(this);
        abBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams abbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        abbLp.topMargin = UiTheme.dp(this, 8);
        autoBackupFolderBtn = makePillButton(v -> launchPickAutoBackupFolder());
        TextView backupNowBtn = makePillButton(v -> runAutoBackupNow());
        backupNowBtn.setText(R.string.set_backup_now);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        fLp.rightMargin = UiTheme.dp(this, 8);
        abBtns.addView(autoBackupFolderBtn, fLp);
        abBtns.addView(backupNowBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        backupCard.addView(abBtns, abbLp);

        autoBackupStatusTv = makeSubLabelWithMargin("");
        backupCard.addView(autoBackupStatusTv);
        body.addView(backupCard);

        // 4. Tags Manager
        LinearLayout tagsCard = makeCard();
        LinearLayout th = new LinearLayout(this);
        th.setOrientation(LinearLayout.HORIZONTAL);
        th.setGravity(Gravity.CENTER_VERTICAL);
        TextView tTitle = makeSectionTitle(getString(R.string.set_tags_title));
        th.addView(tTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView addTagBtn = new TextView(this);
        addTagBtn.setText(R.string.set_tags_add);
        addTagBtn.setTextSize(13f);
        addTagBtn.setTypeface(Typeface.DEFAULT_BOLD);
        addTagBtn.setTextColor(UiTheme.primary(this));
        addTagBtn.setOnClickListener(v -> TagDialogHelper.showTagDialog(this, null, t -> refreshTagsList()));
        th.addView(addTagBtn);
        tagsCard.addView(th);

        tagsList = new LinearLayout(this);
        tagsList.setOrientation(LinearLayout.VERTICAL);
        tagsCard.addView(tagsList);
        body.addView(tagsCard);

        // 5. Background Keep-Alive & Battery Protection
        LinearLayout sysCard = makeCard();
        sysCard.addView(makeSectionTitle(getString(R.string.set_keep_alive)));

        LinearLayout kaRow = new LinearLayout(this);
        kaRow.setOrientation(LinearLayout.HORIZONTAL);
        kaRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout kaCol = new LinearLayout(this);
        kaCol.setOrientation(LinearLayout.VERTICAL);
        TextView kaTitle = new TextView(this);
        kaTitle.setText(R.string.set_guard_title);
        kaTitle.setTextSize(14.5f);
        kaTitle.setTextColor(UiTheme.textPrimary(this));
        kaCol.addView(kaTitle);
        TextView kaSub = new TextView(this);
        kaSub.setText(R.string.set_guard_sub);
        kaSub.setTextSize(12f);
        kaSub.setTextColor(UiTheme.textSecondary(this));
        kaCol.addView(kaSub);
        kaRow.addView(kaCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        keepAliveSwitch = new Switch(this);
        keepAliveSwitch.setOnCheckedChangeListener((b, checked) -> {
            settings.keepAliveNotificationEnabled = checked;
            SettingsStore.save(this, settings);
            KeepAliveService.sync(this);
        });
        kaRow.addView(keepAliveSwitch);
        sysCard.addView(kaRow);

        batteryOptBtn = new TextView(this);
        batteryOptBtn.setTextSize(13.5f);
        batteryOptBtn.setTypeface(Typeface.DEFAULT_BOLD);
        batteryOptBtn.setGravity(Gravity.CENTER);
        batteryOptBtn.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 10), UiTheme.dp(this, 12), UiTheme.dp(this, 10));
        LinearLayout.LayoutParams bolp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bolp.topMargin = UiTheme.dp(this, 12);
        batteryOptBtn.setOnClickListener(v -> requestBatteryExemption());
        sysCard.addView(batteryOptBtn, bolp);

        permStatusTv = new TextView(this);
        permStatusTv.setTextSize(12.5f);
        permStatusTv.setTextColor(UiTheme.textSecondary(this));
        LinearLayout.LayoutParams pslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pslp.topMargin = UiTheme.dp(this, 10);
        sysCard.addView(permStatusTv, pslp);

        TextView tileTip = new TextView(this);
        tileTip.setText(R.string.set_tile_tip);
        tileTip.setTextSize(12.5f);
        tileTip.setTextColor(UiTheme.textMuted(this));
        LinearLayout.LayoutParams ttlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ttlp.topMargin = UiTheme.dp(this, 8);
        sysCard.addView(tileTip, ttlp);

        TextView appSettingsBtn = new TextView(this);
        appSettingsBtn.setText(R.string.set_open_sys);
        appSettingsBtn.setTextSize(13f);
        appSettingsBtn.setTypeface(Typeface.DEFAULT_BOLD);
        appSettingsBtn.setTextColor(UiTheme.primary(this));
        LinearLayout.LayoutParams aslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aslp.topMargin = UiTheme.dp(this, 10);
        appSettingsBtn.setOnClickListener(v -> {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        });
        sysCard.addView(appSettingsBtn, aslp);
        body.addView(sysCard);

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

    private TextView makeSectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(15f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(UiTheme.textPrimary(this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiTheme.dp(this, 6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeSubLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12.5f);
        tv.setTextColor(UiTheme.textSecondary(this));
        return tv;
    }

    private TextView makeSubLabelWithMargin(String text) {
        TextView tv = makeSubLabel(text);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiTheme.dp(this, 12);
        tv.setLayoutParams(lp);
        return tv;
    }

    private LinearLayout makeHorizontalChipsContainer(LinearLayout parent) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, UiTheme.dp(this, 8), 0, UiTheme.dp(this, 2));
        hs.addView(row);
        parent.addView(hs);
        return row;
    }

    private TextView makePillButton(View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setTextSize(13.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(UiTheme.textPrimary(this));
        tv.setBackground(UiTheme.rippleCard(this, UiTheme.bgCardAlt(this), UiTheme.borderSubtle(this), 12));
        tv.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 10), UiTheme.dp(this, 10), UiTheme.dp(this, 10));
        tv.setOnClickListener(click);
        return tv;
    }

    private void refreshUi() {
        refreshThemeChips();
        refreshLangChips();
        refreshRetryChips();
        refreshSnoozeChips();
        quietSwitch.setChecked(settings.quietHoursEnabled);
        digestSwitch.setChecked(settings.morningDigestEnabled);
        autoBackupSwitch.setChecked(settings.autoBackupEnabled);
        keepAliveSwitch.setChecked(settings.keepAliveNotificationEnabled);
        resumeQuietSwitch.setChecked(settings.resumeAfterQuietHours);
        refreshQuietUi();
        refreshDigestUi();
        refreshAutoBackupUi();
        refreshMaxRetryChips();
        refreshTagsList();
        refreshPermStatus();
    }

    private void refreshThemeChips() {
        themeRow.removeAllViews();
        int[] modes = {AppSettings.THEME_SYSTEM, AppSettings.THEME_LIGHT, AppSettings.THEME_DARK};
        String[] labels = {
                getString(R.string.theme_system),
                getString(R.string.theme_light),
                getString(R.string.theme_dark)
        };
        for (int i = 0; i < modes.length; i++) {
            final int mode = modes[i];
            boolean active = settings.themeMode == mode;
            TextView chip = makeChip(labels[i], active, v -> {
                if (settings.themeMode != mode) {
                    settings.themeMode = mode;
                    SettingsStore.save(this, settings);
                    recreate();
                }
            });
            themeRow.addView(chip);
        }
    }

    private void refreshLangChips() {
        langRow.removeAllViews();
        int[] modes = {AppSettings.LANG_SYSTEM, AppSettings.LANG_ENGLISH, AppSettings.LANG_HINDI};
        String[] labels = {
                getString(R.string.lang_system),
                getString(R.string.lang_english),
                getString(R.string.lang_hindi)
        };
        for (int i = 0; i < modes.length; i++) {
            final int mode = modes[i];
            boolean active = settings.languageMode == mode;
            TextView chip = makeChip(labels[i], active, v -> {
                if (settings.languageMode != mode) {
                    settings.languageMode = mode;
                    SettingsStore.save(this, settings);
                    KeepAliveService.sync(this);
                    ReminderWidgetProvider.updateAll(this);
                    recreate();
                }
            });
            langRow.addView(chip);
        }
    }

    private void refreshRetryChips() {
        retryRow.removeAllViews();
        for (int opt : RETRY_OPTIONS) {
            boolean active = settings.defaultRetryMinutes == opt;
            TextView chip = makeChip(LocalizedFormat.formatIntervalLabel(this, opt), active, v -> {
                settings.defaultRetryMinutes = opt;
                SettingsStore.save(this, settings);
                refreshRetryChips();
            });
            retryRow.addView(chip);
        }
    }

    private void refreshSnoozeChips() {
        snoozeRow.removeAllViews();
        for (int opt : SNOOZE_OPTIONS) {
            boolean active = settings.defaultSnoozeMinutes == opt;
            TextView chip = makeChip(getString(R.string.retry_mins, opt), active, v -> {
                settings.defaultSnoozeMinutes = opt;
                SettingsStore.save(this, settings);
                refreshSnoozeChips();
            });
            snoozeRow.addView(chip);
        }
    }

    private void refreshQuietUi() {
        quietStartBtn.setText(getString(R.string.set_cutoff,
                LocalizedFormat.formatMinutesOfDay(this, settings.quietStartMinutes)));
        quietEndBtn.setText(getString(R.string.set_ends,
                LocalizedFormat.formatMinutesOfDay(this, settings.quietEndMinutes)));
        quietStartBtn.setEnabled(settings.quietHoursEnabled);
        quietEndBtn.setEnabled(settings.quietHoursEnabled);
        resumeQuietSwitch.setEnabled(settings.quietHoursEnabled);
        float alpha = settings.quietHoursEnabled ? 1f : 0.45f;
        quietStartBtn.setAlpha(alpha);
        quietEndBtn.setAlpha(alpha);
        resumeQuietSwitch.setAlpha(alpha);
    }

    private void refreshMaxRetryChips() {
        maxRetryRow.removeAllViews();
        for (int opt : MAX_RETRY_OPTIONS) {
            boolean active = settings.maxRetryCount == opt;
            String label = opt == 0 ? getString(R.string.set_unlimited) : String.valueOf(opt);
            TextView chip = makeChip(label, active, v -> {
                settings.maxRetryCount = opt;
                SettingsStore.save(this, settings);
                refreshMaxRetryChips();
            });
            maxRetryRow.addView(chip);
        }
    }

    private TextView makeChip(String label, boolean active, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12.5f);
        tv.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setTextColor(active ? 0xFFFFFFFF : UiTheme.textPrimary(this));
        tv.setBackground(UiTheme.cardDrawable(this,
                active ? UiTheme.primary(this) : UiTheme.bgCardAlt(this),
                active ? 0 : UiTheme.borderSubtle(this), 14));
        tv.setPadding(UiTheme.dp(this, 12), UiTheme.dp(this, 7), UiTheme.dp(this, 12), UiTheme.dp(this, 7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = UiTheme.dp(this, 8);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(click);
        return tv;
    }

    private void pickMinutes(boolean isStart) {
        int current = isStart ? settings.quietStartMinutes : settings.quietEndMinutes;
        new TimePickerDialog(this, (view, h, m) -> {
            int mins = h * 60 + m;
            if (isStart) settings.quietStartMinutes = mins;
            else settings.quietEndMinutes = mins;
            SettingsStore.save(this, settings);
            refreshQuietUi();
        }, current / 60, current % 60, false).show();
    }

    private void pickDigestTime() {
        int current = settings.morningDigestMinutes;
        new TimePickerDialog(this, (view, h, m) -> {
            settings.morningDigestMinutes = h * 60 + m;
            SettingsStore.save(this, settings);
            AlarmScheduler.scheduleMorningDigest(this);
            refreshDigestUi();
        }, current / 60, current % 60, false).show();
    }

    private void refreshDigestUi() {
        digestTimeBtn.setText(getString(R.string.set_digest_time,
                LocalizedFormat.formatMinutesOfDay(this, settings.morningDigestMinutes)));
        digestTimeBtn.setEnabled(settings.morningDigestEnabled);
        digestTimeBtn.setAlpha(settings.morningDigestEnabled ? 1f : 0.45f);
    }

    private void refreshAutoBackupUi() {
        boolean hasFolder = settings.autoBackupTreeUri != null && !settings.autoBackupTreeUri.isEmpty();
        autoBackupFolderBtn.setText(hasFolder ? R.string.set_change_folder : R.string.set_pick_folder);
        if (!hasFolder) {
            autoBackupStatusTv.setText(R.string.set_auto_none);
        } else if (settings.lastAutoBackupAt > 0) {
            autoBackupStatusTv.setText(getString(R.string.set_auto_last,
                    LocalizedFormat.formatTrigger(this, settings.lastAutoBackupAt, System.currentTimeMillis(), ZoneId.systemDefault())));
        } else {
            autoBackupStatusTv.setText(R.string.set_auto_ready);
        }
    }

    private void launchPickAutoBackupFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, REQ_PICK_AUTO_BACKUP_DIR);
    }

    private void runAutoBackupNow() {
        try {
            AutoBackupManager.runNow(this);
            settings = SettingsStore.load(this);
            refreshAutoBackupUi();
            Toast.makeText(this, getString(R.string.toast_autobackup_ok), Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void refreshTagsList() {
        tagsList.removeAllViews();
        List<Tag> tags = repo.getAllTags();
        for (Tag t : tags) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, UiTheme.dp(this, 8), 0, UiTheme.dp(this, 4));

            View dot = new View(this);
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            gd.setColor(t.colorHex);
            dot.setBackground(gd);
            int dSize = UiTheme.dp(this, 14);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dSize, dSize);
            dlp.rightMargin = UiTheme.dp(this, 10);
            row.addView(dot, dlp);

            TextView nameTv = new TextView(this);
            nameTv.setText(t.name);
            nameTv.setTextSize(14f);
            nameTv.setTextColor(UiTheme.textPrimary(this));
            row.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView editBtn = new TextView(this);
            editBtn.setText(R.string.btn_edit);
            editBtn.setTextSize(13f);
            editBtn.setTextColor(UiTheme.primary(this));
            editBtn.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 4), UiTheme.dp(this, 10), UiTheme.dp(this, 4));
            editBtn.setOnClickListener(v -> TagDialogHelper.showTagDialog(this, t, saved -> refreshTagsList()));
            row.addView(editBtn);

            TextView delBtn = new TextView(this);
            delBtn.setText(R.string.btn_delete);
            delBtn.setTextSize(13f);
            delBtn.setTextColor(UiTheme.urgent(this));
            delBtn.setPadding(UiTheme.dp(this, 8), UiTheme.dp(this, 4), 0, UiTheme.dp(this, 4));
            delBtn.setOnClickListener(v -> {
                repo.deleteTag(t.id);
                refreshTagsList();
            });
            row.addView(delBtn);

            tagsList.addView(row);
        }
    }

    private void refreshPermStatus() {
        boolean notifOk = NotificationHelper.hasNotificationPermission(this);
        boolean exactOk = AlarmScheduler.canScheduleExact(this);
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        boolean batteryExempt = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());

        if (batteryExempt) {
            batteryOptBtn.setText(R.string.set_battery_ok);
            batteryOptBtn.setTextColor(UiTheme.teal(this));
            batteryOptBtn.setBackground(UiTheme.cardDrawable(this, UiTheme.tealSoft(this), UiTheme.teal(this), 12));
        } else {
            batteryOptBtn.setText(R.string.set_battery_fix);
            batteryOptBtn.setTextColor(0xFFFFFFFF);
            batteryOptBtn.setBackground(UiTheme.rippleCard(this, UiTheme.primary(this), 0, 12));
        }

        String msg = getString(R.string.perm_status_fmt,
                getString(notifOk ? R.string.perm_allowed : R.string.perm_denied),
                getString(exactOk ? R.string.perm_allowed : R.string.perm_restricted),
                getString(batteryExempt ? R.string.perm_unrestricted : R.string.perm_optimized));
        permStatusTv.setText(msg);
    }

    private void requestBatteryExemption() {
        Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
        i.setData(Uri.parse("package:" + getPackageName()));
        try {
            startActivity(i);
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    private void launchExport() {
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"));
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/zip");
        i.putExtra(Intent.EXTRA_TITLE, "remind-until-done-" + stamp + ".zip");
        startActivityForResult(i, REQ_EXPORT_BACKUP);
    }

    private void launchImport() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/json", "*/*"});
        startActivityForResult(i, REQ_IMPORT_BACKUP);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();

        if (requestCode == REQ_EXPORT_BACKUP) {
            try {
                BackupManager.exportZip(this, uri);
                Toast.makeText(this, getString(R.string.toast_export_ok), Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_PICK_AUTO_BACKUP_DIR) {
            int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if (flags == 0) {
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
            }
            try {
                getContentResolver().takePersistableUriPermission(uri, flags);
            } catch (Exception ignored) {
            }
            settings.autoBackupTreeUri = uri.toString();
            settings.autoBackupEnabled = true;
            SettingsStore.save(this, settings);
            autoBackupSwitch.setChecked(true);
            refreshAutoBackupUi();
            Toast.makeText(this, getString(R.string.toast_folder_saved), Toast.LENGTH_SHORT).show();
        } else if (requestCode == REQ_IMPORT_BACKUP) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.set_restore_title)
                    .setMessage(R.string.set_restore_msg)
                    .setPositiveButton(R.string.set_restore_replace, (d, w) -> runRestore(uri, true))
                    .setNeutralButton(R.string.set_restore_merge, (d, w) -> runRestore(uri, false))
                    .setNegativeButton(R.string.btn_cancel, null)
                    .show();
        }
    }

    private void runRestore(Uri uri, boolean replace) {
        try {
            BackupManager.RestoreResult res = BackupManager.importBackup(this, uri, replace);
            settings = SettingsStore.load(this);
            KeepAliveService.sync(this);
            ReminderWidgetProvider.updateAll(this);
            refreshUi();
            Intent uiRefresh = new Intent(RemindApp.ACTION_DATA_CHANGED);
            uiRefresh.setPackage(getPackageName());
            sendBroadcast(uiRefresh);
            Toast.makeText(this,
                    getString(R.string.toast_restored_counts, res.itemsCount, res.tagsCount, res.attachmentsCount),
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
