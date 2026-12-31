# Guide for testers

Install MiHub as described in the [README](../README.md#install). *Setup* in the app leads you through it, step by step.

ColorOS calls the developer unverified. Tap *continue installation*, tick the box, *Install anyway*, and confirm with your lock screen code.

## Which app of the maker
| You own | Install and sign in |
|---|---|
| Xiaomi watch or band | Mi Fitness |
| Xiaomi camera, router, smart home | Xiaomi Home |
| Router that is not in Xiaomi Home | Mi WiFi |
| Older Mi Band, scale | Zepp Life |
| Watch or band of another maker | the app of that maker |
| Earbuds, headphones, speaker | nothing, only pair them |

Allow *auto launch* for the Xiaomi apps: search for *Auto launch* in the ColorOS settings and switch them on there. Otherwise ColorOS puts them to sleep and MiHub has no live data.

## Please test
1. Does your accessory appear in My Devices and in Quick Settings, with the right name, picture and battery?
2. Does a tap open the right page?
3. Samsung, Huawei or Honor earbuds: open the device in MiHub. Do left, right and case match reality? Uninstall the maker's app for this test.
4. Change the icon, restart the phone. Is everything still there, and still paired?
5. Switch MiHub off in Vector and restart. Is ColorOS as before?

## Report
In MiHub: *Report a problem*, *Share*. Then open a [report](https://github.com/LyqnnPro/MiHub-ColorOS/issues/new/choose) and paste the text. It has no names, addresses or account data.

## MiHub Recorder: you own something MiHub does not know yet
A separate small app for any phone with Android 12 or newer. **No root, no Vector, no ColorOS needed.** It listens to your accessory for about three minutes, and we learn from that how to support it.

<img src="img/recorder.webp" height="440" alt="MiHub Recorder: Start scan, and what the app cannot do">

1. Install `MiHub-Recorder` from the [Releases](https://github.com/LyqnnPro/MiHub-ColorOS/releases) and connect your accessory.
2. Note the battery the maker's app shows, then force stop that app. Most accessories talk to one app only.
3. Open MiHub Recorder, tap *Start scan*, choose the accessory, tap *Start*, and follow the steps.
4. Read the report, write your name or a nickname for the Credits page of MiHub (your GitHub too, if you like), tap *Save and share*, and send the file to the person who gave you the app.

**Is it safe?** You can check it yourself in *App info, Permissions*:
- No internet access. The app cannot send anything, only you can share the report.
- No microphone, messages, calls, contacts, photos or location. Only Bluetooth.
- It changes no setting and no pairing, and stops listening as soon as you leave it.
- Addresses, names and serial numbers are taken out before anything is written down. Signals of accessories right next to the phone may be noted, without name or address.
- The only name in the report is the one you write yourself. A nickname is fine. It is shown to everyone on the Credits page.
- Uninstall it right after, if you like.

## If something goes wrong
- After three crashes MiHub stops itself in that app for a day.
- Undo: choose the default icon where you used *My color*, switch MiHub off in Vector, restart, uninstall.
- A game or banking app closes right after you open it: some apps refuse to run when they notice Vector or root. This is their choice, not a fault of MiHub. Switch Vector off in your root app and restart, then the app runs again. MiHub rests until you switch Vector on again.
- The zip says that a file could not be downloaded: put that file into *Download* yourself, from the page of its maker, and install the zip again. It checks that the file is the original.
- The phone does not start properly: use the safe mode of your root solution. It switches all modules off.
