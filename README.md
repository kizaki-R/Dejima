# Dejima

**Device Experience, Just Improved for Mainland Android**

[繁體中文](README.zh-TW.md)

Phones sold in mainland China have good hardware, but their systems get in the way elsewhere: notifications arrive late or not at all, Google features are missing, and the power key only opens the brand's own assistant. Dejima finds these limits and removes them one by one. Every change is shown before it is made and can be undone.

One APK covers four levels of access. Use what your phone allows:

| Access | What it adds |
|---|---|
| None | A check-up of what is limited on this phone |
| [Shizuku](https://shizuku.rikka.app/) | Background limits, default assistant, private DNS, connection check, preinstalled apps and most tools |
| Root (Magisk, KernelSU, APatch) | All of the above without Shizuku, plus changes made while the phone starts |
| LSPosed (API 101 or newer) | Changes inside the system itself, on top of Shizuku or root |

Requires Android 10 or newer.

## Features

| | Shizuku | Root | LSPosed |
|---|:-:|:-:|:-:|
| Show the notification connection and reconnect it | ✓ | ✓ | |
| Keep Google Play services running | ✓ | ✓ | |
| Let chosen apps run in the background | ✓ | ✓ | |
| Let notifications start chosen apps | | | ✓ |
| Hold the notification connection while the phone sleeps | | | ✓ |
| Check the system exceptions of Google Play services, and add missing ones | check | ✓ | |
| Remove the mainland marker that Google apps look for | | ✓ | ✓ |
| Google as the assistant, also on the power key | ✓ | ✓ | ✓ |
| Circle to Search | ✓ | ✓ | |
| Hold the navigation bar for Circle to Search (HONOR) | ✓ | ✓ | ✓ |
| Open Gemini, ChatGPT or another assistant when the brand's own is called | ✓ | ✓ | |
| Google text to speech | ✓ | ✓ | |
| Switch off preinstalled apps | ✓ | ✓ | |
| Start Shizuku after every restart | | ✓ | |
| Hide developer options or accessibility services from chosen apps | ✓¹ | ✓¹ | ✓ |
| Private DNS, connection check, time server, keyboards, language per app, tablet view | ✓ | ✓ | |
| Install an APK without the brand's installer | ✓ | ✓ | |

¹ Without LSPosed they are switched off for the whole phone while such an app is in use, and come back once the screen is off.

Dejima shows on each card whether a feature uses standard Android, may work on your system, or is not supported.

## State of testing

This is an early version. The standard Android features and the root module were tested on the Android emulator (13 and 16). The LSPosed functions that do not depend on a brand were tested there too (Android 16, KernelSU, LSPosed 2.2.1). On a real phone, the parts that need Shizuku were tried on an HONOR WIN RT2 with MagicOS 11. **All other brand specific parts and everything that needs LSPosed have not been confirmed on real phones yet.** They come from reading the work of others and are marked “May work, not tested here” in the app. Reports are very welcome.

| System | Recognised | Brand specific changes |
|---|:-:|---|
| Xiaomi HyperOS | ✓ | Autostart, protection from freezing, delivery of notifications, power key |
| OPPO, OnePlus, realme (ColorOS and relatives) | ✓ | Protection from freezing, delivery of notifications, power key |
| vivo OriginOS | ✓ | Power key |
| HONOR MagicOS | ✓ | Protection from freezing, assistant, navigation bar |
| Others | | Standard Android features only |

## Safety

- The original value is stored on disk before anything is changed, and the result is read back afterwards.
- Undo leaves a value alone if you have changed it yourself in the meantime, and asks.
- The root module never edits a system file. It places filtered copies over them during the start, and only as long as they match the installed system.
- After failed starts the root module and the LSPosed part switch themselves off.
- Undo everything (About page) before you uninstall, because the original values are stored in the app.
- To keep all hooks off by hand, run `su -c 'setprop persist.dejima.off 1'` and restart.
- After a soft restart (only Android restarts, not the phone), start Shizuku again. The old server is still there, but no app can reach it. The root module does this for you if you switched it on.

Changing the system always carries some risk. Have a backup, and know how to start your phone without modules.

## Privacy

Dejima collects nothing and only goes online when you press "Check for updates". It then asks GitHub for the latest version. A problem report is a text file that you save, read and share yourself.

## Build

JDK 21 and the Android SDK are required.

```sh
./gradlew :app:assembleDebug
./gradlew test testDebugUnitTest :app:lintDebug :app:verifyXposedApkDebug
```

A release build is unsigned unless these environment variables are set: `DEJIMA_KEYSTORE_PATH`, `DEJIMA_KEYSTORE_PASSWORD`, `DEJIMA_KEY_ALIAS`, `DEJIMA_KEY_PASSWORD`.

See [CONTRIBUTING.md](CONTRIBUTING.md) for the structure and for adding your phone.

## License

[GPL-3.0](LICENSE). Dejima builds on the findings of many projects, listed in [NOTICE](NOTICE). It is not affiliated with Google or any phone maker.
