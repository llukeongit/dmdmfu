> [!CAUTION]
> **ANDROID WILL BECOME A LOCKED DOWN PLATFORM IN 2027**[Learn more and take action at keepandroidopen.org](https://keepandroidopen.org).

# DMDMFU
**Derestriction Mobile Device Management For Users**

DMDMFU is an open-source Android Device Policy Controller (DPC) prototype. Its goal is to give device owners clear, user-controlled access to Android Enterprise management features and practical package-management tools.

## Current implementation

- Java Android application with no third-party runtime dependencies.
- **Packages tab:** combines all installed packages and Google/GMS components in one searchable list, with All/GMS/System/User filters. Google packages are clearly tagged. Each package has a three-dot menu with Open app, App details, Copy package ID, and policy-backed Hide/Unhide where permitted.
- **Installer tab:** picks an APK through Android's Storage Access Framework and hands it to Android's trusted package installer for user confirmation.
- **Enterprise tab:** reports enrollment and exposes device-owner controls for screen-capture restriction, status-bar restriction, keyguard restriction, and automatic-time policy on supported Android versions.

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
