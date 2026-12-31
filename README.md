# GearBridge

GearBridge is an Android Bluetooth discovery and pairing helper for nearby Samsung Gear devices, with the Gear S3 as the primary target.

> **Important:** GearBridge is currently a discovery/diagnostic companion. It is **not** a replacement for Samsung Galaxy Wearable, Gear S Plugin, or Samsung Accessory Service, and it does not implement Samsung's private setup/provisioning protocol. Finding or bonding with a watch does not guarantee full watch setup, syncing, calls, notifications, or app installation.

## Current capabilities

- Scans for Bluetooth Low Energy (BLE) devices and classic Bluetooth devices.
- Combines results and avoids listing the same Bluetooth address twice.
- Shows discovered device names, discovery source, and pairing/bond state.
- Requests Android's standard Bluetooth bond when supported.
- Checks whether relevant Samsung companion packages are installed.
- Uses Android's runtime Bluetooth permissions and a dark navy/cyan interface.

## Requirements

- Android 8.0 (API 26) or newer.
- Bluetooth enabled on the phone.
- Nearby devices permission granted on Android 12 and newer.
- Location permission may be required by Android on older versions for Bluetooth discovery.

## Using the app

1. On the Gear S3, open **Settings → Connect to new phone** if it is not already waiting for a new phone. This may perform a light reset and erase data stored on the watch.
2. On the phone, enable Bluetooth and keep the watch close by.
3. Open GearBridge and grant the requested Nearby devices permission.
4. Start a scan and wait for discovery results.
5. If the watch appears, select it and follow Android's pairing prompt if one is offered.
6. For full Gear S3 setup, use Samsung's compatible wearable companion components where they are supported by the phone's Android version.

Do not repeatedly factory-reset the watch just to troubleshoot discovery.

## Build from source

This project uses Kotlin and Gradle.

~~~bash
./gradlew assembleDebug
~~~

The debug APK is generated at:

~~~text
app/build/outputs/apk/debug/app-debug.apk
~~~

The GitHub Actions workflow at .github/workflows/build-apk.yml builds the debug APK automatically when changes are pushed to the main branch.

## Troubleshooting

- **Watch appears in Android Bluetooth settings but not GearBridge:** confirm Nearby devices permission is allowed, close and reopen GearBridge, then scan again.
- **Watch does not appear in Android Bluetooth settings either:** GearBridge cannot discover a device that Android itself cannot see. Check that the watch is in its new-phone pairing screen and restart Bluetooth on both devices.
- **Watch appears but full setup fails:** discovery and standard Bluetooth bonding are not the same as Samsung's proprietary wearable setup. Companion-app compatibility may be the limiting factor.

## Project status and testing

- Latest discovery fix: registers the classic Bluetooth discovery receiver as exported so Android system Bluetooth broadcasts can reach it on Android 13+.
- CI build: successful for commit 3f3b5c156e55d8db7210097cb6d9d0639916b2ba.
- Hardware validation: **not yet completed** on a physical Galaxy S24 + Gear S3 Frontier pair. Treat this build as a test build until that pairing path is verified.

## License

No license has been added yet. Unless a license is added, normal copyright restrictions apply to reuse and redistribution.
