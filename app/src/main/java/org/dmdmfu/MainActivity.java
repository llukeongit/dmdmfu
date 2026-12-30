package org.dmdmfu;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class MainActivity extends Activity {
    private DevicePolicyManager dpm;
    private ComponentName admin;
    private LinearLayout appList;
    private TextView status;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        admin = new ComponentName(this, DmdDeviceAdminReceiver.class);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(12));

        TextView title = new TextView(this);
        title.setText("DMDMFU");
        title.setTextSize(28);
        title.setTypeface(null, 1);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Derestriction Mobile Device Management For Users");
        subtitle.setTextSize(14);
        subtitle.setPadding(0, dp(4), 0, dp(14));
        root.addView(subtitle);

        status = new TextView(this);
        status.setTextSize(14);
        status.setPadding(dp(12), dp(12), dp(12), dp(12));
        status.setBackgroundColor(0xFFECEFF1);
        root.addView(status);

        TextView warning = new TextView(this);
        warning.setText("Hiding an app does not delete its APK or data. Hiding Google Play services may break apps that depend on it. Keep core system components enabled.");
        warning.setTextSize(13);
        warning.setPadding(0, dp(12), 0, dp(12));
        root.addView(warning);

        Button refresh = new Button(this);
        refresh.setText("Refresh Google apps");
        refresh.setOnClickListener(v -> refreshApps());
        root.addView(refresh);

        ScrollView scroll = new ScrollView(this);
        appList = new LinearLayout(this);
        appList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(appList);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        updateStatus();
        refreshApps();
    }

    @Override protected void onResume() {
        super.onResume();
        updateStatus();
        if (appList != null) refreshApps();
    }

    private void updateStatus() {
        if (Build.VERSION.SDK_INT < 21) {
            status.setText("App management needs Android 5.0 (API 21)+. The app can install on Android 4.4 (API 19).");
        } else if (dpm.isDeviceOwnerApp(getPackageName())) {
            status.setText("Device owner: active. App management is available device-wide.");
        } else if (dpm.isProfileOwnerApp(getPackageName())) {
            status.setText("Profile owner: active. Management is limited to this managed profile.");
        } else {
            status.setText("Not enrolled. Installing the APK is not enough: DMDMFU must be provisioned as device owner or managed-profile owner.");
        }
    }

    private void refreshApps() {
        if (appList == null) return;
        appList.removeAllViews();
        if (Build.VERSION.SDK_INT < 21 ||
                (!dpm.isDeviceOwnerApp(getPackageName()) && !dpm.isProfileOwnerApp(getPackageName()))) {
            addMessage("Enroll DMDMFU as device owner to manage apps. Once enrolled, Google packages installed in this user/profile will be listed here.");
            return;
        }

        PackageManager pm = getPackageManager();
        List<ApplicationInfo> matches = new ArrayList<>();
        try {
            for (ApplicationInfo info : pm.getInstalledApplications(PackageManager.GET_META_DATA)) {
                String p = info.packageName;
                if (p != null && !p.equals(getPackageName()) && isGooglePackage(p)) matches.add(info);
            }
        } catch (Exception e) {
            addMessage("Could not read installed applications: " + e.getMessage());
            return;
        }

        Collections.sort(matches, new Comparator<ApplicationInfo>() {
            @Override public int compare(ApplicationInfo a, ApplicationInfo b) {
                return appLabel(a, pm).compareToIgnoreCase(appLabel(b, pm));
            }
        });
        if (matches.isEmpty()) {
            addMessage("No matching Google packages found in this profile.");
            return;
        }
        for (ApplicationInfo info : matches) addAppRow(info, pm);
    }

    private boolean isGooglePackage(String p) {
        return p.startsWith("com.google.") || p.equals("com.android.vending");
    }

    private String appLabel(ApplicationInfo info, PackageManager pm) {
        CharSequence label = info.loadLabel(pm);
        return label == null ? info.packageName : label.toString();
    }

    private void addAppRow(ApplicationInfo info, PackageManager pm) {
        final String pkg = info.packageName;
        final boolean hidden;
        try {
            hidden = dpm.isApplicationHidden(admin, pkg);
        } catch (Exception e) {
            return;
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));

        TextView name = new TextView(this);
        name.setText(appLabel(info, pm) + (hidden ? "  [HIDDEN]" : ""));
        name.setTextSize(16);
        name.setTypeface(null, 1);
        row.addView(name);

        TextView packageName = new TextView(this);
        packageName.setText(pkg + (((info.flags & ApplicationInfo.FLAG_SYSTEM) != 0) ? " • system app" : ""));
        packageName.setTextSize(12);
        row.addView(packageName);

        Button action = new Button(this);
        action.setText(hidden ? "Unhide app" : "Hide app");
        action.setOnClickListener(v -> setHidden(pkg, !hidden));
        row.addView(action);

        View divider = new View(this);
        divider.setBackgroundColor(0xFFDDDDDD);
        row.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        appList.addView(row);
    }

    private void addMessage(String message) {
        TextView view = new TextView(this);
        view.setText(message);
        view.setTextSize(15);
        view.setPadding(0, dp(14), 0, dp(14));
        appList.addView(view);
    }

    private void setHidden(String pkg, boolean hidden) {
        if (Build.VERSION.SDK_INT < 21) return;
        try {
            boolean ok = dpm.setApplicationHidden(admin, pkg, hidden);
            Toast.makeText(this, ok ? (hidden ? "App hidden" : "App unhidden") : "Android did not apply the change", Toast.LENGTH_LONG).show();
        } catch (SecurityException e) {
            Toast.makeText(this, "Permission denied. Check device-owner provisioning.", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Could not change app state: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
        updateStatus();
        refreshApps();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
