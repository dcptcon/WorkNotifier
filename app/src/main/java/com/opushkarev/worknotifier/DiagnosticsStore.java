package com.opushkarev.worknotifier;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.text.TextUtils;

import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import java.text.DateFormat;
import java.util.Date;

public final class DiagnosticsStore {
    private static final String ENABLED_NOTIFICATION_LISTENERS = "enabled_notification_listeners";

    private static final String KEY_LAST_EVENT = "diagnostics_last_event";
    private static final String KEY_LAST_EVENT_AT = "diagnostics_last_event_at";
    private static final String KEY_LAST_CALLBACK_PACKAGE = "diagnostics_last_callback_package";
    private static final String KEY_LAST_CALLBACK_AT = "diagnostics_last_callback_at";
    private static final String KEY_LAST_FORWARD_PACKAGE = "diagnostics_last_forward_package";
    private static final String KEY_LAST_FORWARD_AT = "diagnostics_last_forward_at";
    private static final String KEY_LAST_SKIP_PACKAGE = "diagnostics_last_skip_package";
    private static final String KEY_LAST_SKIP_REASON = "diagnostics_last_skip_reason";
    private static final String KEY_LAST_SKIP_AT = "diagnostics_last_skip_at";
    private static final String KEY_LAST_ERROR = "diagnostics_last_error";
    private static final String KEY_LAST_ERROR_AT = "diagnostics_last_error_at";
    private static final String KEY_CALLBACK_COUNT = "diagnostics_callback_count";
    private static final String KEY_FORWARD_COUNT = "diagnostics_forward_count";

    private DiagnosticsStore() {
    }

    public static void recordServiceCreated(Context context) {
        recordEvent(context, "Service created");
    }

    public static void recordServiceStartCommand(Context context) {
        recordEvent(context, "Service start command");
    }

    public static void recordListenerConnected(Context context) {
        recordEvent(context, "Listener connected");
    }

    public static void recordListenerDisconnected(Context context) {
        recordEvent(context, "Listener disconnected");
    }

    public static void recordMonitoringState(Context context, boolean enabled) {
        recordEvent(context, enabled ? "Monitoring enabled" : "Monitoring disabled");
    }

    public static void recordMonitoredAppAdded(Context context, String packageName) {
        recordEvent(context, "Monitored app added: " + packageName);
    }

    public static void recordMonitoredAppRemoved(Context context, String packageName) {
        recordEvent(context, "Monitored app removed: " + packageName);
    }

    public static void recordCallbackReceived(Context context, String packageName) {
        long now = System.currentTimeMillis();
        prefs(context).edit()
                .putString(KEY_LAST_CALLBACK_PACKAGE, packageName)
                .putLong(KEY_LAST_CALLBACK_AT, now)
                .putInt(KEY_CALLBACK_COUNT, prefs(context).getInt(KEY_CALLBACK_COUNT, 0) + 1)
                .apply();
        recordEvent(context, "Callback received: " + packageName, now);
    }

    public static void recordForwarded(Context context, String packageName) {
        long now = System.currentTimeMillis();
        prefs(context).edit()
                .putString(KEY_LAST_FORWARD_PACKAGE, packageName)
                .putLong(KEY_LAST_FORWARD_AT, now)
                .putInt(KEY_FORWARD_COUNT, prefs(context).getInt(KEY_FORWARD_COUNT, 0) + 1)
                .apply();
        recordEvent(context, "Forwarded notification: " + packageName, now);
    }

    public static void recordSkipped(Context context, String packageName, String reason) {
        long now = System.currentTimeMillis();
        prefs(context).edit()
                .putString(KEY_LAST_SKIP_PACKAGE, packageName)
                .putString(KEY_LAST_SKIP_REASON, reason)
                .putLong(KEY_LAST_SKIP_AT, now)
                .apply();
        recordEvent(context, "Skipped notification: " + packageName + " (" + reason + ")", now);
    }

    public static void recordError(Context context, String packageName, String message) {
        long now = System.currentTimeMillis();
        prefs(context).edit()
                .putString(KEY_LAST_ERROR, packageName + ": " + message)
                .putLong(KEY_LAST_ERROR_AT, now)
                .apply();
        recordEvent(context, "Forwarding error: " + packageName, now);
    }

