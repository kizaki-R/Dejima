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

Not tested by the developer; only an owner has reported results (see [Reported by users](#reported-by-users)). The methods are based on published research. Holding the power button requires LSPosed.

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

All four are mainland phones. ✓ means that tests were carried out in this mode, not that every feature is confirmed; see the [feature comparison](features.md) for individual results.

### Reported by users

Phones with a report ran in Shizuku mode unless marked as root. Results only cover the features that the owner actually used, and the version is the one in use at the time.

- **Status:** “Works” means that every feature used was fine. “Partly works” means that something still fails. “Open” means that the cause is unknown, the owner has yet to confirm a fix, or the main features are untested.
- **Source:** “Report” means that the owner sent a report made by Dejima. “Comment” means a description or a recording only, with no report to check it against.

| Phone | System | Dejima version | Status | Result | Source |
|---|---|---|---|---|---|
| REDMI K100 | HyperOS 4 (Android 17) | 0.4.8 | Partly works | Assistant, power button and Circle to Search from the navigation bar work; “Start stopped apps when a notification arrives” does not, cause being looked into | Report |
| Xiaomi 14 | HyperOS 4 (Android 17) | 0.4.7 | Works | Assistant, power button, Circle to Search from the navigation bar | Report |
| Redmi K20 Pro (ported system, root) | HyperOS 4 (Android 17) | 0.4.7 | Works | Assistant, power button, Circle to Search from the navigation bar, removing the mainland marker | Report |
| Xiaomi 18 Fold (root) | HyperOS 4 (Android 17) | 0.4.5 | Open | No Google app installed; assistant and Circle to Search untested | Report |
| REDMI K80 Ultra | HyperOS 3 (Android 16) | 0.4.8 test build | Partly works | Assistant and power button work; holding a hidden navigation bar did not, fixed in 0.4.8, to be confirmed by the owner | Report |
| Redmi K50 Ultra | HyperOS 3 (Android 15) | 0.4.9 | Works | Assistant, Circle to Search from the navigation bar | Report |
| HONOR Magic8 RSR | MagicOS 11 (Android 17) | 0.4.8 | Open | Holding the navigation bar did nothing; changed in 0.4.9, to be confirmed by the owner | Report |
| HONOR WIN | MagicOS 11 (Android 17) | 0.3.2 | Works | Circle to Search from the home button | Report |
| OPPO Find X9 Ultra | ColorOS (version not given) | Not given | Open | Holding the navigation bar opened Breeno and Circle to Search together; changed in 0.4.8, to be confirmed by the owner | Comment |
| OPPO Find X7 Ultra | ColorOS 17 | Not given | Works | The owner says that basically everything works, without naming features | Comment |
| OPPO Find X6 Pro | ColorOS 17 (Android 17) | 0.2.1 | Works | Assistant, power button, Circle to Search from the home button, hiding accessibility services | Report |
| OPPO Pad Mini | ColorOS 17 (Android 17) | 0.1.0 test build | Open | Holding the navigation bar did nothing, cause unknown; newer versions untested | Comment |
| realme GT7 Pro | realme UI 6.0 (Android 15) | 0.4.0 | Partly works | Assistant, disabling Breeno and Circle to Search from the navigation bar work; Circle to Search stopped after wireless debugging was turned off, cause being looked into | Report |
| realme GT5 | realme UI 4.0 (Android 13) | 0.3.0 | Works | Assistant, power button, Circle to Search from the navigation bar and the home button | Report |
| vivo X300 Pro | OriginOS 7 (Android 17) | 0.4.7 | Partly works | Replacing the built-in assistant works; “Disable the built-in assistant” and “Use Google text-to-speech” cannot be applied, see [issue 8](https://github.com/kizaki-R/Dejima/issues/8) | Report |
| RedMagic NX809J | Android 17 | 0.4.7 | Open | Holding the power button for the assistant does nothing, cause being looked into | Comment |
| Phone not given | MyOS 14 | Not given | Partly works | The owner says that Circle to Search does not work (not supported by the system) and everything else does | Comment |

Other phones have not been tested on real devices. Results are welcome through Settings → “Report a problem” in the app, or as an [issue](https://github.com/kizaki-R/Dejima/issues).
