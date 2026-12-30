package com.reminduntildone.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import com.reminduntildone.R;
import com.reminduntildone.alarm.AlarmScheduler;
import com.reminduntildone.alarm.ReminderActionReceiver;
import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.logic.RecurrenceEngine;
import com.reminduntildone.model.ReminderItem;
import com.reminduntildone.ui.ItemEditorActivity;
import com.reminduntildone.ui.LocaleHelper;
import com.reminduntildone.ui.LocalizedFormat;
import com.reminduntildone.ui.MainActivity;
import com.reminduntildone.ui.QuickAddActivity;

import java.time.ZoneId;
import java.util.List;

public class ReminderWidgetProvider extends AppWidgetProvider {
    private static final int[] ROW_IDS = {
            R.id.widget_row_0, R.id.widget_row_1, R.id.widget_row_2, R.id.widget_row_3
    };
    private static final int[] BODY_IDS = {
            R.id.widget_row_body_0, R.id.widget_row_body_1, R.id.widget_row_body_2, R.id.widget_row_body_3
    };
    private static final int[] TITLE_IDS = {
            R.id.widget_row_title_0, R.id.widget_row_title_1, R.id.widget_row_title_2, R.id.widget_row_title_3
    };
    private static final int[] META_IDS = {
            R.id.widget_row_meta_0, R.id.widget_row_meta_1, R.id.widget_row_meta_2, R.id.widget_row_meta_3
    };
    private static final int[] DONE_IDS = {
            R.id.widget_row_done_0, R.id.widget_row_done_1, R.id.widget_row_done_2, R.id.widget_row_done_3
    };

    public static void updateAll(Context context) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(context);
        if (mgr == null) return;
        ComponentName cn = new ComponentName(context, ReminderWidgetProvider.class);
        int[] ids = mgr.getAppWidgetIds(cn);
        if (ids != null && ids.length > 0) {
            for (int id : ids) {
                updateWidget(context, mgr, id);
            }
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            updateWidget(context, appWidgetManager, id);
        }
    }

    private static void updateWidget(Context context, AppWidgetManager mgr, int widgetId) {
        Context loc = LocaleHelper.wrap(context);
        ReminderRepository repo = ReminderRepository.getInstance(context);
        List<ReminderItem> active = repo.getActiveReminders(null, 0L);
        int inboxCount = repo.getInboxItems(null, 0L).size();
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_reminders);
        views.setTextViewText(R.id.widget_title, loc.getString(R.string.launcher_label));
        views.setTextViewText(R.id.widget_add_btn, loc.getString(R.string.btn_quick_add));
        views.setTextViewText(R.id.widget_empty, loc.getString(R.string.widget_empty));
        views.setTextViewText(R.id.widget_subtitle,
                loc.getString(R.string.widget_sub, active.size(), inboxCount));

        Intent openApp = new Intent(context, MainActivity.class);
        openApp.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        views.setOnClickPendingIntent(R.id.widget_header_tap, PendingIntent.getActivity(
                context, 7001, openApp, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        Intent quickAdd = new Intent(context, QuickAddActivity.class);
        quickAdd.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        views.setOnClickPendingIntent(R.id.widget_add_btn, PendingIntent.getActivity(
                context, 7002, quickAdd, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        views.setViewVisibility(R.id.widget_empty, active.isEmpty() ? View.VISIBLE : View.GONE);

        for (int i = 0; i < ROW_IDS.length; i++) {
            if (i < active.size()) {
                ReminderItem item = active.get(i);
                views.setViewVisibility(ROW_IDS[i], View.VISIBLE);
                views.setTextViewText(TITLE_IDS[i], item.title);

                String meta;
                if (item.isActiveNotification) {
                    meta = item.retryCount > 0
                            ? loc.getString(R.string.status_nagging, item.retryCount)
                            : loc.getString(R.string.status_due_now);
                } else if (item.snoozedUntil > now) {
                    meta = loc.getString(R.string.status_snoozed,
                            LocalizedFormat.formatTrigger(loc, item.snoozedUntil, now, zone));
                } else {
                    meta = LocalizedFormat.formatTrigger(loc, item.nextTriggerAt, now, zone);
                }
                views.setTextViewText(META_IDS[i], meta);
                views.setTextViewText(DONE_IDS[i],
                        RecurrenceEngine.isEarlyCompletion(item, now)
                                ? loc.getString(R.string.action_early)
                                : loc.getString(R.string.action_done));

                Intent editIntent = new Intent(context, ItemEditorActivity.class);
                editIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                editIntent.putExtra(ItemEditorActivity.EXTRA_ITEM_ID, item.id);
                views.setOnClickPendingIntent(BODY_IDS[i], PendingIntent.getActivity(
                        context, 7100 + i, editIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

                Intent doneIntent = new Intent(context, ReminderActionReceiver.class);
                doneIntent.setAction(ReminderActionReceiver.ACTION_MARK_DONE);
                doneIntent.putExtra(AlarmScheduler.EXTRA_ITEM_ID, item.id);
                views.setOnClickPendingIntent(DONE_IDS[i], PendingIntent.getBroadcast(
                        context, 7200 + i, doneIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            } else {
                views.setViewVisibility(ROW_IDS[i], View.GONE);
            }
        }

        mgr.updateAppWidget(widgetId, views);
    }
}
