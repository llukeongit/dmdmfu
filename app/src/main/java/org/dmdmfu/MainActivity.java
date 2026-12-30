package org.dmdmfu;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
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
    private static final int PICK_APK = 41;
    private DevicePolicyManager dpm;
    private ComponentName admin;
    private LinearLayout root, content;
    private TextView status;
    private int page = 0;
    private Uri selectedApk;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        admin = new ComponentName(this, DmdDeviceAdminReceiver.class);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        TextView title = new TextView(this);
        title.setText("DMDMFU");
        title.setTextSize(27);
        title.setTypeface(null, 1);
        root.addView(title);
        status = new TextView(this);
        status.setTextSize(13);
        status.setPadding(dp(10), dp(10), dp(10), dp(10));
        status.setBackgroundColor(0xFFECEFF1);
        root.addView(status);
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        addTab(tabs, "GMS", 0);
        addTab(tabs, "Packages", 1);
        addTab(tabs, "Installer", 2);
        addTab(tabs, "Enterprise", 3);
        root.addView(tabs);
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        updateStatus();
        showPage(0);
    }

    @Override protected void onResume() {
        super.onResume();
        if (status != null) updateStatus();
    }

    private void addTab(LinearLayout tabs, String label, int target) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(11);
        b.setPadding(dp(3), 0, dp(3), 0);
        b.setOnClickListener(v -> showPage(target));
        tabs.addView(b, new LinearLayout.LayoutParams(0, -2, 1f));
    }

    private boolean isOwner() { return dpm.isDeviceOwnerApp(getPackageName()); }
    private boolean isManaged() { return isOwner() || dpm.isProfileOwnerApp(getPackageName()); }

    private void updateStatus() {
        if (Build.VERSION.SDK_INT < 21) status.setText("Android " + Build.VERSION.RELEASE + " • basic installer only; Enterprise package controls need API 21+.");
        else if (isOwner()) status.setText("Device owner active • full device scope");
        else if (dpm.isProfileOwnerApp(getPackageName())) status.setText("Profile owner active • managed profile scope only");
        else status.setText("Not enrolled • standard app mode. Provision as device/profile owner to unlock policy controls.");
    }

    private void showPage(int target) {
        page = target;
        content.removeAllViews();
        if (target == 0) showGooglePackages();
        else if (target == 1) showAllPackages();
        else if (target == 2) showInstaller();
        else showEnterprise();
    }

    private void heading(String text) {
        TextView t = new TextView(this);
        t.setText(text); t.setTextSize(20); t.setTypeface(null, 1);
        t.setPadding(0, dp(14), 0, dp(8)); content.addView(t);
    }

    private void message(String text) {
        TextView t = new TextView(this);
        t.setText(text); t.setTextSize(14); t.setPadding(0, dp(8), 0, dp(8));
        content.addView(t);
    }

    private void button(String label, Runnable action) {
        Button b = new Button(this); b.setText(label);
        b.setOnClickListener(v -> action.run()); content.addView(b);
    }

    private List<ApplicationInfo> installedApps() {
        List<ApplicationInfo> apps = new ArrayList<>();
        try { apps.addAll(getPackageManager().getInstalledApplications(PackageManager.GET_META_DATA)); }
        catch (Exception e) { message("Package query failed: " + e.getMessage()); }
        Collections.sort(apps, (a,b) -> label(a).compareToIgnoreCase(label(b)));
        return apps;
    }

    private String label(ApplicationInfo i) {
        CharSequence s = i.loadLabel(getPackageManager());
        return s == null ? i.packageName : s.toString();
    }

    private boolean googlePackage(String p) {
        return p.startsWith("com.google.") || p.equals("com.android.vending");
    }

    private void showGooglePackages() {
        heading("Google services and components");
        message("Review each package carefully. Hiding is reversible but does not delete the APK or its data. Removing core GMS components can break apps.");
        if (Build.VERSION.SDK_INT < 21 || !isManaged()) {
            message("Enroll DMDMFU as device owner or profile owner to use the hide/unhide controls. Standard mode cannot silently manage other apps.");
        }
        for (ApplicationInfo i : installedApps()) if (googlePackage(i.packageName)) addPackageRow(i, true);
    }

    private void showAllPackages() {
        heading("Package manager");
        message("Installed applications visible to this Android user/profile. System packages are marked; Android restricts what a normal app can change.");
        for (ApplicationInfo i : installedApps()) addPackageRow(i, false);
    }

    private void addPackageRow(ApplicationInfo info, boolean googleOnly) {
        final String pkg = info.packageName;
        boolean system = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));
        TextView name = new TextView(this);
        name.setText(label(info) + (system ? " • system" : " • user"));
        name.setTextSize(16); name.setTypeface(null, 1); row.addView(name);
        TextView detail = new TextView(this);
        detail.setText(pkg + (info.enabled ? "" : " • disabled"));
        detail.setTextSize(12); row.addView(detail);
        Button launch = new Button(this); launch.setText("Open app");
        launch.setOnClickListener(v -> {
            Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent != null) startActivity(intent);
            else Toast.makeText(this, "No launch activity", Toast.LENGTH_SHORT).show();
        });
        row.addView(launch);
        if (Build.VERSION.SDK_INT >= 21 && isManaged()) {
            try {
                boolean hidden = dpm.isApplicationHidden(admin, pkg);
                Button toggle = new Button(this);
                toggle.setText(hidden ? "Unhide" : "Hide");
                toggle.setOnClickListener(v -> {
                    try {
                        boolean ok = dpm.setApplicationHidden(admin, pkg, !hidden);
                        Toast.makeText(this, ok ? "Package state changed" : "Android rejected the change", Toast.LENGTH_LONG).show();
                        showPage(page);
                    } catch (Exception e) { toastError(e); }
                });
                row.addView(toggle);
            } catch (Exception ignored) {}
        }
        View line = new View(this); line.setBackgroundColor(0xFFDDDDDD);
        row.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));
        content.addView(row);
    }

    private void showInstaller() {
        heading("APK installer");
        message("Choose an APK from local storage. Android's system installer will verify it and ask for confirmation. DMDMFU does not bypass Android's install protections.");
        button("Choose APK", () -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.setType("application/vnd.android.package-archive");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(pick, PICK_APK);
        });
        if (selectedApk != null) {
            message("Selected: " + selectedApk.toString());
            button("Install selected APK", () -> installSelected());
        }
        heading("Install as system app");
        message("Unavailable from an ordinary APK or Device Policy Controller. Making an app a true privileged/system app requires OEM or ROM image integration, or an explicitly privileged/root-managed environment. This option is informational and will not pretend to perform a normal install as system.");
        Button system = new Button(this); system.setText("Install as system — unavailable");
        system.setEnabled(false); content.addView(system);
    }

    private void installSelected() {
        if (selectedApk == null) return;
        try {
            Intent install = new Intent(Intent.ACTION_INSTALL_PACKAGE);
            install.setData(selectedApk);
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(install);
        } catch (Exception e) { toastError(e); }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_APK && resultCode == RESULT_OK && data != null) {
            selectedApk = data.getData();
            if (selectedApk != null) {
                try { getContentResolver().takePersistableUriPermission(selectedApk, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
                catch (Exception ignored) {}
            }
            showPage(2);
        }
    }

    private void showEnterprise() {
        heading("Android Enterprise controls");
        message("Policy controls require device-owner status for device-wide effects. Profile-owner policies apply only inside the managed profile. Unsupported APIs are shown as unavailable on older Android versions.");
        message("Enrollment: " + (isOwner() ? "Device owner" : dpm.isProfileOwnerApp(getPackageName()) ? "Profile owner" : "Not enrolled"));
        if (!isManaged()) {
            button("Open device admin activation", () -> {
                Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
                i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Enable DMDMFU device administration. This alone does not grant device-owner privileges.");
                startActivity(i);
            });
            message("Device-owner provisioning is a separate Android setup-time process; activating legacy device-admin does not make this app device owner.");
        }
        if (Build.VERSION.SDK_INT >= 21) {
            policyButton("Disable screen capture", "Enable screen capture", () -> dpm.getScreenCaptureDisabled(admin), v -> dpm.setScreenCaptureDisabled(admin, v), isOwner());
        }
        if (Build.VERSION.SDK_INT >= 34) {
            policyButton("Disable status bar", "Enable status bar", () -> dpm.isStatusBarDisabled(), v -> dpm.setStatusBarDisabled(admin, v), isOwner());
        } else if (Build.VERSION.SDK_INT >= 23) {
            message("Status-bar restriction can be set on this Android version, but reliable state inspection is only available from API 34; control is omitted to avoid an unsafe toggle.");
        }
        if (Build.VERSION.SDK_INT >= 23) {
            heading("Keyguard");
            message("Disabling the keyguard weakens device security and may have no effect while a secure screen lock is configured. Use only on a dedicated, managed kiosk device.");
            button("Disable keyguard", () -> {
                try {
                    boolean ok = dpm.setKeyguardDisabled(admin, true);
                    Toast.makeText(this, ok ? "Keyguard policy applied" : "Android could not disable keyguard (a secure lock may be set)", Toast.LENGTH_LONG).show();
                } catch (Exception e) { toastError(e); }
            });
            button("Re-enable keyguard", () -> {
                try { dpm.setKeyguardDisabled(admin, false); Toast.makeText(this, "Keyguard re-enabled", Toast.LENGTH_LONG).show(); }
                catch (Exception e) { toastError(e); }
            });
            if (!isOwner()) {
                // Keep device-wide keyguard operations unavailable until proper ownership is provisioned.
                int start = content.getChildCount() - 2;
                for (int i = start; i < content.getChildCount(); i++) content.getChildAt(i).setEnabled(false);
            }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            policyButton("Disable automatic time", "Enable automatic time", () -> !dpm.getAutoTimeEnabled(admin), v -> dpm.setAutoTimeEnabled(admin, !v), isOwner());
        }
        heading("Other useful Enterprise APIs");
        message("Available for future modules: managed configurations, app allow/deny lists, lock-task/kiosk mode, persistent preferred activities, cross-profile intent filters, password quality and expiration policies, key/certificate installation, Wi-Fi configuration, delegated scopes, organization-owned profile controls, and security logging. Each API has Android-version and owner-role restrictions.");
    }

    private interface BoolGet { boolean get(); }
    private interface BoolSet { void set(boolean value); }

    private void policyButton(String onLabel, String offLabel, BoolGet getter, BoolSet setter, boolean owner) {
        Button b = new Button(this);
        if (!owner) { b.setText(onLabel + " • device owner required"); b.setEnabled(false); }
        else {
            boolean current = false;
            try { current = getter.get(); } catch (Exception ignored) {}
            final boolean next = !current;
            b.setText(current ? offLabel : onLabel);
            b.setOnClickListener(v -> {
                try { setter.set(next); showPage(3); }
                catch (Exception e) { toastError(e); }
            });
        }
        content.addView(b);
    }

    private void toastError(Exception e) {
        Toast.makeText(this, e.getClass().getSimpleName() + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
    }

    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
