# Dejima

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="brand/lockup/lockup-on-dark.png">
  <img src="brand/lockup/lockup-on-light.png" alt="Dejima" width="360">
</picture>

**One bridge, two worlds**

[繁體中文](README.md) | **English** | [简体中文](README.zh-CN.md)

Phones sold in mainland China have good hardware, but take one abroad and the system gets in the way. Notifications arrive late or not at all, Google features are missing, and the power key only opens the brand's own assistant. Dejima finds these limits and lets you remove them one by one. It shows every change before making it, and can undo it.

> **This is a test version (0.x).** Make a backup first, and read [State of testing](#state-of-testing) and [Known limits](#known-limits).

One APK has two modes. You can switch at any time:

| Mode | Needs | What it covers |
|---|---|---|
| Shizuku | [Shizuku](https://shizuku.rikka.app/), no root | Background limits, default assistant, private DNS, connection check, preinstalled apps and most tools |
| Root | Root (Magisk, KernelSU, APatch) and LSPosed (API 101 or newer) | All of Shizuku mode, plus changes made while the phone starts and changes inside the system itself |

Without either, Dejima still shows what is limited on this phone.

Requires Android 10 or newer. The app speaks English, Traditional Chinese and Simplified Chinese, and comes in four looks, each light and dark: Ocean (the default), Minimal, Geek and Morandi. The bending glass of Ocean needs Android 13.

## Getting started

1. Download `Dejima-<version>.apk` from [Releases](https://github.com/kizaki-R/Dejima/releases) and install it.
2. Open Dejima and let the guide take you through choosing a mode and setting it up.
3. Look at the check-up page first, to see whether the brand and system were recognised correctly.
4. Apply one feature at a time, and go on once it works.

The assistant, the power key and Circle to Search need the [Google](https://play.google.com/store/apps/details?id=com.google.android.googlequicksearchbox) app, and text to speech needs Google’s [Speech Recognition & Synthesis](https://play.google.com/store/apps/details?id=com.google.android.tts). For Gemini, install [Gemini](https://play.google.com/store/apps/details?id=com.google.android.apps.bard) as well.

ColorOS and its relatives may say that the developer is not verified when you install Dejima. Use the “continue” link inside that text, not the “install” button beside a recommended app.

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
| Remove the mainland marker that Google apps look for, which brings back features such as Quick Share | | ✓ | ✓ |
| Google as the assistant | ✓ | ✓ | ✓ |
| Hold the power key for the assistant | ✓ | ✓ | ✓ |
| Circle to Search | ✓ | ✓ | |
| Hold the navigation bar for Circle to Search (HONOR, Xiaomi, ColorOS) | ✓ | ✓ | ✓² |
| Open Gemini, ChatGPT or another assistant when the brand's own is called | ✓ | ✓ | |
| Switch off the brand's own assistant (XiaoAi, Breeno, YOYO and others) | ✓⁵ | ✓ | |
| Google text to speech | ✓ | ✓ | |
| Google's window for picking passkeys (Xiaomi) | | | ✓ |
| Switch off preinstalled apps | ✓³ | ✓ | |
| Start Shizuku after every restart | | ✓ | |
| Hide developer options or accessibility services from chosen apps | ✓⁴ | ✓⁴ | ✓ |
| Hide the permanent USB debugging and developer options notices | ✓ | ✓ | |
| Private DNS, connection check, time server, keyboards, language per app, tablet view | ✓ | ✓ | |
| Install an APK without the brand's installer | ✓ | ✓ | |

¹ Xiaomi HyperOS only.<br>
² HONOR only.<br>
³ HyperOS 4 refuses to disable preinstalled apps through Shizuku, so they are frozen instead.<br>
⁴ Without LSPosed they are switched off for the whole phone while such an app is in use, and come back once the screen is off.<br>
⁵ Xiaomi phones need the Root mode. In Shizuku mode, only a realme GT7 Pro user has reported it working so far; HONOR and other brands are untested.

Each feature is marked “Tested on this system”, “Standard Android feature”, “May work, not tested here” or “Not available here”.

## State of testing

**Both the Shizuku and the Root mode were tested on these four mainland phones:**

| Phone | System |
|---|---|
| HONOR WIN RT2 | MagicOS 11 (Android 17) |
| REDMI K90 Ultra | HyperOS 4 (Android 17) |
| realme GT6 | realme UI 7.0 (ColorOS family, Android 16) |
| OnePlus Ace 5 Ultra | ColorOS 16 (Android 16) |

Google as the assistant, holding the power key or the navigation bar, and hiding developer options and developer notices worked on all four. Removing the mainland marker was confirmed on all four, and Quick Share came back on the OnePlus and realme phones; sending a file has not been tested yet. Letting notifications start apps was confirmed on the HONOR, REDMI and realme phones. Letting chosen apps run in the background and replacing the brand's assistant were only seen to work on the REDMI phone. Switching off the brand's assistant was confirmed in Root mode on the HONOR, REDMI and realme phones. With Google's passkey window, signing in to Discord on the REDMI phone no longer closes at once, and the saved passkey is found.

The HONOR, REDMI and realme phones used to turn Wi-Fi off at night. With “Stay online overnight” each stayed connected for 11 hours, in one night of testing. The OnePlus phone did not turn it off to begin with.

“Check the notification connection more often” runs on all four and costs about 0 to 4 mA on average, measured once each. We saw one check bring a broken connection back at once and another one not help, so the app still marks it “May work”.

Most of these tests used development builds, and the release is built from the same code. Root mode was tested again with a release on the realme GT6, but not yet in full on the other three.

**Reported by users in Shizuku mode:**

| Phone | System | Reported to work |
|---|---|---|
| OPPO Find X6 Pro | ColorOS 17 (Android 17) | Assistant, power key, Circle to Search with the home button, hiding accessibility services |
| HONOR WIN | MagicOS 11 (Android 17) | Circle to Search with the home button |
| realme GT5 | realme UI 4.0 (Android 13) | Assistant, power key, Circle to Search with the navigation bar and the home button |
| realme GT7 Pro | realme UI 6.0 (Android 15) | Assistant, switching Breeno off, Circle to Search with the navigation bar |

**vivo OriginOS, international systems and all other phones have not been tested.** What Dejima does there comes from the work of others. If you try it, please tell us how it went.

| System | Recognised | Brand specific changes |
|---|:-:|---|
| Xiaomi HyperOS | ✓ | Autostart, protection from freezing, delivery of notifications, Wi-Fi overnight, power key, navigation bar, passkeys |
| OPPO, OnePlus, realme (ColorOS and relatives) | ✓ | Protection from freezing, delivery of notifications, Wi-Fi overnight, power key, navigation bar |
| HONOR MagicOS | ✓ | Protection from freezing, delivery of notifications, Wi-Fi overnight, assistant, power key, navigation bar |
| vivo OriginOS | ✓ | Power key (not tested) |
| Others | | Standard Android features only |

## Known limits

- On the mainland OPPO Pad Mini (ColorOS 17), holding the navigation bar did nothing. We do not know why yet.
- Changing the power key switch in the settings of XiaoAi overrides the power key feature of Dejima. Apply that feature again if this happens.
- A feature whose settings were written but have no effect may still say “Applied by Dejima”. Go by what the phone really does.
- HONOR's system may stop apps that notifications wake often. Set important apps to manual in its app launch settings and allow all three items.
- Some mainland systems have the address for the connection check or the time server built in. Those cannot be changed.
- In Shizuku mode, start Shizuku again after a restart. Background features wait for it.
- In Shizuku mode, leave “USB debugging” on. With only wireless debugging, Shizuku stops once you turn that off or leave the Wi-Fi, and so do background features such as Circle to Search.
- Shizuku usually needs developer options on, and some banking apps refuse to work then.

## Safety

- The original value is stored on disk before anything is changed, and the result is read back afterwards.
- Undo leaves a value alone if you have changed it yourself in the meantime, and asks.
- The root module never edits a system file. It places filtered copies over them during the start, and only as long as they match the installed system.
- After failed starts the root module and the LSPosed part switch themselves off.
- To keep all hooks off by hand, run `su -c 'setprop persist.dejima.off 1'` and restart.
- After a soft restart (only Android restarts, not the phone), start Shizuku again. The old server is still there, but no app can reach it. The root module does this for you if you switched it on.

Changing the system always carries some risk. Before you use Root mode, make sure you know how to start your phone without modules.

## Report a problem

1. Open Dejima, make the problem happen once more and wait 3 seconds.
2. Create a report under Settings → Report a problem. No computer is needed.
3. Attach it to an [issue](https://github.com/kizaki-R/Dejima/issues).

Accounts, numbers, IP addresses and the apps you picked are removed first, but please read it yourself before you send it.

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