    public static void clear(Context context) {
        prefs(context).edit()
                .remove(KEY_LAST_EVENT)
                .remove(KEY_LAST_EVENT_AT)
                .remove(KEY_LAST_CALLBACK_PACKAGE)
                .remove(KEY_LAST_CALLBACK_AT)
                .remove(KEY_LAST_FORWARD_PACKAGE)
                .remove(KEY_LAST_FORWARD_AT)
                .remove(KEY_LAST_SKIP_PACKAGE)
                .remove(KEY_LAST_SKIP_REASON)
                .remove(KEY_LAST_SKIP_AT)
                .remove(KEY_LAST_ERROR)
                .remove(KEY_LAST_ERROR_AT)
                .remove(KEY_CALLBACK_COUNT)
                .remove(KEY_FORWARD_COUNT)
                .apply();
        recordEvent(context, "Diagnostics reset");
    }

    public static String buildReport(Context context) {
        Context appContext = context.getApplicationContext();
        TinyDB tinyDb = new TinyDB(appContext);
        int targetSdk = appContext.getApplicationInfo().targetSdkVersion;
        boolean android13OrHigher = Build.VERSION.SDK_INT >= 33;
        String postNotificationsStatus;
        if (!android13OrHigher) {
            postNotificationsStatus = "Not required on this Android version";
        } else if (ContextCompat.checkSelfPermission(
                appContext,
                "android.permission.POST_NOTIFICATIONS"
        ) == PackageManager.PERMISSION_GRANTED) {
            postNotificationsStatus = "Granted";
        } else if (targetSdk >= 33) {
            postNotificationsStatus = "Denied or not requested yet";
        } else {
            postNotificationsStatus = "Blocked; system-managed dialog because targetSdk=" + targetSdk;
        }

        return String.join(
                "\n",
                "Listener access: " + yesNo(isNotificationListenerEnabled(appContext)),
                "App notifications enabled: " + yesNo(NotificationManagerCompat.from(appContext).areNotificationsEnabled()),
                "POST_NOTIFICATIONS: " + postNotificationsStatus,
                "Monitoring enabled: " + yesNo(tinyDb.getBoolean(WorkNotifierPrefs.WORKNOTIFIER_LISTENER_ACTIVE)),
                "Hide persistent notification: " + yesNo(tinyDb.getBoolean(WorkNotifierPrefs.WORKNOTIFIER_HIDE_MONITOR_NTF)),
                "Monitored packages: " + AppManager.getInstance(appContext).size(),
                "Last lifecycle event: " + prefs(appContext).getString(KEY_LAST_EVENT, "Never") + " (" + formatTimestamp(prefs(appContext).getLong(KEY_LAST_EVENT_AT, 0L)) + ")",
                "Last callback package: " + prefs(appContext).getString(KEY_LAST_CALLBACK_PACKAGE, "None") + " (" + formatTimestamp(prefs(appContext).getLong(KEY_LAST_CALLBACK_AT, 0L)) + ")",
                "Last forwarded package: " + prefs(appContext).getString(KEY_LAST_FORWARD_PACKAGE, "None") + " (" + formatTimestamp(prefs(appContext).getLong(KEY_LAST_FORWARD_AT, 0L)) + ")",
                "Last skip: " + prefs(appContext).getString(KEY_LAST_SKIP_PACKAGE, "None") + " / " + prefs(appContext).getString(KEY_LAST_SKIP_REASON, "N/A") + " (" + formatTimestamp(prefs(appContext).getLong(KEY_LAST_SKIP_AT, 0L)) + ")",
                "Last error: " + prefs(appContext).getString(KEY_LAST_ERROR, "None") + " (" + formatTimestamp(prefs(appContext).getLong(KEY_LAST_ERROR_AT, 0L)) + ")",
                "Callback count: " + prefs(appContext).getInt(KEY_CALLBACK_COUNT, 0),
                "Forwarded count: " + prefs(appContext).getInt(KEY_FORWARD_COUNT, 0)
        );
    }

    private static android.content.SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
    }

    private static void recordEvent(Context context, String event) {
        recordEvent(context, event, System.currentTimeMillis());
    }

    private static void recordEvent(Context context, String event, long atMillis) {
        prefs(context).edit()
                .putString(KEY_LAST_EVENT, event)
                .putLong(KEY_LAST_EVENT_AT, atMillis)
                .apply();
    }

    private static boolean isNotificationListenerEnabled(Context context) {
        String packageName = context.getPackageName();
        String flat = Settings.Secure.getString(
                context.getContentResolver(),
                ENABLED_NOTIFICATION_LISTENERS
        );

        if (!TextUtils.isEmpty(flat)) {
            String[] names = flat.split(":");
            for (String name : names) {
                ComponentName componentName = ComponentName.unflattenFromString(name);
                if (componentName != null && TextUtils.equals(packageName, componentName.getPackageName())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String yesNo(boolean value) {
        return value ? "Yes" : "No";
    }

    private static String formatTimestamp(long timestamp) {
        if (timestamp == 0L) {
            return "Never";
        }
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM)
                .format(new Date(timestamp));
    }
}
