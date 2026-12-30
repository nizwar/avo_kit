# avo_kit

Swift packages, and an Android module, that [Avo](https://github.com/nizwar/avo) and Avo Hub share, so a change lands in both.

| Module | What it is |
| --- | --- |
| `AvoKeymap` | Key mapping profiles (JSON) and the engine that turns keys, the mouse and controllers into multitouch: taps, joysticks, the eye, MOBA controls, scroll bars, click areas and zones, modes and actions. |
| `AvoKeymapUI` | The key mapping a window runs over its game view: the controller, the editor and its panel, the hints over the game, the controller panel and `GamepadHub`. A host gives it its view and store (`KeymapHost.swift`). |
| `AvoHazeUI` | The haze in small: QuickHaze's colours (in a dark and a light look) and type, the Quick* controls, `HazeMenu`, the menu shown in place of macOS's, and `HazeAppearance`, the System / Light / Dark choice an app's processes follow. |
| `AvoInput` | The records a game view sends Android (touches, keys, scroll, mouse, gamepad), as Avo's Input channel carries them. |
| `AvoGameLink` | A virtual game controller on the Mac (Xbox, DualShock 4, DualSense, a plain gamepad): descriptors, reports and the device. Making one needs Apple's `com.apple.developer.hid.virtual.device` entitlement; `VirtualController.isAvailable` says whether the process has it. |
| `AvoScreen` | Samples of the picture and how part of it moved (the wheel's Automatic scroll, Translate Screen). |

Their text, in English and Indonesian, is in `Sources/AvoKitResources/Resources/Localizable.xcstrings` (`Bundle.avoSharedKit`).

## Use

Each project has it as a submodule at `vendor/avo_kit` and depends on it as a local package:

```swift
.package(path: "../../vendor/avo_kit")
```

```bash
git submodule update --init vendor/avo_kit
```

## Game Link on Android

`android/gamelink` is a Gradle library module (`com.avodroid.gamelink`): game controls over a picture of the computer's screen, with layouts the player edits, templates, and the phone's motion sensors. It knows nothing about the app around it:

- `GameLinkState` holds the mode, the layouts and the editor; `GameLink(state, look)` draws them.
- `GameLinkSink` gets what the controls do: keys, the mouse, the wheel, the controller's state, motion and touchpad.
- `GameLayoutStore` keeps the player's layouts; `GameLinkLook` gives colours, type and buttons.

A host adds it in its `settings.gradle.kts`, and its version catalog gives the versions:

```kotlin
include(":gamelink")
project(":gamelink").projectDir = file("../vendor/avo_kit/android/gamelink")
```

## Develop

```bash
swift test
```

The Android module is built and tested from a host: `./gradlew :gamelink:testDebugUnitTest` in Avo Hub's `android/`.

Requires macOS 15 and Xcode 16 or newer. Change it here, commit, then move the submodule in Avo and Avo Hub to the new commit.
