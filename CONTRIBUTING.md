# Contributing

**English**｜[繁體中文](CONTRIBUTING.zh-TW.md)｜[简体中文](CONTRIBUTING.zh-CN.md)

## Report how it works on your phone

This is the most useful contribution right now. Open an issue with the “Phone report” template. Use “Report a problem” in the settings, read the report, and attach it. Accounts, numbers, app names and your own settings are removed first, but please check.

Please say whether you tried a feature for real. “The switch turned green” and “a message arrived with the screen off for an hour” are different results.

## Add or correct a system

`rom-rules/rom_profiles.json` holds how each brand is recognised:

| Field | Meaning |
|---|---|
| `match` | System properties that identify the brand. One is enough. |
| `versionProps` | Where the version is read from, first match wins |
| `regionRules` | Which property tells a mainland system from an international one. Use what describes the installed system, not the hardware. |
| `assistantPackages` | The brand's own assistant, with a source |
| `settingsScreens` | Pages of the brand's own background limits, with a source. The first one that exists is offered. |
| `protectedPackages` | Packages that must never be switched off. They are protected on every phone. |

Add the output of `getprop` that your rule is based on to the pull request, without serial numbers.

`rom-rules/preinstalled_apps.json` is generated from another project's list. To lock a package, add it to `protectedPackages`. Do not add new entries that can be switched off without a source.

## Structure

| Module | Purpose |
|---|---|
| `core/core-module-api` | What a feature, a way to apply it and a single setting (`Cell`) are |
| `core/core-safety` | Snapshot, write, read back, undo; removing personal data from reports |
| `core/core-privilege` | Shizuku, root, the commands and the current state |
| `core/core-rom` | Recognising the system |
| `core/core-rootmodule` | The Magisk, KernelSU and APatch module |
| `core/core-prefs` | What the app and the hooks share |
| `features` | All features, as declarations |
| `xposed` | Hooks, running inside the system |
| `app` | User interface |

## Rules for changes

- A feature declares target values. Only `ChangeEngine` writes to the system.
- Commands are argument lists. Never build a shell line from a value.
- A hook checks the signature of a method before it uses it, and does nothing if it does not match. An error must always end in the behaviour of the unmodified system.
- Hooks for messages only let through what the real Google Play services sent, to apps the user picked.
- Mark a feature as verified only for a system where someone has confirmed it on a real phone.
- All text goes into `values`, `values-zh-rTW` and `values-zh-rCN`.
- `README.md` is in Traditional Chinese. Change `README.en.md` and `README.zh-CN.md` along with it. Keep the three versions of this file in step as well.
- `docs/` holds the feature comparison and the notes on each system in the same three languages. When a method, a result or a tested phone changes, update both files in all of them. Only write ✓ for what someone has seen on a real phone.
- Name the source and its license when you use what another project found out. Do not copy code from projects without a license or with one that does not fit GPL-3.0.

## Releases

This part is for the maintainer.

Versions are three numbers. Everything below `1.0.0` is a test version. An ordinary update raises the last number, and the maintainer decides when to raise the middle one. Say in the title and the text of the release that it is a test version, but do not tick “pre-release” on GitHub, because the app would not find it then. It only understands tags such as `v0.2.0`, without additions like `-beta.1`.

Raise the version in `app/build.gradle.kts`, push it, wait for CI to pass, then push a tag of the same version. The maintainer currently builds, signs and checks the APK locally and publishes it by hand together with its SHA-256 file. `release.yml` can do the same from the tag, but is switched off at the moment. The app finds updates by the names of these two files, so they must not change.

## Before a pull request

```sh
./gradlew test testDebugUnitTest :app:lintDebug :app:verifyXposedApkDebug :app:verifyXposedApkRelease :features:assembleDebugAndroidTest :xposed:assembleDebugAndroidTest
```

`features` and `xposed` also have device tests. They change real settings, so only run them on an emulator. The hook test looks up every target in the system code of that Android version and needs `am instrument --no-hidden-api-checks`.
