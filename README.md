<p align="center">
  <img src="docs/banner.png" alt="Saila">
</p>

<h1 align="center">Saila</h1>

<p align="center">
  A simple VPN client for Android and Windows that keeps you connected.<br>
  <a href="README.fa.md">فارسی</a> · <a href="https://plus98ir.github.io/Saila/">Website</a> · <a href="https://corenetbase.com/Saila/">Android</a> · <a href="https://corenetbase.com/Saila/dl/Saila-windows-64.zip">Windows</a>
</p>

---

Saila is an Xray-based VPN client for Android. Add your subscription link once; Saila picks a working server, switches by itself when one stops working, and stays out of your way.

<p align="center">
  <img src="docs/screenshots/theme-glass.png" width="190" alt="Glassy Orange">
  <img src="docs/screenshots/theme-nexus.png" width="190" alt="Glassy Red">
  <img src="docs/screenshots/theme-black.png" width="190" alt="Black Turquoise">
  <img src="docs/screenshots/theme-white.png" width="190" alt="Glassy Blue">
</p>
<p align="center">
  <img src="docs/screenshots/windows-glass.png" width="200" alt="Windows Glassy Orange">
  <img src="docs/screenshots/windows-nexus.png" width="200" alt="Windows Glassy Red">
  <img src="docs/screenshots/windows-black.png" width="200" alt="Windows Black Turquoise">
  <img src="docs/screenshots/windows-white.png" width="200" alt="Windows Glassy Blue">
</p>

## Features

- **One big connect button**, connection timer, live upload/download and this session's traffic.
- **Auto-switch**: checks the connection every 10 seconds; if it drops, moves to a reserve server (automatic lowest ping, or one you choose).
- **Subscription info**: remaining traffic and days, read from your panel.
- **Country flags** for servers: from the name, or looked up from the server address.
- **Iranian apps direct**: banks, Divar, Snapp and other Iranian apps are detected and bypass the VPN.
- **MASQUE and XDRIVE** configs from 3X-UI panels are imported from the panel's JSON subscription automatically.
- **Looks**: Glass, Nexus, Black and White, with seven accent colors. Persian and English.
- **Kill switch** shortcut, configurable subscription User-Agent, update notice inside the app.
- Everything technical (routing, DNS, core settings) stays available under *Advanced*.

## Download

Get the latest APK from [Releases](https://github.com/Plus98ir/Saila/releases/latest):

| File | For |
|---|---|
| `Saila_<version>_arm64-v8a.apk` | Most phones from the last ~8 years |
| `Saila_<version>_armeabi-v7a.apk` | Older 32-bit phones |
| `Saila_<version>_universal.apk` | Not sure? This one installs everywhere (bigger) |
| `Saila_<version>_x86_64.apk` / `x86` | Emulators and Intel/AMD tablets |

The app finds new releases by itself and offers the right file for your phone.

> **Why does Google offer to scan the app?** This app isn't installed from Google Play, so Google doesn't know it yet and offers to check it before install. This happens with every app published outside Play. It's your choice: if you tap **Scan app**, Google checks the file itself and shows you the result. The app's code is open in this repository for anyone to read.

**Windows 10/11:** download [`Saila-windows-64.zip`](https://corenetbase.com/Saila/dl/Saila-windows-64.zip), unzip it anywhere and run `Saila.exe`. It updates itself from the same releases.

## Build

Requirements: JDK 21, Android SDK (compile SDK 37), `libv2ray.aar` from [AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite/releases) and the `hev-socks5-tunnel` libraries in `V2rayNG/app/libs`.

```sh
cd V2rayNG
./gradlew assemblePlaystoreRelease -Pandroid.injected.build.abi=arm64-v8a
```

Release signing reads `keystore.properties` (path in `SAILA_KEYSTORE_PROPERTIES`); without it the build is unsigned.

## Credits and license

Saila is based on [v2rayNG](https://github.com/2dust/v2rayNG) by 2dust and uses [Xray-core](https://github.com/XTLS/Xray-core). Many thanks to both projects.

Licensed under the [GNU General Public License v3.0](LICENSE), like v2rayNG.
