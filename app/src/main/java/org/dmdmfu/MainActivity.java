package org.dmdmfu;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherApps;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.UserHandle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.OutputStream;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class MainActivity extends Activity {
    private static final int PICK_APK = 41;
    private static final int CREATE_BACKUP = 42;
    private JSONObject pendingBackup;
    private DevicePolicyManager dpm;
    private ComponentName admin;
    private LinearLayout root, content;
    private TextView status;
    private int page = 0;
    private Uri selectedApk;
    private EditText packageSearch;
    private int packageFilter = 0;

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
        addTab(tabs, "Packages", 1);
        addTab(tabs, "Installer", 2);
        addTab(tabs, "Enterprise", 3);
        addTab(tabs, "Settings", 4);
        root.addView(tabs);
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        updateStatus();
        showPage(1);
    }

    @Override protected void onResume() {
        super.onResume();
        if (status != null) updateStatus();
        if (page == 1 && content != null) showPage(1);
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
        if (target == 1) showAllPackages();
        else if (target == 2) showInstaller();
        else if (target == 3) showEnterprise();
        else showSettings();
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

    private void showAllPackages() {
        heading("Package manager");
        message("Google services are included here and marked GMS. Use the filters or the three-dot menu on any package for actions.");
        packageSearch = new EditText(this);
        packageSearch.setSingleLine(true);
        packageSearch.setHint("Search app name or package ID");
        content.addView(packageSearch);
        LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        addFilter(filters, "All", 0);
        addFilter(filters, "GMS", 1);
        addFilter(filters, "System", 2);
        addFilter(filters, "User", 3);
        content.addView(filters);
        button("Refresh package list", () -> renderPackageRows(packageSearch.getText().toString()));
        packageSearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { renderPackageRows(s.toString()); }
            public void afterTextChanged(android.text.Editable e) {}
        });
        renderPackageRows("");
    }

    private void addFilter(LinearLayout parent, String label, int filter) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(10);
        b.setPadding(dp(2), 0, dp(2), 0);
        b.setOnClickListener(v -> {
            packageFilter = filter;
            renderPackageRows(packageSearch == null ? "" : packageSearch.getText().toString());
        });
        parent.addView(b, new LinearLayout.LayoutParams(0, -2, 1f));
    }

    private void renderPackageRows(String query) {
        if (content == null || page != 1) return;
        int firstRow = 5;
        while (content.getChildCount() > firstRow) content.removeViewAt(firstRow);
        String q = query == null ? "" : query.trim().toLowerCase();
        int shown = 0;
        for (ApplicationInfo info : installedApps()) {
            boolean system = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            boolean gms = googlePackage(info.packageName);
            if (packageFilter == 1 && !gms) continue;
            if (packageFilter == 2 && !system) continue;
            if (packageFilter == 3 && system) continue;
            if (!q.isEmpty() && !label(info).toLowerCase().contains(q) && !info.packageName.toLowerCase().contains(q)) continue;
            addPackageRow(info);
            shown++;
        }
        if (shown == 0) message("No packages match this filter.");
    }

    private void addPackageRow(ApplicationInfo info) {
        final String pkg = info.packageName;
        boolean system = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        boolean gms = googlePackage(pkg);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));
        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setText(label(info) + (gms ? "  • GMS/Google" : "") + (system ? "  • system" : "  • user"));
        name.setTextSize(15);
        name.setTypeface(null, 1);
        details.addView(name);
        TextView id = new TextView(this);
        id.setText(pkg + (info.enabled ? "" : " • disabled"));
        id.setTextSize(11);
        details.addView(id);
        row.addView(details, new LinearLayout.LayoutParams(0, -2, 1f));
        Button menu = new Button(this);
        menu.setText("⋮");
        menu.setTextSize(22);
        menu.setContentDescription("Actions for " + label(info));
        menu.setOnClickListener(v -> showPackageMenu(menu, info));
        row.addView(menu, new LinearLayout.LayoutParams(dp(52), dp(48)));
        content.addView(row);
        View line = new View(this);
        line.setBackgroundColor(0xFFDDDDDD);
        content.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private void showPackageMenu(View anchor, ApplicationInfo info) {
        final String pkg = info.packageName;
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add("Open app");
        popup.getMenu().add("App details");
        popup.getMenu().add("Copy package ID");
        boolean hidden = false;
        if (Build.VERSION.SDK_INT >= 21 && isManaged()) {
            try { hidden = dpm.isApplicationHidden(admin, pkg); } catch (Exception ignored) {}
            popup.getMenu().add(hidden ? "Unhide package" : "Hide package");
            boolean blocked = false;
            if (Build.VERSION.SDK_INT >= 28) {
                try { blocked = dpm.isUninstallBlocked(admin, pkg); } catch (Exception ignored) {}
            }
            popup.getMenu().add(blocked ? "Allow uninstall" : "Block uninstall");
            if (Build.VERSION.SDK_INT >= 24) {
                boolean suspended = false;
                try { suspended = dpm.isPackageSuspended(admin, pkg); } catch (Exception ignored) {}
                popup.getMenu().add(suspended ? "Resume app" : "Suspend app");
            }
        }
        final boolean wasHidden = hidden;
        popup.setOnMenuItemClickListener(item -> {
            String action = item.getTitle().toString();
            if (action.equals("Open app")) {
                Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch != null) startActivity(launch);
                else Toast.makeText(this, "No launch activity", Toast.LENGTH_SHORT).show();
            } else if (action.equals("App details")) {
                Intent details = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
                startActivity(details);
            } else if (action.equals("Copy package ID")) {
                ClipboardManager clipboard = (ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("Package ID", pkg));
                Toast.makeText(this, "Package ID copied", Toast.LENGTH_SHORT).show();
            } else if (action.equals("Hide package") || action.equals("Unhide package")) {
                try {
                    boolean ok = dpm.setApplicationHidden(admin, pkg, !wasHidden);
                    Toast.makeText(this, ok ? "Package state updated" : "Android rejected the change", Toast.LENGTH_LONG).show();
                    showPage(1);
                } catch (Exception e) { toastError(e); }
            } else if (action.equals("Block uninstall") || action.equals("Allow uninstall")) {
                try {
                    boolean block = action.equals("Block uninstall");
                    dpm.setUninstallBlocked(admin, pkg, block);
                    Toast.makeText(this, block ? "Uninstall blocked by Android policy" : "Uninstall allowed", Toast.LENGTH_LONG).show();
                    showPage(1);
                } catch (Exception e) { toastError(e); }
            } else if (action.equals("Suspend app") || action.equals("Resume app")) {
                try {
                    boolean suspend = action.equals("Suspend app");
                    String[] failed = dpm.setPackagesSuspended(admin, new String[]{pkg}, suspend);
                    if (failed != null && failed.length > 0) Toast.makeText(this, "Android could not change: " + failed[0], Toast.LENGTH_LONG).show();
                    else Toast.makeText(this, suspend ? "App suspended" : "App resumed", Toast.LENGTH_LONG).show();
                    showPage(1);
                } catch (Exception e) { toastError(e); }
            }
            return true;
        });
        popup.show();
    }

    private void showInstaller() {
        heading("APK installer");
        message("Choose an APK from local storage. DMDMFU hands it to Android's system package installer, which performs the install flow and any required verification or user confirmation. Device-owner status does not grant silent installation or privileged system-app placement.");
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
        else if (requestCode == CREATE_BACKUP && resultCode == RESULT_OK && data != null && data.getData() != null && pendingBackup != null) {
            try {
                OutputStream out = getContentResolver().openOutputStream(data.getData());
                if (out == null) throw new java.io.IOException("Could not open destination");
                out.write(pendingBackup.toString(2).getBytes("UTF-8"));
                out.close();
                Toast.makeText(this, "Policy export saved", Toast.LENGTH_LONG).show();
            } catch (Exception e) { toastError(e); }
            pendingBackup = null;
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

    private void showSettings() {
        heading("Settings");
        message("Device management settings and maintenance actions.");
        heading("Remove device management");
        if (Build.VERSION.SDK_INT >= 21 && isOwner()) {
            message("This action performs an Android-authorized factory reset. It erases user data and installed apps, removes DMDMFU device-owner management as part of the reset, and cannot be undone. Back up anything important first.");
            button("Remove MDM app — wipe device", () -> confirmManagementWipe(true));
        } else if (Build.VERSION.SDK_INT >= 21 && dpm.isProfileOwnerApp(getPackageName())) {
            message("This removes the managed work profile and its data. Personal-profile data is not intended to be erased.");
            button("Remove work profile management", () -> confirmManagementWipe(false));
        } else {
            message("DMDMFU is not currently a device owner or profile owner. There is no managed enrollment to remove from here.");
        }
        heading("Work profile app management");
        if (dpm.isProfileOwnerApp(getPackageName())) {
            message("Manage apps installed in this work profile independently from personal-profile copies.");
            button("Manage work profile apps", () -> showWorkProfileApps());
            if (Build.VERSION.SDK_INT >= 28) button("Load apps from personal profile", () -> showPersonalProfileApps());
        } else {
            message("Work-profile app management requires DMDMFU to be provisioned as profile owner.");
        }
        heading("Policy overview");
        button("View active policy states", () -> showPolicyOverview());
        heading("Cross-profile sharing");
        if (dpm.isProfileOwnerApp(getPackageName()) && Build.VERSION.SDK_INT >= 21) {
            message("Sharing is disabled until explicitly enabled. These controls add Android cross-profile intent routes for plain text sharing; they do not grant unrestricted file or data access.");
            button("Allow work profile to share text to personal", () -> configureCrossProfileSharing(DevicePolicyManager.FLAG_MANAGED_CAN_ACCESS_PARENT));
            button("Allow personal profile to share text to work", () -> configureCrossProfileSharing(DevicePolicyManager.FLAG_PARENT_CAN_ACCESS_MANAGED));
            button("Disable DMDMFU cross-profile sharing routes", () -> clearCrossProfileSharing());
        } else message("Cross-profile sharing controls require an active profile owner.");
        heading("Managed app configuration");
        if (isManaged()) {
            message("Set string-based managed configuration values for apps that declare Android managed configurations. The target app must support the keys you enter.");
            button("Configure an app", () -> promptManagedConfiguration());
        } else message("Managed app configuration requires device-owner or profile-owner enrollment.");
        heading("Enrollment diagnostics");
        button("Run enrollment diagnostics", () -> showEnrollmentDiagnostics());
        heading("Backup / export");
        message("Export supported DMDMFU policy state and package-level restrictions as a JSON snapshot. This does not contain app data, credentials, or a full device backup.");
        button("Export management settings", () -> exportManagementSettings());
        heading("Package policy");
        message("Use each package three-dot menu to block or allow uninstall, or hide/unhide it. Policies are limited to the managed device or profile.");
        heading("App information");
        message("Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        message("DMDMFU package: " + getPackageName());
        button("Open Android app settings", () -> startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
    }

    private void showPersonalProfileApps() {
        if (Build.VERSION.SDK_INT < 28 || !dpm.isProfileOwnerApp(getPackageName())) {
            message("This requires Android 9+ and an active profile-owner enrollment.");
            return;
        }
        heading("Apps available in personal profile");
        try {
            LauncherApps launcher = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (launcher == null) {
                message("Android's launcher profile service is unavailable.");
                return;
            }
            List<UserHandle> profiles = launcher.getProfiles();
            UserHandle personal = null;
            UserHandle current = Process.myUserHandle();
            for (UserHandle user : profiles) {
                if (!user.equals(current)) {
                    personal = user;
                    break;
                }
            }
            if (personal == null) {
                message("Android did not expose a separate personal profile to this work-profile app.");
                return;
            }
            List<LauncherActivityInfo> activities = launcher.getActivityList(null, personal);
            java.util.LinkedHashMap<String, String> apps = new java.util.LinkedHashMap<>();
            for (LauncherActivityInfo activity : activities) {
                String pkg = activity.getApplicationInfo().packageName;
                if (!pkg.equals(getPackageName()) && !apps.containsKey(pkg)) {
                    CharSequence label = activity.getLabel();
                    apps.put(pkg, label == null ? pkg : label.toString());
                }
            }
            if (apps.isEmpty()) {
                message("No launchable personal-profile apps were exposed by Android.");
                return;
            }
            message("Select an app to install its existing package into the work profile. Android may still require the app to be available for this device/user.");
            for (java.util.Map.Entry<String, String> entry : apps.entrySet()) {
                final String pkg = entry.getKey();
                Button install = new Button(this);
                install.setText("Add " + entry.getValue() + " to work profile");
                install.setOnClickListener(v -> {
                    try {
                        boolean installed = dpm.installExistingPackage(admin, pkg);
                        Toast.makeText(this, installed ? "App added to work profile" : "Android could not install this app in the work profile", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        toastError(e);
                    }
                });
                content.addView(install);
                TextView id = new TextView(this);
                id.setText(pkg);
                id.setTextSize(11);
                content.addView(id);
            }
        } catch (Exception e) {
            toastError(e);
            message("Android did not allow access to the personal-profile app list.");
        }
    }

    private void showWorkProfileApps() {
        if (Build.VERSION.SDK_INT < 21 || !dpm.isProfileOwnerApp(getPackageName())) {
            message("This page requires an active work-profile owner.");
            return;
        }
        heading("Work profile apps");
        message("These are packages visible to DMDMFU inside its managed profile. Actions affect this profile, not the personal-profile copy.");
        List<ApplicationInfo> apps = installedApps();
        if (apps.isEmpty()) message("No apps are visible.");
        for (ApplicationInfo info : apps) {
            final String pkg = info.packageName;
            if (pkg.equals(getPackageName())) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            TextView labelView = new TextView(this);
            labelView.setText(label(info) + "\\n" + pkg);
            row.addView(labelView);
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            Button launch = new Button(this); launch.setText("Open");
            launch.setOnClickListener(v -> {
                Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
                if (i != null) startActivity(i); else Toast.makeText(this, "No launch activity", Toast.LENGTH_SHORT).show();
            });
            actions.addView(launch);
            Button hide = new Button(this); hide.setText("Hide / unhide");
            hide.setOnClickListener(v -> {
                try {
                    boolean current = dpm.isApplicationHidden(admin, pkg);
                    dpm.setApplicationHidden(admin, pkg, !current);
                    showWorkProfileApps();
                } catch (Exception e) { toastError(e); }
            });
            actions.addView(hide);
            Button uninstall = new Button(this); uninstall.setText("Block / allow uninstall");
            uninstall.setOnClickListener(v -> {
                try {
                    boolean current = Build.VERSION.SDK_INT >= 28 && dpm.isUninstallBlocked(admin, pkg);
                    dpm.setUninstallBlocked(admin, pkg, !current);
                    Toast.makeText(this, !current ? "Uninstall blocked" : "Uninstall allowed", Toast.LENGTH_SHORT).show();
                } catch (Exception e) { toastError(e); }
            });
            actions.addView(uninstall);
            if (Build.VERSION.SDK_INT >= 24) {
                Button suspend = new Button(this); suspend.setText("Suspend / resume");
                suspend.setOnClickListener(v -> {
                    try {
                        boolean suspended = dpm.isPackageSuspended(admin, pkg);
                        String[] failed = dpm.setPackagesSuspended(admin, new String[]{pkg}, !suspended);
                        if (failed != null && failed.length > 0) Toast.makeText(this, "Android could not change: " + failed[0], Toast.LENGTH_LONG).show();
                        else Toast.makeText(this, suspended ? "App resumed" : "App suspended", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) { toastError(e); }
                });
                actions.addView(suspend);
            }
            row.addView(actions);
            content.addView(row);
            View divider = new View(this); divider.setBackgroundColor(0xFFDDDDDD);
            content.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        }
    }

    private void showPolicyOverview() {
        heading("Active policy overview");
        message("Enrollment: " + (isOwner() ? "Device owner" : dpm.isProfileOwnerApp(getPackageName()) ? "Profile owner" : "Not enrolled"));
        if (!isManaged()) {
            message("No active DMDMFU owner policies can be inspected. Legacy device-admin activation is not device-owner enrollment.");
            return;
        }
        try { message("Screen capture disabled: " + (Build.VERSION.SDK_INT >= 21 ? dpm.getScreenCaptureDisabled(admin) : "unsupported")); } catch (Exception e) { message("Screen capture state unavailable: " + e.getMessage()); }
        if (Build.VERSION.SDK_INT >= 34) {
            try { message("Status bar disabled: " + dpm.isStatusBarDisabled()); } catch (Exception e) { message("Status bar state unavailable."); }
        } else message("Status bar state: not inspectable through the supported API on this Android version.");
        if (Build.VERSION.SDK_INT >= 30) {
            try { message("Automatic time enabled: " + dpm.getAutoTimeEnabled(admin)); } catch (Exception e) { message("Automatic time state unavailable."); }
        }
        if (Build.VERSION.SDK_INT >= 24) {
            int suspended = 0, hidden = 0, blocked = 0;
            for (ApplicationInfo app : installedApps()) {
                try { if (dpm.isPackageSuspended(admin, app.packageName)) suspended++; } catch (Exception ignored) {}
                try { if (dpm.isApplicationHidden(admin, app.packageName)) hidden++; } catch (Exception ignored) {}
                if (Build.VERSION.SDK_INT >= 28) try { if (dpm.isUninstallBlocked(admin, app.packageName)) blocked++; } catch (Exception ignored) {}
            }
            message("Suspended apps in this profile: " + suspended);
            message("Hidden apps in this profile: " + hidden);
            message("Apps protected from uninstall: " + blocked);
        } else message("App suspension counts require Android 7.0+.");
    }

    private void configureCrossProfileSharing(int direction) {
        if (Build.VERSION.SDK_INT < 21 || !dpm.isProfileOwnerApp(getPackageName())) return;
        new AlertDialog.Builder(this).setTitle("Enable cross-profile text sharing?")
            .setMessage("This adds an Android intent route for ACTION_SEND with plain text in the selected direction. It may make text shared from apps available across the personal/work boundary. Enable only if you want this flow.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Enable", (dialog, which) -> {
                try {
                    IntentFilter filter = new IntentFilter(Intent.ACTION_SEND);
                    filter.addCategory(Intent.CATEGORY_DEFAULT);
                    filter.addDataType("text/plain");
                    dpm.addCrossProfileIntentFilter(admin, filter, direction);
                    Toast.makeText(this, "Cross-profile text route enabled", Toast.LENGTH_LONG).show();
                } catch (Exception e) { toastError(e); }
            }).show();
    }

    private void clearCrossProfileSharing() {
        if (Build.VERSION.SDK_INT < 21 || !dpm.isProfileOwnerApp(getPackageName())) return;
        new AlertDialog.Builder(this).setTitle("Disable cross-profile sharing routes?")
            .setMessage("Android will clear cross-profile intent filters managed by DMDMFU.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Disable routes", (dialog, which) -> {
                try { dpm.clearCrossProfileIntentFilters(admin); Toast.makeText(this, "Cross-profile routes cleared", Toast.LENGTH_SHORT).show(); }
                catch (Exception e) { toastError(e); }
            }).show();
    }

    private void promptManagedConfiguration() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        EditText pkg = new EditText(this); pkg.setSingleLine(true); pkg.setHint("Target package ID (e.g. com.example.app)");
        EditText key = new EditText(this); key.setSingleLine(true); key.setHint("Configuration key");
        EditText value = new EditText(this); value.setSingleLine(true); value.setHint("String value");
        form.addView(pkg); form.addView(key); form.addView(value);
        new AlertDialog.Builder(this).setTitle("Managed app configuration").setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Apply", (dialog, which) -> {
                String p = pkg.getText().toString().trim(), k = key.getText().toString().trim();
                if (p.isEmpty() || k.isEmpty()) { Toast.makeText(this, "Package and key are required", Toast.LENGTH_LONG).show(); return; }
                try {
                    getPackageManager().getApplicationInfo(p, 0);
                    android.os.Bundle config = dpm.getApplicationRestrictions(admin, p);
                    if (config == null) config = new android.os.Bundle();
                    config.putString(k, value.getText().toString());
                    dpm.setApplicationRestrictions(admin, p, config);
                    Toast.makeText(this, "Configuration sent to " + p, Toast.LENGTH_LONG).show();
                } catch (Exception e) { toastError(e); }
            }).show();
    }

    private void showEnrollmentDiagnostics() {
        heading("Enrollment diagnostics");
        message("Android: " + Build.VERSION.RELEASE + " / API " + Build.VERSION.SDK_INT);
        message("Package: " + getPackageName());
        message("Device owner: " + isOwner());
        message("Profile owner: " + dpm.isProfileOwnerApp(getPackageName()));
        message("Legacy device-admin active: " + dpm.isAdminActive(admin));
        if (isOwner()) message("DMDMFU has device-owner scope. Device-wide policies may still be restricted by Android version, OEM implementation, or other administrators.");
        else if (dpm.isProfileOwnerApp(getPackageName())) message("DMDMFU has managed-profile scope. Policies generally affect only the work profile; device-wide operations are unavailable.");
        else message("DMDMFU is not enrolled as owner. Activating legacy device admin alone does not grant DevicePolicyManager owner privileges. Provision owner status using Android's supported setup-time enrollment process.");
        if (Build.VERSION.SDK_INT < 24) message("App suspension is unavailable below Android 7.0.");
        if (Build.VERSION.SDK_INT < 28) message("Uninstall-block state inspection and personal-to-work app transfer are limited on this Android version.");
    }

    private void exportManagementSettings() {
        try {
            JSONObject data = new JSONObject();
            data.put("format", "dmdmfu-policy-export");
            data.put("version", 1);
            data.put("androidRelease", Build.VERSION.RELEASE);
            data.put("apiLevel", Build.VERSION.SDK_INT);
            data.put("packageName", getPackageName());
            data.put("enrollment", isOwner() ? "device-owner" : dpm.isProfileOwnerApp(getPackageName()) ? "profile-owner" : "none");
            JSONObject policies = new JSONObject();
            if (isManaged()) {
                if (Build.VERSION.SDK_INT >= 21) policies.put("screenCaptureDisabled", dpm.getScreenCaptureDisabled(admin));
                if (Build.VERSION.SDK_INT >= 34) policies.put("statusBarDisabled", dpm.isStatusBarDisabled());
                if (Build.VERSION.SDK_INT >= 30) policies.put("autoTimeEnabled", dpm.getAutoTimeEnabled(admin));
            }
            data.put("policies", policies);
            JSONArray packages = new JSONArray();
            for (ApplicationInfo app : installedApps()) {
                JSONObject item = new JSONObject();
                item.put("package", app.packageName);
                if (isManaged() && Build.VERSION.SDK_INT >= 21) {
                    try { item.put("hidden", dpm.isApplicationHidden(admin, app.packageName)); } catch (Exception ignored) {}
                }
                if (isManaged() && Build.VERSION.SDK_INT >= 28) {
                    try { item.put("uninstallBlocked", dpm.isUninstallBlocked(admin, app.packageName)); } catch (Exception ignored) {}
                }
                if (isManaged() && Build.VERSION.SDK_INT >= 24) {
                    try { item.put("suspended", dpm.isPackageSuspended(admin, app.packageName)); } catch (Exception ignored) {}
                }
                packages.put(item);
            }
            data.put("packages", packages);
            pendingBackup = data;
            Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            create.addCategory(Intent.CATEGORY_OPENABLE);
            create.setType("application/json");
            create.putExtra(Intent.EXTRA_TITLE, "dmdmfu-policy-backup.json");
            startActivityForResult(create, CREATE_BACKUP);
        } catch (Exception e) { toastError(e); }
    }

    private void confirmManagementWipe(boolean fullDevice) {
        String title = fullDevice ? "Factory reset this device?" : "Remove managed work profile?";
        String body = fullDevice ? "This erases the device user data and apps. DMDMFU management is removed by the reset. This cannot be undone." : "This removes the managed work profile and erases its apps and data. Personal-profile data is not intended to be erased.";
        new AlertDialog.Builder(this).setTitle(title).setMessage(body)
                .setNegativeButton("Cancel", (dialog, which) -> dialog.dismiss())
                .setPositiveButton(fullDevice ? "Wipe device" : "Remove work profile", (dialog, which) -> {
                    try { dpm.wipeData(0); } catch (Exception e) { toastError(e); }
                }).show();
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
