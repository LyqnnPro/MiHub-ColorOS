<div align="center">

<img src="docs/img/banner.webp" width="720" alt="MiHub: animated folds of violet and orange behind the name">

**Watches, bands, earbuds, cameras and routers of other makers, native in ColorOS *My Devices* and Quick Settings.**

[![Download](https://img.shields.io/github/v/release/LyqnnPro/MiHub-ColorOS?include_prereleases&filter=v*&label=download&color=6b4be0)](https://github.com/LyqnnPro/MiHub-ColorOS/releases)
![ColorOS](https://img.shields.io/badge/ColorOS-16%20%7C%2017-1ba784)
![Android](https://img.shields.io/badge/Android-15%2B-3ddc84)
[![Licence](https://img.shields.io/badge/licence-free%20for%20private%20use-e37bb0)](#licence)

[Install](#install) · [What works](docs/DEVICES.md) · [Undo](#undo) · [Report a problem](https://github.com/LyqnnPro/MiHub-ColorOS/issues/new/choose)

</div>

## What it does
OPPO, OnePlus and realme phones show their own accessories beautifully, and everything else as a plain Bluetooth line. MiHub closes that gap.

- **A real card** in *My Devices* and Quick Settings, with name, picture, battery and live state
- **A tap opens the right page:** the ColorOS headphone page, or the app of the maker
- **Home screen widgets:** ColorOS's own device widgets show your accessories too
- **Steps of your watch** on the ColorOS step card 🧪, if it counted more than the phone. Only if you switch it on
- **Your look:** choose the icon, its colour and the picture, also your own photo or video
- **Works without root** in a basic mode, and unlocks everything with it
- **Made to be safe:** no system file is changed, and your pairings are protected

## How it looks
<div align="center">

<img src="docs/img/main.webp" height="540" alt="MiHub's main page with a connected Xiaomi watch and its battery"> <img src="docs/img/my-devices.webp" height="540" alt="ColorOS's My Devices with two AirPods Max, a Xiaomi watch and a Xiaomi router">

*MiHub · ColorOS's own My Devices, with your accessories and their real pictures*

<img src="docs/img/widgets.webp" width="560" alt="Home screen widgets: large AirPods Max, a Xiaomi watch, and a wide one with noise cancellation, off and transparency">

*Home screen widgets: a large picture of your headphones, or a wide one with noise control*

<img src="docs/img/airpods.webp" height="440" alt="The page of AirPods Max"> <img src="docs/img/colors.webp" height="440" alt="Five colors of AirPods Max to choose from"> <img src="docs/img/icons.webp" height="440" alt="Icons for Quick Settings">

*Real pictures of your headphones · every color they were sold in · your icon for Quick Settings*

<img src="docs/img/setup.webp" height="440" alt="Setup: every step checks itself"> <img src="docs/img/more.webp" height="440" alt="Steps of watch and phone together"> <img src="docs/img/credits.webp" height="440" alt="Credits: the people and the projects that helped">

*A setup that checks itself · steps of watch and phone together · everyone who helped*

<img src="docs/img/widget.webp" width="560" alt="ColorOS's Device overview widget with a Xiaomi watch and AirPods Max">

*ColorOS's own widget, with the right icon and battery*
</div>

## MiHub Recorder
You own an accessory MiHub does not know yet? This small second app shows us how to support it. It works on **any phone with Android 12 or newer, without root**, and takes about three minutes.

<div align="center">

<img src="docs/img/recorder.webp" height="440" alt="Start page: Start scan, and what the app cannot do"> <img src="docs/img/recorder-prepare.webp" height="440" alt="Model of the accessory and two things to do first"> <img src="docs/img/recorder-report.webp" height="440" alt="The whole report, to read before sharing it">

*Scan · prepare and follow the steps · read the report, then share it yourself*
</div>

- **No internet access:** the app cannot send anything. You read the report first and decide
- **Only Bluetooth:** no microphone, messages, contacts, photos or location
- **Changes nothing** on your accessory, and hides addresses, names and serial numbers. The only name in the report is the one you write yourself, for the Credits page

[Download](https://github.com/LyqnnPro/MiHub-ColorOS/releases?q=recorder) · [How to use it](docs/TESTERS.md#mihub-recorder-you-own-something-mihub-does-not-know-yet)

## What works
| | Card in My Devices | Battery | Extra |
|---|---|---|---|
| **Xiaomi** watches, cameras, routers | ✅ | ✅ | official picture, opens the Xiaomi app |
| **AirPods Max** | ✅ | ✅ | noise control, wear detection, colours |
| **Xiaomi** bands, earbuds, speakers | 🧪 | 🧪 | |
| **Samsung** Galaxy Buds | by ColorOS | 🧪 left, right, case | |
| **Huawei, Honor** earbuds | by ColorOS | 🧪 left, right, case | |
| **Other watches and bands** (Samsung, Huawei, Garmin …) | 🧪 | if reported | opens the app of the maker |

✅ seen working on a phone · 🧪 built, waiting for someone who owns it. The full list with details is in [docs/DEVICES.md](docs/DEVICES.md).

**You own something with 🧪?** Your [device report](https://github.com/LyqnnPro/MiHub-ColorOS/issues/new?template=device.yml) turns it into a ✅.

**Your accessory is not in the list?** Use [MiHub Recorder](#mihub-recorder).

## Install
| App | For whom | Download |
|---|---|---|
| **MiHub** | everyone with ColorOS | [newest version](https://github.com/LyqnnPro/MiHub-ColorOS/releases/latest) |
| **MiHub Recorder** | testers, any phone with Android 12 or newer | [all versions](https://github.com/LyqnnPro/MiHub-ColorOS/releases?q=recorder) |

**Without root:** install the file that ends in `-app.apk`, open MiHub, tap *Allow*. Done.

**Full version in one step:** your phone needs root ([KernelSU](https://kernelsu.org/guide/installation.html), [KernelSU Next](https://github.com/KernelSU-Next/KernelSU-Next), [Magisk](https://github.com/topjohnwu/Magisk) or [APatch](https://github.com/bmax121/APatch)).

1. Download the file that ends in `-module.zip` from the [newest version](https://github.com/LyqnnPro/MiHub-ColorOS/releases/latest) and install it as a module in your root app
2. Restart the phone and unlock it. If a notification asks for a second restart, do that too. Then open MiHub

The zip brings the MiHub app and switches it on. If Vector or Zygisk Next is missing, it downloads the original from its own page. New versions appear in your root app. Vector and Zygisk still run on the phone, so apps that refuse them still refuse.

The zip also switches off the warning that ColorOS shows at high headphone volume. Loud sound for a long time can harm your hearing. The APK alone cannot do this.

<div align="center">

<img src="docs/img/module.webp" width="480" alt="MiHub in the module list of a root app, with the state MiHub is on">

*In your root app: the state of MiHub, and an update button when there is a new version*
</div>

**Full version by hand:** open *Setup* in MiHub. It shows what is missing and links to the official page of each part. You need, in this order:

1. **Root:** [KernelSU](https://kernelsu.org/guide/installation.html), [KernelSU Next](https://github.com/KernelSU-Next/KernelSU-Next), [Magisk](https://github.com/topjohnwu/Magisk) or [APatch](https://github.com/bmax121/APatch)
2. **Zygisk:** [Zygisk Next](https://github.com/Dr-TSNG/ZygiskNext/releases/latest), or the one built into Magisk. Vector cannot start without it. If it says that KernelSU is too old, take [version 1.5.3](https://github.com/Dr-TSNG/ZygiskNext/releases/tag/v1.5.3)
3. **Vector** 2.2 or newer: [releases](https://github.com/JingMatrix/Vector/releases/latest)
4. In Vector, open *Modules*, choose *MiHub*, switch it on, and restart the phone

> [!WARNING]
> Unlocking and rooting a phone can erase it and is your own responsibility. Make a backup first.

## Undo
Switch MiHub off in Vector, or uninstall it, and restart. *My Devices* is then as before. If you used your own icon colours, choose the default icon first.

Installed with the zip: remove the module in your root app and restart. The MiHub app goes with it. The volume warning comes back. Vector and Zygisk Next stay, because other modules may use them. Remove them there too if you do not need them.

## Privacy
No account, no ads, no statistics. MiHub goes online for two things only: when you open the colour page of an Apple device, it loads the pictures from Apple's website. And while MiHub is open, it asks GitHub at most twice a day whether there is a new version. A problem report is a text that you see and send yourself. It has no names, addresses or account data.

**Steps** are off until you agree. Then MiHub reads today's steps, distance and calories from Android's Health Connect when the ColorOS step card asks, and gives them only to that card. MiHub stores nothing and sends nothing.

## Safety
- MiHub runs only inside *My Devices*, Bluetooth, the Xiaomi apps and, for steps, the ColorOS Shelf, never inside the system interface.
- While it runs, *My Devices* cannot unpair anything by itself.
- After three crashes in an app it stops itself there for a day.
- The data line of earbuds is only read. If the maker's own app is installed, MiHub leaves the line to it.

## Build
JDK 21, Android SDK 37, Gradle 9.4.1. Put `sdk.dir` in `module/local.properties`, then in `module/`:

    gradle :app:testDebugUnitTest :app:assembleRelease

## Licence
© 2026 LyqnnPro. The source is open to read, but this is not open-source software.

| Allowed | Not allowed |
|---|---|
| Use it privately, for free | Sell it, or use it in a business |
| Read the code, build it for yourself | Upload it anywhere else, or pass on copies |
| Share the link to this page | Publish changed versions, or parts of it in other software |

The binding text is the [PolyForm Strict License 1.0.0](LICENSE.md). For anything else, [ask first](https://github.com/LyqnnPro/MiHub-ColorOS/issues). Versions up to 1.0.0-beta8 were given out under AGPL-3.0 and stay under it.

MiHub is an independent project. It is not made or approved by Xiaomi, OPPO, OnePlus, realme, Apple, Samsung, Huawei or Honor. All names and pictures belong to their owners. Thanks to everyone in [CREDITS.md](CREDITS.md).
