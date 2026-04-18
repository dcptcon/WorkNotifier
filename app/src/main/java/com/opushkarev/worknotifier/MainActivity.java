package com.opushkarev.worknotifier;

import static com.opushkarev.worknotifier.WorkNotifierPrefs.SERVICE_NOTIFICATION_ID;
import static com.opushkarev.worknotifier.WorkNotifierPrefs.WORKNOTIFIER_HIDE_MONITOR_NTF;
import static com.opushkarev.worknotifier.WorkNotifierPrefs.WORKNOTIFIER_LISTENER_ACTIVE;

import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomappbar.BottomAppBar;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String ENABLED_NOTIFICATION_LISTENERS = "enabled_notification_listeners";
    private static final String ACTION_NOTIFICATION_LISTENER_SETTINGS = "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS";

    AppManager appManager;
    Logger logger;
    AlertDialog enableNotificationListenerAlertDialog;

    BottomAppBar btmAppBar;
    NotificationManager mNotificationManager;
    HomeFragment homeFragment = new HomeFragment();
    SettingsFragment settingsFragment = new SettingsFragment();

    private TinyDB tinydb;
    public static String PACKAGE_NAME;
    public static final String NOTIFICATION_CHANNEL_ID = "WorkNotifierNotification";


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        appManager = AppManager.getInstance(getApplicationContext());
        logger = Logger.getInstance(getApplicationContext());
        tinydb = new TinyDB(getApplicationContext());
        PACKAGE_NAME = getApplicationContext().getPackageName();
        mNotificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);

        // Fragments Setup
        getSupportFragmentManager().beginTransaction().replace(R.id.frameContainer, homeFragment).commit();
        btmAppBar = findViewById(R.id.bottomAppBar);
        btmAppBar.setNavigationOnClickListener((item) -> getSupportFragmentManager().beginTransaction().replace(R.id.frameContainer, homeFragment).commit());
        btmAppBar.setOnMenuItemClickListener((item) -> {
            switch (item.getItemId()) {
                case R.id.home:
                    getSupportFragmentManager().beginTransaction().replace(R.id.frameContainer, homeFragment).commit();
                    return true;
                case R.id.settings:
                    getSupportFragmentManager().beginTransaction().replace(R.id.frameContainer, settingsFragment).commit();
                    return true;
            }
            return false;
        });

        // Get intent, action and MIME type
        Intent intent = getIntent();
        if (intent.getType() != null && Intent.ACTION_SEND.equals(intent.getAction())) {
            if(intent.getType().contains("text")) {
                String sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
                addURL(sharedText);
            }
        }

        // If the user did not turn the notification listener service on we prompt him to do so
        if(!isNotificationServiceEnabled()){
            enableNotificationListenerAlertDialog = buildNotificationServiceAlertDialog();
            enableNotificationListenerAlertDialog.show();
        }

        FloatingActionButton serviceBtn = findViewById(R.id.serviceBtn);
        if(!tinydb.getBoolean(WORKNOTIFIER_LISTENER_ACTIVE)) {
            serviceBtn.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.colorOn)));
        } else {
            serviceBtn.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.colorOff)));
        }
        serviceBtn.setOnClickListener((v) -> {
            if(!tinydb.getBoolean(WORKNOTIFIER_LISTENER_ACTIVE)) {
                //start
                tinydb.putBoolean(WORKNOTIFIER_LISTENER_ACTIVE, true);
                DiagnosticsStore.recordMonitoringState(getApplicationContext(), true);
                serviceBtn.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.colorOff)));
                Toast.makeText(MainActivity.this, "Notification Monitoring Enabled", Toast.LENGTH_SHORT).show();
                logger.log("MainActivity", "onCreate-onClick", "Service Started");

                if(!tinydb.getBoolean(WORKNOTIFIER_HIDE_MONITOR_NTF)) {
                    Intent cIntent = new Intent(getApplicationContext(), MainActivity.class);
                    cIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    PendingIntent cPendingIntent = PendingIntent.getActivity(getApplicationContext(), 0, cIntent, PendingIntent.FLAG_IMMUTABLE);

                    Notification.Builder notification = new Notification.Builder(getApplicationContext(), MainActivity.NOTIFICATION_CHANNEL_ID)
                            .setContentTitle("WorkNotifier Enabled")
                            .setContentText("Forwarding notifications of monitored apps to watch")
                            .setSmallIcon(getApplicationInfo().icon)
                            .setContentIntent(cPendingIntent)
                            .setOngoing(true);

                    mNotificationManager.notify(SERVICE_NOTIFICATION_ID, notification.build());
                }
            } else {
                //stop
                tinydb.putBoolean(WORKNOTIFIER_LISTENER_ACTIVE, false);
                DiagnosticsStore.recordMonitoringState(getApplicationContext(), false);
                serviceBtn.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.colorOn)));
                Toast.makeText(MainActivity.this, "Notification Monitoring Disabled", Toast.LENGTH_SHORT).show();
                logger.log("MainActivity", "onCreate-onClick", "Service Stopped");

                if(!tinydb.getBoolean(WORKNOTIFIER_HIDE_MONITOR_NTF)) {
                    mNotificationManager.cancel(SERVICE_NOTIFICATION_ID);
                }
            }
        });

        // Create Notification channel to show notifications
        NotificationChannel channel = new NotificationChannel(NOTIFICATION_CHANNEL_ID, "WorkNotifier Notification", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("All Work Profile Notifications Captured");
        mNotificationManager.createNotificationChannel(channel);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (enableNotificationListenerAlertDialog != null) {
            enableNotificationListenerAlertDialog.dismiss();
            enableNotificationListenerAlertDialog = null;
        }
    }

    public void addURL(String input) {
        String normalizedInput = input == null ? "" : input.trim();
        if(normalizedInput.isEmpty()) {
            Toast.makeText(MainActivity.this, "Enter a package name or Play Store URL", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            String pkgName = extractPackageName(normalizedInput);
            if(TextUtils.isEmpty(pkgName)) {
                Toast.makeText(MainActivity.this, "Not a valid package or Play Store URL", Toast.LENGTH_SHORT).show();
                return;
            }

            if(appManager.containsPkg(pkgName)) {
                Toast.makeText(MainActivity.this, "App is already being monitored", Toast.LENGTH_SHORT).show();
            } else {
                ExecutorService executorService = Executors.newSingleThreadExecutor();
                AppInfo installedApp = resolveInstalledApp(pkgName);
                AppInfo app = installedApp == null ? new AppInfo() : installedApp;
                app.setAppPkg(pkgName);
                if(TextUtils.isEmpty(app.getAppName())) {
                    app.setAppName(pkgName);
                }

                executorService.execute(() -> {
                    if(installedApp == null && looksLikePlayStoreUrl(normalizedInput)) {
                        try {
                            Document doc = Jsoup.connect("https://play.google.com/store/apps/details?id="+pkgName).get();
                            Element image = doc.select("img[alt=\"Icon image\"]").first();
                            Element name = doc.select("[itemprop=\"name\"] span").first();

                            if (image != null) {
                                app.setAppIcon(new URL(image.attr("src").replaceAll("=s180-rw", "=s360-rw")));
                            }
                            if (name != null) {
                                app.setAppName(name.text());
                            }
                        } catch (NullPointerException | IOException e) {
                            e.printStackTrace();
                        }
                    }
                    appManager.addApp(app);
                    DiagnosticsStore.recordMonitoredAppAdded(getApplicationContext(), pkgName);
                    logger.log("MainActivity", "addURL", "App Added: "+app);

                    runOnUiThread(() -> {
                        if (homeFragment.adapter != null) {
                            homeFragment.adapter.notifyItemInserted(appManager.size()-1);
                        }
                        Toast.makeText(MainActivity.this, app.getAppName()+" is now being monitored", Toast.LENGTH_SHORT).show();
                    });
                });
            }
        } catch (MalformedURLException e) {
            Toast.makeText(MainActivity.this, "Not a valid URL", Toast.LENGTH_SHORT).show();
            e.printStackTrace();
        }

    }

    private boolean looksLikePlayStoreUrl(String input) {
        return input.startsWith("http://") || input.startsWith("https://") || input.startsWith("market://");
    }

    private String extractPackageName(String input) throws MalformedURLException {
        if (input.startsWith("market://")) {
            return Uri.parse(input).getQueryParameter("id");
        }
        if (!looksLikePlayStoreUrl(input)) {
            return input;
        }

        URL url = new URL(input);
        if(url.getHost() == null || !url.getHost().contains("play.google.com")) {
            return null;
        }
        Uri uri = Uri.parse(url.toString());
        return uri.getQueryParameter("id");
    }

    private AppInfo resolveInstalledApp(String pkgName) {
        try {
            PackageManager packageManager = getPackageManager();
            ApplicationInfo appInfo = packageManager.getApplicationInfo(pkgName, 0);
            CharSequence label = packageManager.getApplicationLabel(appInfo);
            AppInfo resolvedApp = new AppInfo();
            resolvedApp.setAppPkg(pkgName);
            resolvedApp.setAppName(label == null ? pkgName : label.toString());
            return resolvedApp;
        } catch (PackageManager.NameNotFoundException ignored) {
            return null;
        }
    }


    /**
     * Is Notification Service Enabled.
     * Verifies if the notification listener service is enabled.
     * Got it from: https://github.com/kpbird/NotificationListenerService-Example/blob/master/NLSExample/src/main/java/com/kpbird/nlsexample/NLService.java
     * @return True if enabled, false otherwise.
     */
    private boolean isNotificationServiceEnabled(){
        String pkgName = getPackageName();
        final String flat = Settings.Secure.getString(getContentResolver(),
                ENABLED_NOTIFICATION_LISTENERS);
        if (!TextUtils.isEmpty(flat)) {
            final String[] names = flat.split(":");
            for (String name : names) {
                final ComponentName cn = ComponentName.unflattenFromString(name);
                if (cn != null) {
                    if (TextUtils.equals(pkgName, cn.getPackageName())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Build Notification Listener Alert Dialog.
     * Builds the alert dialog that pops up if the user has not turned
     * the Notification Listener Service on yet.
     * @return An alert dialog which leads to the notification enabling screen
     */
    private AlertDialog buildNotificationServiceAlertDialog(){
        AlertDialog.Builder alertDialogBuilder = new AlertDialog.Builder(this)
                .setTitle(R.string.notification_listener_dialogue_title)
                .setMessage(R.string.notification_listener_dialogue_explanation)
                .setCancelable(false)
                .setPositiveButton(R.string.yes,
                    (dialog, id) -> startActivity(new Intent(ACTION_NOTIFICATION_LISTENER_SETTINGS)))
                .setNegativeButton(R.string.no,
                    (dialog, id) -> finishAndRemoveTask());
        return(alertDialogBuilder.create());
    }
}
