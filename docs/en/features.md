# Feature comparison

[← Back to the README](../../README.en.md) | [System-specific methods](systems.md) | [繁體中文](../zh-TW/features.md) | **English** | [简体中文](../zh-CN/features.md)

This page describes how each feature works with each kind of access, which systems it applies to, and what has been confirmed on real phones.

## How to read this page

| Column | Meaning |
|---|---|
| Shizuku | No root required; runs through [Shizuku](https://shizuku.rikka.app/) |
| Root | Root without LSPosed. Everything that Shizuku can do works the same way with root |
| LSPosed | Root with LSPosed, which adjusts the behaviour of the system directly |

| Symbol | Meaning |
|:-:|---|
| ✓ | Effect confirmed on a real phone |
| ◐ | Setting confirmed as written, effect not yet observed |
| ○ | Expected to work, not yet tested |
| ✕ | Not possible this way |
| — | Not needed, or no such method exists |

Where Shizuku and root use the same method, a confirmed result in one of the two modes counts as ✓. Different methods are listed separately. “ColorOS” includes OPPO, OnePlus and realme (realme UI). The phones and system versions used are listed under [Test status](systems.md#test-status).

## Overview

| Feature | Shizuku | Root | LSPosed | After a restart |
|---|:-:|:-:|:-:|---|
| [Keep Google services running](#keep-google-services-running) | ○ | ○ | — | Stays in effect |
| [Notification connection status](#notification-connection-status) | ✓ | ✓ | — | Status only |
| [Allow selected apps to run in the background](#allow-selected-apps-to-run-in-the-background) | ✓ | ✓ | — | Stays in effect |
| [Start stopped apps when a notification arrives](#start-stopped-apps-when-a-notification-arrives) | ✓ | ✓ | ✓ | Background feature¹ |
| [Protect the Google connection](#protect-the-google-connection) | HyperOS only | HyperOS only | ✓ | Stays in effect |
| [Keep Wi-Fi connected overnight](#keep-wi-fi-connected-overnight) | ✓ | ✓ | — | Stays in effect |
| [Check the notification connection regularly](#check-the-notification-connection-regularly) | ✓ | ✓ | — | Background feature¹ |
| [Google services installed](#google-services-and-their-system-exemptions) | Check only | Check only | — | Status only |
| [System exemptions for Google services](#google-services-and-their-system-exemptions) | Check only | ✓ | — | Stays in effect |
| [Remove the mainland marker](#remove-the-mainland-marker) | ✕ | ✓ | ✓ | Stays in effect |
| [Set Google as the assistant](#set-google-as-the-assistant) | ✓ | ✓ | ✓ | Stays in effect² |
| [Hold the power button for the assistant](#hold-the-power-button-for-the-assistant) | ✓ | ✓ | ✓ | Depends on the system |
| [Circle to Search](#circle-to-search) | ✓ | ✓ | — | Available at any time |
| [Hold the navigation bar for Circle to Search](#hold-the-navigation-bar-for-circle-to-search) | ✓ | ✓ | MagicOS only | Background feature¹ |
| [Replace the built-in assistant](#replace-the-built-in-assistant) | ✓ | ✓ | — | Background feature¹ |
| [Disable the built-in assistant](#disable-the-built-in-assistant) | Except HyperOS | ✓ | — | Stays in effect |
| [Use Google text-to-speech](#use-google-text-to-speech) | ✓ | ✓ | — | Stays in effect |
| [Use Google passwords and passkeys](#use-google-passwords-and-passkeys) | ✓ | ✓ | ✓ | Stays in effect³ |
| [Start Shizuku automatically](#start-shizuku-automatically) | ✕ | ✓ | — | Stays in effect |
| [Open 6 GHz Wi-Fi](#open-6-ghz-wi-fi) | ✕ | ✓ | — | Stays in effect |
| [Hide developer options](#hide-developer-options-and-accessibility-services) | ✓ | ✓ | ✓ | Background feature¹ |
| [Hide accessibility services](#hide-developer-options-and-accessibility-services) | ✓ | ✓ | ✓ | Background feature¹ |
| [Disable preinstalled apps](#disable-preinstalled-apps) | ✓ | ✓ | — | Stays in effect |
| [Hide developer notices](#hide-developer-notices) | ✓ | ✓ | — | Background feature¹ |
| [Private DNS](#general-settings) | ✓ | ✓ | — | Stays in effect |
| [Internet check](#general-settings) | Depends on the system | Depends on the system | — | Stays in effect |
| [Time server](#general-settings) | ✓ | ✓ | — | Stays in effect |
| [Use Gboard, hide keyboards](#general-settings) | ✓ | ✓ | — | Stays in effect |
| [Language per app](#general-settings) | ✓ | ✓ | — | Stays in effect |
| [Temporary tablet layout](#general-settings) | ✓ | ✓ | — | Returns to the original value |
| [Install an APK](#install-an-apk) | ✓ | ✓ | — | — |
| [Connections and playback](#connections-and-playback) | ✓ | ✓ | — | Status only |

¹ With LSPosed, the feature takes effect directly after a restart. All other methods run in a background process: Root mode resumes automatically, while Shizuku mode resumes after Shizuku has been started again.<br>
² Without Google’s Speech Recognition & Synthesis app, the system clears the assistant setting at every start. Dejima restores it.<br>
³ Shizuku does not have to be started again.

---

## Notifications

### Keep Google services running

Exempts Google Play services from battery optimisation and background restrictions.

| System | Shizuku | Root | Notes |
|---|:-:|:-:|---|
| MagicOS, HyperOS, ColorOS | — | — | Already correct as delivered on all four test phones |
| Other | ○ | ○ | Standard Android mechanism |

### Notification connection status

Reads the connection history of Google Play services and can request a new connection. The method is the same on all systems and works with Shizuku and root.

### Allow selected apps to run in the background

| System | Shizuku | Root | Method | Notes |
|---|:-:|:-:|---|---|
| HyperOS | ✓ | ✓ | Standard background settings, autostart and the system’s “no restrictions” list | Measured: the app is no longer frozen. The standard settings alone have no effect |
| MagicOS | ◐ | ◐ | Standard background settings | “App launch” must be set manually |
| ColorOS | ◐ | ◐ | Standard background settings | “Auto launch” and “Allow full background activity” must be set manually |
| Other | ○ | ○ | Standard background settings | |

### Start stopped apps when a notification arrives

When an app is removed from the recent apps list, some systems force stop it, and Android no longer delivers its notifications.

| | Shizuku or root | LSPosed |
|---|---|---|
| Method | A background process notices that an app was stopped and clears its “stopped” state | Genuine notifications from Google may start stopped apps directly |
| Autostart list of the system | Must allow the app. Dejima sets this on HyperOS; other systems require a manual change | Not relevant |
| Immediately after the app is stopped | Notifications that arrive within about two seconds are lost. If the app was not running when it was stopped, recovery can take more than 10 minutes | Nothing is lost |
| What can start the app | Notifications, other apps and system jobs | Google notifications only |
| Force stopped by the user | Remains stopped until it is opened again, provided the app was running | Still starts when a notification arrives |

| System | Shizuku | Root | LSPosed | Notes |
|---|:-:|:-:|:-:|---|
| HyperOS | ✓ | ✓ | ✓ | Compared using real notifications |
| ColorOS | ✓ | ✓ | ✓ | Compared using real notifications. Without “Auto launch”, the Shizuku method has no effect |
| MagicOS | ✓ | ✓ | ✓ | Tested with real notifications. The system stops apps that notifications wake frequently. Set them to manual in “App launch” |
| Other | ○ | ○ | ○ | |

### Protect the Google connection

Prevents the system from freezing Google Play services or closing its connection.

| System | Shizuku | Root | LSPosed | Method |
|---|:-:|:-:|:-:|---|
| HyperOS | ✓ | ✓ | ◐ | Adds the services to the system’s “no restrictions” list. LSPosed restores entries that the system removes |
| ColorOS | ✕ | ✕ | ◐ | Blocks freezing and connection limits for Google services (triggered artificially) |
| MagicOS | ✕ | ✕ | ✓ | Blocks freezing and connection limits for Google services (triggered artificially) |
| Other | ✕ | ✕ | ✕ | |

#### While Shizuku is stopped (HyperOS only)

HyperOS may rebuild its list of exceptions when the phone starts or an app is installed. If Shizuku is not running at that moment, Dejima itself lifts the limit that the system places on Google Play services, and hands back once Shizuku returns. Shizuku grants the `DUMP` permission this requires. It is used only for this feature, for the connection check and for starting stopped apps.

Once the screen is off, HyperOS 4 puts off the scheduled work of ordinary apps by three days. Applying any of these features therefore exempts Dejima from Android’s battery optimisation, so that it keeps running on schedule. Undoing them removes the exemption.

- Ordinary freezing after the screen turns off can be avoided. Freezing by the battery saver may still occur while the phone is not charging.
- Tested on HyperOS 4 only.

### Keep Wi-Fi connected overnight

| System | Shizuku | Root | System setting changed | Result |
|---|:-:|:-:|---|---|
| MagicOS | ✓ | ✓ | “Stay connected while asleep” | No disconnection during an 11-hour night |
| HyperOS | ✓ | ✓ | “Overnight battery saver” | No disconnection during an 11-hour night |
| ColorOS | ✓ | ✓ | “Sleep standby optimisation” | No disconnection during an 11-hour night (realme); already off on the OnePlus as delivered |
| Other | — | — | | The problem has not been observed |

### Check the notification connection regularly

| System | Shizuku | Root | Additional standby consumption |
|---|:-:|:-:|---|
| MagicOS | ◐ | ◐ | About 1 mA |
| HyperOS | ◐ | ◐ | About 1–3 mA |
| ColorOS | ◐ | ◐ | About 0–4 mA |

The checks also run while the screen is on. Twice a check restored a lost connection immediately; another check made no difference. Consumption was measured once per phone.

---

## Google

### Google services and their system exemptions

| Item | Shizuku | Root | Notes |
|---|:-:|:-:|---|
| Check Google Play services, Services Framework and Play Store | ✓ | ✓ | Dejima cannot install them if they are missing |
| Check battery and data exemptions and special permissions | ✓ | ✓ | Complete on all four test phones |
| Add missing exemptions | ✕ | ○ | Applied by the root module at startup. No phone with missing entries was available for testing |

### Remove the mainland marker

| System | Shizuku | Root module | LSPosed | Notes |
|---|:-:|:-:|:-:|---|
| MagicOS | ✕ | ✓ | ✓ | |
| HyperOS | ✕ | ✓ | ✓ | |
| ColorOS | ✕ | ✓ | ✓ | Quick Share reappears (OnePlus, realme). Transferring a file has not been tested |

The marker is part of the system files, which Shizuku cannot change, so the check-up leaves it out in Shizuku mode. Neither method modifies the original files. Applying and undoing both require a restart.

### Set Google as the assistant

| System | Shizuku | Root | LSPosed | Notes |
|---|:-:|:-:|:-:|---|
| MagicOS | ✓ | ✓ | ✓ | YOYO reverts the setting immediately. Shizuku and root have to disable YOYO; LSPosed can keep it |
| HyperOS | ✓ | ✓ | — | |
| ColorOS | ✓ | ✓ | — | |
| Other | ○ | ○ | — | |

### Hold the power button for the assistant

Opens Google / Gemini, Circle to Search, ChatGPT, Claude, Grok, Copilot or Perplexity. The table shows the default, Google / Gemini:

| System | Shizuku | Root | LSPosed | Method with Shizuku and root |
|---|:-:|:-:|:-:|---|
| MagicOS | ✓ | ✓ | — | Standard Android setting |
| HyperOS | ✓ | ✓ | ✓ | Xiaomi’s own setting; the standard one has no effect |
| ColorOS | ✓ | ✓ | ✓ | Listens for the power button in the background, closes Breeno and starts Google. Breeno may appear briefly |
| OriginOS | ✕ | ✕ | ○ | |
| Other | ○ | ○ | — | Standard Android setting |

On ColorOS, the method for Shizuku and root is a background feature. All other methods stay in effect after a restart.

For every other choice, Dejima listens for the power button in the background, which makes it a background feature¹. Circle to Search needs Google as the assistant; the others do not.

| System | Shizuku | Root | Method |
|---|:-:|:-:|---|
| MagicOS | ✓ | ✓ | Turns off the system’s own long-press action |
| HyperOS | ✓ | ✓ | Turns off the system’s own long-press action |
| ColorOS | ✓ | ✓ | Closes Breeno and opens your choice. Breeno may appear briefly |
| OriginOS, other | ✕ | ✕ | |

Holding the button for about 3 seconds still shows the power menu.

ChatGPT, Claude and Grok appear as a panel over the current screen and ask for the microphone the first time. If the panel cannot be shown, the app opens instead. Sign in to the Grok app first. HyperOS needs the permission to open windows from the background for that app, which Dejima sets as well. On MagicOS, the app always opens while YOYO is the assistant.

### Circle to Search

Can be started from Dejima, a quick settings tile, or any button or gesture app. Confirmed on all three systems with Shizuku and root. Google must be set as the assistant first.

### Hold the navigation bar for Circle to Search

| System | Shizuku | Root | LSPosed | Method with Shizuku and root |
|---|:-:|:-:|:-:|---|
| MagicOS | ✓ | ✓ | ✓ | Reads the system log with gesture navigation and the touch position with three buttons. YOYO must be disabled first |
| HyperOS | ✓ | ✓ | — | Reads the touch position and turns off the system’s own long-press action |
| ColorOS | ✓ | ✓ | — | Reads the touch position and turns off the system’s own long-press action |
| Other | ✕ | ✕ | ✕ | |

On HyperOS it also works while the gesture line is hidden, in the same place. The vibration follows the system’s haptic feedback setting.

### Replace the built-in assistant

| System | Shizuku | Root | Notes |
|---|:-:|:-:|---|
| HyperOS | ✓ | ✓ | Closes XiaoAi when it starts to record audio and starts the selected assistant instead |
| MagicOS | ◐ | ◐ | YOYO did not record audio during the test, so no effect could be observed |
| ColorOS | ◐ | ◐ | Breeno had no microphone permission during the test, so no effect could be observed |
| OriginOS | ○ | ○ | |

Google, Gemini, ChatGPT, Claude, Grok, Copilot and Perplexity are available.

### Disable the built-in assistant

| System | Shizuku | Root | Notes |
|---|:-:|:-:|---|
| MagicOS | ○ | ✓ | Both modes use the same command |
| HyperOS | ✕ | ✓ | The system does not let Shizuku disable it. A suspended assistant still appears, so this alternative is not offered |
| ColorOS | ✓ | ✓ | The Shizuku result was reported by a realme GT7 Pro user |
| OriginOS | ○ | ○ | |

### Use Google text-to-speech

Uses the standard Android setting on all systems and requires Google’s Speech Recognition & Synthesis app. Confirmed with Shizuku on MagicOS, HyperOS and ColorOS.

### Use Google passwords and passkeys

Required only on mainland HyperOS. Once applied, the window for selecting a passkey no longer closes immediately when signing in, and new passkeys are saved to Google Password Manager first. Passwords saved with Google are filled in as well, unless you have chosen another password manager. Xiaomi’s password manager stays enabled, and the data in it is not affected.

| | Shizuku or root | LSPosed |
|---|---|---|
| Method | Registers a helper service that holds no keys, which makes Xiaomi’s window show its regular selection screen | Opens Google’s window instead |
| Sign-in screen | Xiaomi | Google, as on international systems |
| New passkeys | Saved to Google first | Saved to Google first |
| Restart after applying | Not required | Required once after the LSPosed module is first enabled |
| No matching passkey | The app may report “cancelled” | The app reports that no passkey was found |
| Result | ✓ Signed in to Discord; new passkeys are directed to Google | ✓ Signed in to Discord |

Xiaomi’s window always states that the passkey can be used on all your Xiaomi devices. The name of the password manager in the same text shows where it is actually saved. If Google already holds a passkey for the same account, the app reports an error, and the existing passkey can be used.

---

## System

### Start Shizuku automatically

| System | Shizuku | Root | Notes |
|---|:-:|:-:|---|
| MagicOS, HyperOS, ColorOS | ✕ | ✓ | Ready about 30–54 seconds after startup |

Shizuku started this way runs as root. Any app that is granted access in Shizuku effectively obtains root access.

Without root, Dejima cannot start Shizuku. Shizuku has its own option to start with the phone (Android 13 or later).

### Open 6 GHz Wi-Fi

For Qualcomm phones that have the hardware for 6 GHz but whose system keeps it closed. Dejima checks the Wi-Fi chip, the settings file and the build of the driver, and offers the feature only where they match.

| Where it is closed | What is covered | Result |
|---|---|---|
| Wi-Fi settings file | Any model. Only the two settings that close 6 GHz are changed | REDMI K90 Ultra: opens by itself after a restart, connected at 5975 MHz and 2401 Mbps |
| Wi-Fi driver | Only builds of the driver that were tested on a phone. Any other build is left alone | REDMI K90 Pro Max (xiaomi.eu OS3.0.306): connected on 6 GHz, and opened again by itself after a restart |
| Anywhere else, or a chip that is not from Qualcomm | Not supported | HONOR WIN RT2: closed in the settings file, but the system does not let the Wi-Fi driver be loaded again, so it cannot be opened |

- Phones with the same chip do not always have the antennas and radio parts for 6 GHz. Only a signal that is actually received counts.
- Only copies are changed. The module applies them during startup and the system partition stays untouched. After switching the feature off or removing the module, a restart brings back the original state.
- The driver may start before the module. The module then loads it again after startup, which interrupts Wi-Fi for about 20 to 40 seconds.
- If 6 GHz stays closed after that, or the phone restarts in the meantime, the module brings back the original driver and the Wi-Fi settings and switches the feature off.
- After a system update the settings file is prepared again automatically. A driver of another build stays as it is.
- The Wi-Fi country code decides which channels are available, and this feature does not change it. Mainland China has not opened 6 GHz for Wi-Fi.

### Hide developer options and accessibility services

| | Shizuku | Root | LSPosed |
|---|---|---|---|
| Method | Turns the setting off while a selected app is open and restores it once the screen is off | Same | Reports the setting as off to the selected apps only; the setting itself does not change |
| Scope | Entire phone | Entire phone | Selected apps only |
| Hides USB debugging | From some apps; it actually stays on and only the value that apps read changes | Yes, turned off in the meantime | Yes |
| Screen readers and other accessibility services | Unavailable in the meantime | Unavailable in the meantime | Not affected |

| System | Shizuku | Root | LSPosed |
|---|:-:|:-:|:-:|
| MagicOS, HyperOS, ColorOS | ✓ | ✓ | ✓ |
| Other | ○ | ○ | ○ |

### Disable preinstalled apps

| System | Shizuku | Root | Notes |
|---|:-:|:-:|---|
| MagicOS | ✓ | ✓ | |
| HyperOS | ✓ suspends | ✓ | The system does not let Shizuku disable apps, so they are suspended: the icon turns grey, and the app can neither be opened nor run in the background |
| ColorOS | ✓ | ✓ | |
| Other | ○ | ○ | |

No data is deleted. Apps that the phone needs to operate cannot be selected.

---

## Tools

### Hide developer notices

Confirmed on MagicOS, HyperOS and ColorOS with Shizuku and root. Dejima needs notification access and only handles notifications from the system.

### General settings

These features use standard Android settings and work the same way with Shizuku and root.

| Feature | MagicOS | HyperOS | ColorOS | Notes |
|---|:-:|:-:|:-:|---|
| Private DNS | ◐ | ✓ | ✓ | |
| Internet check | ✕ | ✕ | ✕ | The address is fixed on all three systems. For other systems only |
| Time server | — | — | ✓ | MagicOS uses Google as delivered; HyperOS always uses `pool.ntp.org` |
| Use Gboard | — | — | — | All test phones already used Gboard |
| Hide keyboards | ◐ | ✓ | ✓ | |
| Language per app | ◐ | ✓ | ✓ | Requires Android 13 or later |
| Temporary tablet layout | ◐ | ✓ | ✓ | |

### Install an APK

| System | Shizuku | Root | Notes |
|---|---|---|---|
| MagicOS | Direct installation | Direct installation | |
| HyperOS, ColorOS | The system’s installer asks for confirmation the first time | Direct installation | Updates to installed apps are not affected |

“Show Play Store as the installer” and “Allow an older version” do not apply when the system’s installer is used.

### Connections and playback

Read-only information at the bottom of the Check-up page. It does not count towards the result, and Dejima does not change any of it.

| Item | What is checked | Notes |
|---|---|---|
| 6 GHz Wi-Fi | The band in use, whether a 6 GHz signal is found nearby and the Wi-Fi country code | A system that declares support may still have the band closed in its driver, so the result follows the signals found. If a 6 GHz router is close and "No 6 GHz signal found nearby" stays, the driver or a setting of the phone may have it closed. The band in use needs Android 12 or later |
| AirDrop sharing | The part of Google’s Quick Share for it, or the Wi-Fi driver and system service that Xiaomi’s sharing needs | May read “Could not be checked” without Shizuku or Root. The system service can only be confirmed in Root mode |
| Android Auto | Whether it is included, disabled, and has its system permission | Installed from the Play Store alone, it lacks the system permission and cannot connect to a car |
| Netflix playback | The phone’s Widevine level and whether it has its certificate, asked from Android directly. Needs no permission and reads nothing of Netflix | Covers the phone itself only. The actual quality also depends on the plan, the network and what Netflix allows for the model. Netflix shows it under “Playback Specification” |

“Has what it needs” means the parts are there, not that a connection has been tested.

If Netflix playback reads “Device check failed”, the phone cannot prove which device it is and does not get the certificate it needs. Reinstalling Netflix or changing the network does not help. The known cases are some realme and OnePlus phones with an unlocked bootloader. Dejima cannot repair this.
