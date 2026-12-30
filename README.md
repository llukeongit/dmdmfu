> [!CAUTION]
> **Keep Android Open** — [Learn more and take action at keepandroidopen.org](https://keepandroidopen.org).

# DMDMFU
**Derestriction Mobile Device Management For Users**

DMDMFU is an open-source Android Device Policy Controller (DPC) prototype. Its goal is to give device owners clear, user-controlled access to Android Enterprise management features and practical package-management tools.

## Current implementation

- Java Android application with no third-party runtime dependencies.
- **Packages tab:** combines all installed packages and Google/GMS components in one searchable list, with All/GMS/System/User filters. Google packages are clearly tagged. Each package has a three-dot menu with Open app, App details, Copy package ID, and policy-backed Hide/Unhide where permitted.
- **Installer tab:** picks an APK through Android's Storage Access Framework and hands it to Android's trusted package installer for user confirmation.
- **Enterprise tab:** reports enrollment and exposes device-owner controls for screen-capture restriction, status-bar restriction, keyguard restriction, and automatic-time policy on supported Android versions.
- Manually triggered GitHub Actions workflow builds a debug APK.

## Important Android limitations

**Hide is not uninstall.** Android's public DevicePolicyManager API can make an application unavailable while keeping its APK and data on the device. It does not generally remove a preinstalled system APK from the read-only system image.

**Install as system is not available to a regular app or DPC.** The installer tab deliberately marks this option unavailable instead of pretending a normal APK install can grant system or privileged status. A true system/privileged app generally has to be integrated into an OEM/ROM system image and appropriately allowlisted, or installed through a separately authorized privileged/root environment. DMDMFU does not bypass Android's security model.

**APK installation remains user-confirmed.** DMDMFU selects the APK and invokes Android's package installer. Android performs signature and package checks and presents the installation UI. This is not a silent installer.

**Enrollment is required for policy controls.** Installing DMDMFU like a normal APK does not grant device-management privileges. The app must be provisioned as device owner, or as profile owner for a managed profile. Device-owner provisioning is intended for a device being set up/managed by its owner and can require a factory-reset setup flow. A profile owner only manages its managed profile, not the personal side of the device. Activating legacy device-admin alone does not grant device-owner privileges.

**Enterprise APIs are role- and version-restricted.** Some policies require device owner, some support profile owner, and others depend on Android version or OEM implementation. The current controls are intentionally conservative and device-owner-only.

Hiding Google Play services or other core packages can break app installation, notifications, location, sign-in, or other dependent functionality. Review each package before changing it.

## Android compatibility

- App install minimum: **API 19 / Android 4.4**.
- Google-app hide/unhide management: **API 21 / Android 5.0 and newer**, because that is when the method became available.
- Current microG GmsCore source sets androidMinSdk = 19; actual microG functionality still depends on ROM support, including signature spoofing. See the [microG system requirements](https://github.com/microg/GmsCore/wiki).

## Planned enterprise modules

Potential follow-on modules include managed app configurations, app allow/deny policies, lock-task/kiosk mode, persistent preferred activities, cross-profile intent filters, password quality and expiration policies, certificate/key installation, managed Wi-Fi configuration, delegated scopes, organization-owned profile controls, and security logging. These require additional provisioning, API-level checks, and testing against real devices.

## Build

Open the project in Android Studio, or run:

```sh
gradle assembleDebug
```

The debug APK is written to:

```
app/build/outputs/apk/debug/app-debug.apk
```

## GitHub Actions

The Android debug build workflow is manual-only (workflow_dispatch). Run it from the Actions tab; the APK is uploaded as a workflow artifact.
