package com.opushkarev.worknotifier;

import static com.opushkarev.worknotifier.WorkNotifierPrefs.SERVICE_NOTIFICATION_ID;
import static com.opushkarev.worknotifier.WorkNotifierPrefs.WORKNOTIFIER_HIDE_MONITOR_NTF;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;

import androidx.fragment.app.Fragment;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import com.google.android.material.switchmaterial.SwitchMaterial;

public class SettingsFragment extends Fragment {

    private TinyDB tinydb;
    private NotificationManager mNotificationManager;
    private SwitchMaterial activeNtfSwitch;
    private TextView diagnosticsReport;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_settings, container, false);
        mNotificationManager = (NotificationManager) getActivity().getSystemService(Context.NOTIFICATION_SERVICE);
        tinydb = new TinyDB(view.getContext());
        int versionCode = BuildConfig.VERSION_CODE;
        String versionName = BuildConfig.VERSION_NAME;

        TextView appVersion = view.findViewById(R.id.appVersion);
        appVersion.setText(versionName+"  <"+versionCode+"/>");
        activeNtfSwitch = view.findViewById(R.id.activeNtfSwitch);
        activeNtfSwitch.setOnClickListener((v) -> {
            boolean val = !tinydb.getBoolean(WORKNOTIFIER_HIDE_MONITOR_NTF);
            tinydb.putBoolean(WORKNOTIFIER_HIDE_MONITOR_NTF, val);
            activeNtfSwitch.setChecked(val);

            if(tinydb.getBoolean(WORKNOTIFIER_HIDE_MONITOR_NTF)) {
                mNotificationManager.cancel(SERVICE_NOTIFICATION_ID);
            }
        });

        Button openListenerSettingsBtn = view.findViewById(R.id.openListenerSettingsBtn);
        openListenerSettingsBtn.setOnClickListener(v ->
                startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")));

        Button openNotificationSettingsBtn = view.findViewById(R.id.openNotificationSettingsBtn);
        openNotificationSettingsBtn.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().getPackageName());
            startActivity(intent);
        });

        Button resetDiagnosticsBtn = view.findViewById(R.id.resetDiagnosticsBtn);
        resetDiagnosticsBtn.setOnClickListener(v -> {
            DiagnosticsStore.clear(requireContext());
            refreshDiagnostics();
        });

        diagnosticsReport = view.findViewById(R.id.diagnosticsReport);
        refreshDiagnostics();
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshDiagnostics();
    }

    private void refreshDiagnostics() {
        if (getContext() == null) {
            return;
        }
        if (activeNtfSwitch != null) {
            activeNtfSwitch.setChecked(tinydb.getBoolean(WORKNOTIFIER_HIDE_MONITOR_NTF));
        }
        if (diagnosticsReport != null) {
            diagnosticsReport.setText(DiagnosticsStore.buildReport(requireContext()));
        }
    }
}
