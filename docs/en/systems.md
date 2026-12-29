# System-specific methods and test status

[← Back to the README](../../README.en.md) | [Feature comparison](features.md) | [繁體中文](../zh-TW/systems.md) | **English** | [简体中文](../zh-CN/systems.md)

Each brand modifies Android differently, so the same feature may require different methods. This page describes what is special about each system, which steps have to be completed manually, and what has been tested.

- [All systems](#all-systems)
- [Xiaomi HyperOS](#xiaomi-hyperos)
- [HONOR MagicOS](#honor-magicos)
- [ColorOS (OPPO, OnePlus, realme)](#coloros-oppo-oneplus-realme)
- [vivo OriginOS](#vivo-originos)
- [International and other systems](#international-and-other-systems)
- [Test status](#test-status)

## All systems

| Situation | Notes |
|---|---|
| Using Shizuku mode | Keep “USB debugging” on. With wireless debugging alone, Shizuku and all background features stop when it is turned off or the phone leaves the current Wi-Fi network |
| After a restart or soft restart | In Shizuku mode, start Shizuku again to resume background features. Root mode resumes automatically and can also [start Shizuku](features.md#start-shizuku-automatically) |
| After updating Dejima | Changes to LSPosed features take effect at the next restart. Wait about one minute after the update before restarting |
| Before uninstalling | Select “Undo everything” in the settings. The original values are stored in Dejima and cannot be restored automatically once it is gone |

## Xiaomi HyperOS

**Preparation**: turn on “USB debugging (Security settings)” in the developer options.

| Item | Behaviour of HyperOS | Method used by Dejima |
|---|---|---|
| Background activity | Apps are frozen a few seconds after they leave the screen, regardless of the standard battery exemption | Adds them to the system’s list of apps without background restrictions |
| Autostart | Without it, notifications cannot start an app in the background | Set by Dejima |
| Wi-Fi at night | “Overnight battery saver” turns Wi-Fi off | Turns the setting off |
| Power button | Uses Xiaomi’s own setting and ignores the Android standard | Writes Xiaomi’s setting |
| Navigation bar | Mainland versions lack the system service for Circle to Search | Reads the touch position and starts Circle to Search |
| Disabling XiaoAi or preinstalled apps | Not permitted for Shizuku | XiaoAi requires root; preinstalled apps are suspended in Shizuku mode |
| Passkeys | The sign-in window of mainland versions closes immediately | Registers a helper service, or uses Google’s window with LSPosed |
| Time server | Always `pool.ntp.org` | No change needed |
| Installing an APK | New apps must pass the system’s security check | Hands over to the system’s installer |

**Note**: changing the power button option in XiaoAi’s settings overwrites “Hold the power button for the assistant”. Apply the feature again in this case.

## HONOR MagicOS

| Item | Behaviour of MagicOS | Method used by Dejima |
|---|---|---|
| Assistant | YOYO reverts the assistant setting immediately | Shizuku and root disable YOYO; LSPosed prevents the change, so YOYO can stay |
| Wi-Fi at night | Wi-Fi disconnects unless “Stay connected while asleep” is on | Turns the setting on |
| Power button | Follows the Android standard | Writes the standard setting |
| Navigation bar | The built-in Circle to Search is disabled in mainland versions | Reads the system log with gesture navigation and the touch position with three buttons; LSPosed adjusts the system interface directly |
| Freezing and connection limits | Google Play services may be restricted in standby | Requires LSPosed |

**Manual step**: the system stops apps that notifications wake frequently. Set important apps to manual in “App launch” and allow all three items. Neither Shizuku nor root can do this for you.

## ColorOS (OPPO, OnePlus, realme)

**Preparation**

1. Turn on “Disable permission monitoring” in the developer options. ColorOS 16 calls it “Disable system optimization”. It is the last item under “Apps” and is only visible while the phone is set to English; the language can be changed back afterwards.
2. If the system reports an unverified developer when you install Dejima, select “continue” within the text rather than “install” next to a recommended app.

| Item | Behaviour of ColorOS | Method used by Dejima |
|---|---|---|
| Background activity | Ignores the standard battery exemption | Standard settings plus the manual step below |
| Assistant | May freeze the Google app, so the assistant does not respond | Wakes it before starting the assistant |
| Wi-Fi at night | “Sleep standby optimisation” turns Wi-Fi off | Turns the setting off |
| Power button | Always starts Breeno and ignores the standard setting | Listens for the button in the background; LSPosed adjusts the system directly |
| Navigation bar | No setting available | Reads the touch position and starts Circle to Search |
| Disabling Breeno or preinstalled apps | Permitted for Shizuku | Disables them |
| Installing an APK | New apps must be confirmed by the user | Hands over to the system’s installer |

**Manual step**: turn on “Auto launch” and “Allow full background activity” in the system settings for apps that should receive notifications. The system protects both, so Shizuku cannot set them.

**Known issue**: holding the navigation bar has no effect on the mainland OPPO Pad Mini (ColorOS 17). The cause is still under investigation.

## vivo OriginOS

Not tested on a real phone. The methods are based on published research. Holding the power button requires LSPosed.

## International and other systems

International versions and other brands use standard Android features. The methods for mainland systems are not applied. Features that do not apply are listed at the end of each tab.

## Test status

### Tested by the developer

| Phone | System | Shizuku | Root | LSPosed |
|---|---|:-:|:-:|:-:|
| HONOR WIN RT2 | MagicOS 11 (Android 17) | ✓ | ✓ | ✓ |
| Redmi K90 Ultra | HyperOS 4 (Android 17) | ✓ | ✓ | ✓ |
| realme GT6 | realme UI 7.0 (ColorOS family, Android 16) | ✓ | ✓ | ✓ |
| OnePlus Ace 5 Ultra | ColorOS 16 (Android 16) | ✓ | ✓ | ✓ |

All four are mainland phones. ✓ means that tests were carried out in this mode, not that every feature is confirmed; see the [feature comparison](features.md) for individual results. Some tests used development builds, which share their source code with the releases.

### Reported by users (Shizuku mode)

| Phone | System | Reported as working |
|---|---|---|
| OPPO Find X6 Pro | ColorOS 17 (Android 17) | Assistant, power button, Circle to Search from the home button, hiding accessibility services |
| HONOR WIN | MagicOS 11 (Android 17) | Circle to Search from the home button |
| realme GT5 | realme UI 4.0 (Android 13) | Assistant, power button, Circle to Search from the navigation bar and the home button |
| realme GT7 Pro | realme UI 6.0 (Android 15) | Assistant, disabling Breeno, Circle to Search from the navigation bar |

vivo OriginOS, international systems and other phones have not been tested on real devices. Results are welcome as an [issue](https://github.com/kizaki-R/Dejima/issues).
