# Dejima

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="brand/lockup/lockup-on-dark.png">
  <img src="brand/lockup/lockup-on-light.png" alt="Dejima" width="360">
</picture>

**One bridge, two worlds**

[繁體中文](README.md) | **English** | [简体中文](README.zh-CN.md)

Phones sold in mainland China have good hardware, but their systems get in the way elsewhere: notifications arrive late or not at all, Google features are missing, and the power key only opens the brand's own assistant. Dejima finds these limits and removes them one by one. Every change is shown before it is made and can be undone.

> **This is a test version (0.x).** Read [State of testing](#state-of-testing) and [Known limits](#known-limits) first, and have a backup.

One APK has two modes. You can switch at any time:

| Mode | Needs | What it covers |
|---|---|---|
| Shizuku | [Shizuku](https://shizuku.rikka.app/), no root | Background limits, default assistant, private DNS, connection check, preinstalled apps and most tools |
| Root | Root (Magisk, KernelSU, APatch) and LSPosed (API 101 or newer) | All of Shizuku mode, plus changes made while the phone starts and changes inside the system itself |

Without either, Dejima still shows what is limited on this phone.

Requires Android 10 or newer. The app speaks English, Traditional Chinese and Simplified Chinese, and comes in four looks, each light and dark: Ocean (the default), Minimal, Geek and Morandi. Ocean bends what is behind its glass from Android 13 on; older versions show the glass plain.

## Getting started

1. Download `Dejima-<version>.apk` from [Releases](https://github.com/kizaki-R/Dejima/releases) and install it.
2. Open Dejima and let the guide take you through choosing a mode and setting it up.
3. Look at the check-up page first, to see whether the brand and system were recognised correctly.
4. Apply one feature at a time, and go on once it works.

**Undo everything (in the settings) before you uninstall.** The original values are stored in the app and are lost with it.

With Shizuku, some brands need one more switch in the developer options:

| System | Switch |
|---|---|
| Xiaomi HyperOS | “USB debugging (Security settings)” |
| ColorOS | “Disable permission monitoring”. ColorOS 16 calls it “Disable system optimization”, last under “Apps”, and only shows it while the phone is set to English |

## Features

| | Shizuku | Root | LSPosed |
|---|:-:|:-:|:-:|
| Keep Google Play services running | ✓ | ✓ | |
| Show the notification connection and reconnect it | ✓ | ✓ | |
| Let chosen apps run in the background | ✓ | ✓ | |
| Let notifications start chosen apps | | | ✓ |
| Protect the Google connection from being frozen by the system | ✓¹ | ✓¹ | ✓ |
| Keep the system from turning Wi-Fi off overnight (HONOR, Xiaomi, ColorOS) | ✓ | ✓ | |
| Check the notification connection more often in standby | ✓ | ✓ | |
| Check the system exceptions of Google Play services, and add missing ones | check | ✓ | |
| Remove the mainland marker that Google apps look for | | ✓ | ✓ |
| Google as the assistant | ✓ | ✓ | ✓ |
| Hold the power key for the assistant | ✓ | ✓ | ✓ |
| Circle to Search | ✓ | ✓ | |
| Hold the navigation bar for Circle to Search (HONOR, Xiaomi, ColorOS) | ✓ | ✓ | ✓² |
| Open Gemini, ChatGPT or another assistant when the brand's own is called | ✓ | ✓ | |
| Google text to speech | ✓ | ✓ | |
| Switch off preinstalled apps | ✓³ | ✓ | |
| Start Shizuku after every restart | | ✓ | |
| Hide developer options or accessibility services from chosen apps | ✓⁴ | ✓⁴ | ✓ |
| Hide the permanent USB debugging and developer options notices | ✓ | ✓ | |
| Private DNS, connection check, time server, keyboards, language per app, tablet view | ✓ | ✓ | |
| Install an APK without the brand's installer | ✓ | ✓ | |

¹ Xiaomi HyperOS only.<br>
² HONOR only.<br>
³ HyperOS 4 refuses to disable preinstalled apps through Shizuku, so they are frozen instead.<br>
⁴ Without LSPosed they are switched off for the whole phone while such an app is in use, and come back once the screen is off.

Each feature is marked “Tested on this system”, “Standard Android feature”, “May work, not tested here” or “Not available here”.

## State of testing

Both the Shizuku and the Root mode were tried on these mainland phones:

| Phone | System |
|---|---|
| HONOR WIN RT2 | MagicOS 11 (Android 17) |
| REDMI K90 Ultra | HyperOS 4 (Android 17) |
| realme GT6 | realme UI 7.0 (ColorOS family, Android 16) |
| OnePlus Ace 5 Ultra | ColorOS 16 (Android 16) |

- **Seen to work on all four**: Google as the assistant, holding the power key or the navigation bar, hiding developer options and developer notices.
- **Staying online overnight**: the HONOR, REDMI and realme phones used to turn Wi-Fi off at night. With the change they stayed connected for 11 hours, in one night each. The OnePlus phone did not turn it off to begin with.
- **Removing the mainland marker, and notifications starting apps**: confirmed on the HONOR, REDMI and realme phones.
- **Checking the connection in standby**: the checks run on all four and cost about 0 to 4 mA on average (measured once each). One check was seen to bring a broken connection back at once, another one did not help, so this is still marked “May work”.
- **Letting chosen apps run in the background, and replacing the brand's assistant**: the effect was only confirmed on the REDMI phone.
- **Root mode**: all of this was tested with development builds. The signed release has not been confirmed on a rooted phone yet.

**vivo OriginOS, international systems and all other phones have not been tested.** What Dejima does there comes from reading the work of others. Reports are very welcome.

| System | Recognised | Brand specific changes |
|---|:-:|---|
| Xiaomi HyperOS | ✓ | Autostart, protection from freezing, delivery of notifications, Wi-Fi overnight, power key, navigation bar |
| OPPO, OnePlus, realme (ColorOS and relatives) | ✓ | Protection from freezing, delivery of notifications, Wi-Fi overnight, power key, navigation bar |
| HONOR MagicOS | ✓ | Protection from freezing, delivery of notifications, Wi-Fi overnight, assistant, power key, navigation bar |
| vivo OriginOS | ✓ | Power key (not tested) |
| Others | | Standard Android features only |

## Known limits

- **Tablets**: holding the navigation bar did nothing on an OPPO tablet with ColorOS 17. The cause is not known yet.
- **What the app shows**: a feature whose settings were written but have no effect may still say “Applied by Dejima”. Go by what the phone really does.
- **HONOR**: the system may stop apps that notifications wake often. Set important apps to manual in the system's own app launch settings and allow all three items.
- **Connection check and time server**: some mainland systems have their addresses built in, and then they cannot be changed.
- **Shizuku mode**: after a restart, start Shizuku again. Background features wait for it.
- **Developer options**: Shizuku usually needs them on, and some banking apps refuse to work then.

## Safety

- The original value is stored on disk before anything is changed, and the result is read back afterwards.
- Undo leaves a value alone if you have changed it yourself in the meantime, and asks.
- The root module never edits a system file. It places filtered copies over them during the start, and only as long as they match the installed system.
- After failed starts the root module and the LSPosed part switch themselves off.
- To keep all hooks off by hand, run `su -c 'setprop persist.dejima.off 1'` and restart.
- After a soft restart (only Android restarts, not the phone), start Shizuku again. The old server is still there, but no app can reach it. The root module does this for you if you switched it on.

Changing the system always carries some risk. Have a backup, and know how to start your phone without modules.

## Report a problem

1. Open Dejima, make the problem happen once more and wait 3 seconds.
2. Create a report under Settings → Report a problem. No computer is needed.
3. Read it, then attach it to an [issue](https://github.com/kizaki-R/Dejima/issues).

Accounts, numbers, IP addresses and the apps you picked are removed first, but please check before you send it.

## Privacy

Dejima collects nothing and only goes online when you press “Check for updates”. It then asks GitHub for the latest version. A problem report is a text file that you save, read and share yourself.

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
