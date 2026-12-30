package com.reminduntildone.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.reminduntildone.R;
import com.reminduntildone.alarm.AlarmScheduler;
import com.reminduntildone.alarm.ReminderActionReceiver;
import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.model.ReminderItem;

public class AlarmAlertActivity extends Activity {
    private long itemId;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        UiTheme.applyActivityTheme(this, true);
        super.onCreate(savedInstanceState);

        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        itemId = getIntent().getLongExtra(AlarmScheduler.EXTRA_ITEM_ID, -1L);
        ReminderItem item = itemId > 0 ? ReminderRepository.getInstance(this).getItem(itemId) : null;
        if (item == null || item.isCompleted) {
            finish();
            return;
        }

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER);
        int op = UiTheme.dp(this, 20);
        outer.setPadding(op, op, op, op);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiTheme.cardDrawable(this, UiTheme.bgCard(this), UiTheme.urgent(this), 22));
        int p = UiTheme.dp(this, 22);
        card.setPadding(p, p, p, p);

        TextView badge = new TextView(this);
        badge.setText(getString(R.string.urgent_badge, item.retryCount));
        badge.setTextSize(11.5f);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setTextColor(UiTheme.urgent(this));
        badge.setBackground(UiTheme.cardDrawable(this, UiTheme.urgentSoft(this), 0, 8));
        badge.setPadding(UiTheme.dp(this, 10), UiTheme.dp(this, 5), UiTheme.dp(this, 10), UiTheme.dp(this, 5));
        card.addView(badge, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView titleTv = new TextView(this);
        titleTv.setText(item.title);
        titleTv.setTextSize(22f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(UiTheme.textPrimary(this));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = UiTheme.dp(this, 14);
        card.addView(titleTv, tlp);

        if (item.notes != null && !item.notes.trim().isEmpty()) {
            TextView notesTv = new TextView(this);
            notesTv.setText(item.notes.trim());
            notesTv.setTextSize(14.5f);
            notesTv.setTextColor(UiTheme.textSecondary(this));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = UiTheme.dp(this, 8);
            card.addView(notesTv, nlp);
        }

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams brp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brp.topMargin = UiTheme.dp(this, 20);

        btnRow.addView(makeBigBtn(getString(R.string.action_mark_done), UiTheme.teal(this), 0xFFFFFFFF,
                v -> dispatchAction(ReminderActionReceiver.ACTION_MARK_DONE)));
        btnRow.addView(makeBigBtn(getString(R.string.action_snooze), UiTheme.primarySoft(this), UiTheme.primary(this),
                v -> dispatchAction(ReminderActionReceiver.ACTION_SNOOZE)));
        btnRow.addView(makeBigBtn(getString(R.string.urgent_tomorrow), UiTheme.bgCardAlt(this), UiTheme.textPrimary(this),
                v -> dispatchAction(ReminderActionReceiver.ACTION_TOMORROW)));

        card.addView(btnRow, brp);
        outer.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(outer);
    }

    private TextView makeBigBtn(String label, int bg, int fg, android.view.View.OnClickListener click) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(15f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(fg);
        btn.setBackground(UiTheme.rippleCard(this, bg, 0, 12));
        btn.setPadding(UiTheme.dp(this, 14), UiTheme.dp(this, 13), UiTheme.dp(this, 14), UiTheme.dp(this, 13));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiTheme.dp(this, 8);
        btn.setLayoutParams(lp);
        btn.setOnClickListener(click);
        return btn;
    }

    private void dispatchAction(String action) {
        Intent i = new Intent(this, ReminderActionReceiver.class);
        i.setAction(action);
        i.putExtra(AlarmScheduler.EXTRA_ITEM_ID, itemId);
        sendBroadcast(i);
        finish();
    }
}
