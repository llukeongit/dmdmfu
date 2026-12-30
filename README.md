> [!CAUTION]
> **Keep Android Open** — [Learn more and take action at keepandroidopen.org](https://keepandroidopen.org).

# DMDMFU
**Derestriction Mobile Device Management For Users**

DMDMFU is an open-source Android Device Policy Controller (DPC) prototype. Its goal is to give device owners clear, user-controlled access to Android Enterprise management features.

## Current implementation

- Java Android application with no third-party runtime dependencies.
- Lists installed Google packages on an enrolled device/profile.
- Hides and unhides selected packages through DevicePolicyManager.setApplicationHidden().
- Shows whether DMDMFU is enrolled as device owner or profile owner.
- Manually triggered GitHub Actions workflow builds a debug APK.

## Important Android limitations

**Hide is not uninstall.** Android's public DevicePolicyManager API can make an application unavailable while keeping its APK and data on the device. It does not generally remove a preinstalled system APK from the read-only system image.

**System-app installation is not provided by this prototype.** Android Enterprise APIs do not grant an ordinary DPC the ability to convert arbitrary downloaded APKs into privileged system apps. That normally requires an OEM/system-image integration or privileged/root-level modification.

**Enrollment is required.** Installing DMDMFU like a normal APK does not grant device-management privileges. The app must be provisioned as device owner, or as profile owner for a managed profile. Device-owner provisioning is intended for a device being set up/managed by its owner and can require a factory-reset setup flow. A profile owner only manages its managed profile, not the personal side of the device.

Hiding Google Play services or other core packages can break app installation, notifications, location, sign-in, or other dependent functionality. Review each package before changing it.

## Android compatibility

- App install minimum: **API 19 / Android 4.4**.
- Google-app hide/unhide management: **API 21 / Android 5.0 and newer**, because that is when the method became available.
- Current microG GmsCore source sets androidMinSdk = 19; actual microG functionality still depends on ROM support, including signature spoofing. See the [microG system requirements](https://github.com/microg/GmsCore/wiki).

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
