## IMPORTANT: How to install v0.2.15

- From v0.2.13: use Save APK and open the file in Downloads, or use MG4 Install. Do not use Update now.
- From earlier versions: use MG4 Install or manually download the signed APK from GitHub in a browser and open it.

Install over the existing app. Do not uninstall first. The new updater only takes effect after v0.2.15 is installed.

## What's new since v0.2.13

- Future updates request internal storage explicitly on MG head units. On Android 9, if the install session cannot start or be submitted, the app can retry through Android's package manager.
- If direct installation cannot start, open Android's installer where available or save the verified APK to Downloads without downloading it again.
- Diagnostics shows the last installation failure and the step that failed, even when logging is off.

Android 9 emulator tests passed for normal installation and recovery through Android's installer. The emulator blocked the command-line retry. The new update flow still needs confirmation on an MG head unit.
