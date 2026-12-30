# Dejima

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="brand/lockup/lockup-on-dark.png">
  <img src="brand/lockup/lockup-on-light.png" alt="Dejima" width="360">
</picture>

**One bridge, two worlds**

[繁體中文](README.md) | **English** | [简体中文](README.zh-CN.md)

Dejima makes Android phones from mainland China suitable as a main phone abroad. Typical problems of these systems include delayed or missing notifications, incomplete Google features, and a power button that only starts the brand’s own assistant. Dejima checks for these limits and offers a solution for each of them.

Every change is listed before it is made, and the original value is kept so that it can be undone.

> **This is a test version (0.x).** Back up important data first, and read the [test status](docs/en/systems.md#test-status) and the [known limits](#known-limits).

## Documentation

| Document | Contents |
|---|---|
| [Feature comparison](docs/en/features.md) | How each feature works with Shizuku, root and LSPosed, how these differ, and the test results |
| [System-specific methods](docs/en/systems.md) | Special handling of HyperOS, MagicOS, ColorOS and others, manual steps and test status |
| [CONTRIBUTING](CONTRIBUTING.md) | Project structure, adding a phone, and rules for contributions |

## Modes

One APK offers two modes. You can switch between them at any time:

| | Shizuku | Root |
|---|---|---|
| Requires | [Shizuku](https://shizuku.rikka.app/) | Magisk, KernelSU or APatch; some features need LSPosed (API 101 or later) |
| Covers | Background activity and notifications, assistant, Circle to Search, passkeys and most tools | Everything in Shizuku mode, plus removing the mainland marker, starting Shizuku automatically and more |
| After a restart | Start Shizuku again to resume background features | Resumes automatically |

Without either, Dejima can still show which limits apply to the phone.

**Requirements**: Android 10 or later. The app is available in English, Traditional Chinese and Simplified Chinese, with five themes (Ocean, Minimal, Geek, Geek Glass and Morandi), each in light and dark.

## Getting started

1. Download `Dejima-<version>.apk` from [Releases](https://github.com/kizaki-R/Dejima/releases) and install it.
2. Open Dejima and follow the guide to choose a mode and complete the preparation. HyperOS and ColorOS need one additional developer option; see [System-specific methods](docs/en/systems.md).
3. On the “Check-up” tab, make sure that the brand and system were recognised correctly.
4. Apply one feature at a time, and continue once it works as expected.

Some features require these apps:

| Feature | Required app |
|---|---|
| Assistant, power button, Circle to Search | [Google](https://play.google.com/store/apps/details?id=com.google.android.googlequicksearchbox) |
| Using Gemini | [Gemini](https://play.google.com/store/apps/details?id=com.google.android.apps.bard) |
| Google text-to-speech | [Speech Recognition & Synthesis](https://play.google.com/store/apps/details?id=com.google.android.tts) |

**Before uninstalling, select “Undo everything” in the settings.** The original values are stored in Dejima and cannot be restored automatically once it is gone.

## Features

✓ available, △ only on some systems or in part, ✕ not available. For test results and differences between systems, see the [feature comparison](docs/en/features.md).

| Feature | Shizuku | Root | With LSPosed |
|---|:-:|:-:|---|
| **Notifications** | | | |
| Keep Google services running | ✓ | ✓ | |
| Show the notification connection and reconnect it | ✓ | ✓ | |
| Allow selected apps to run in the background | ✓ | ✓ | |
| Start stopped apps when a notification arrives | ✓ | ✓ | Independent of the system’s autostart list |
| Protect the Google connection | △ HyperOS | △ HyperOS | Also on MagicOS and ColorOS |
| Keep Wi-Fi connected overnight | ✓ | ✓ | |
| Check the notification connection regularly | ✓ | ✓ | |
| **Google** | | | |
| Google services and their system exemptions | △ check only | ✓ | |
| Remove the mainland marker | ✕ | ✓ | No root module needed |
| Set Google as the assistant | ✓ | ✓ | YOYO can stay on MagicOS |
| Hold the power button for the assistant | ✓ | ✓ | Breeno no longer appears briefly on ColorOS |
| Circle to Search | ✓ | ✓ | |
| Hold the navigation bar for Circle to Search | ✓ | ✓ | Adjusts the system interface directly on MagicOS |
| Replace the built-in assistant | ✓ | ✓ | |
| Disable the built-in assistant | △ except HyperOS | ✓ | |
| Use Google text-to-speech | ✓ | ✓ | |
| Use Google passkeys (mainland HyperOS) | ✓ | ✓ | Signs in with Google’s window |
| **System** | | | |
| Start Shizuku automatically | ✕ | ✓ | |
| Hide developer options | ✓ | ✓ | Affects the selected apps only |
| Hide accessibility services | ✓ | ✓ | Affects the selected apps only |
| Disable preinstalled apps | ✓ | ✓ | |
| **Tools** | | | |
| Hide developer notices | ✓ | ✓ | |
| Private DNS, time server, internet check | ✓ | ✓ | |
| Use Gboard, hide keyboards, language per app | ✓ | ✓ | |
| Temporary tablet layout | ✓ | ✓ | |
| Install an APK | ✓ | ✓ | |

The app shows for each feature how well it is supported on the current system: “Tested on this system”, “Standard Android feature”, “May work, not tested here” or “Not available here”.

## Known limits

- “Applied by Dejima” may be shown even if a setting was written but has no effect. Please go by the actual result.
- In Shizuku mode, keep “USB debugging” on. Otherwise background features may stop when the phone leaves the current Wi-Fi network.
- Shizuku usually requires developer options, and some apps may refuse to run while they are on.
- Some mainland systems have a fixed address for the internet check or the time server, which cannot be changed.
- “App launch” on MagicOS, and “Auto launch” and “Allow full background activity” on ColorOS, must be set manually.
- Changing the power button option in XiaoAi’s settings overwrites “Hold the power button for the assistant”.
- Holding the navigation bar has no effect on the mainland OPPO Pad Mini (ColorOS 17). The cause is still under investigation.

## Safety

- The original value is saved before a change, and the result is read back afterwards.
- If you have changed a setting yourself in the meantime, Dejima asks before undoing it.
- The root module does not modify system files. It overlays processed copies during startup, and only if they match the installed system.
- The root module and the LSPosed features turn themselves off after failed starts.
- To turn off all LSPosed features manually, run `su -c 'setprop persist.dejima.off 1'` and restart.

Modifying the system always carries risk. Before using Root mode, make sure you know how to start the phone with modules disabled.

## Reporting a problem

1. Open Dejima, reproduce the problem and wait 3 seconds.
2. Create a report under “Report a problem” in the settings. No computer is required.
3. Attach the report to an [issue](https://github.com/kizaki-R/Dejima/issues).

Accounts, numbers, IP addresses and the selected apps are removed from the report. Please review it before sending.

## Privacy

Dejima does not collect any data. It connects to GitHub only when you select “Check for updates”, to look up the latest version. A problem report is a text file that you save, review and share yourself.

## Build

JDK 21 and the Android SDK are required.

```sh
./gradlew :app:assembleDebug
./gradlew test testDebugUnitTest :app:lintDebug :app:verifyXposedApkDebug
```

A release build is unsigned unless these environment variables are set: `DEJIMA_KEYSTORE_PATH`, `DEJIMA_KEYSTORE_PASSWORD`, `DEJIMA_KEY_ALIAS`, `DEJIMA_KEY_PASSWORD`.

## License

[GPL-3.0](LICENSE). Dejima builds on the findings of many projects, listed in [NOTICE](NOTICE). It is not affiliated with Google or any phone manufacturer.
