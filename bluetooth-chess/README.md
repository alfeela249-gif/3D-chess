# Bluetooth Chess (Android)

A separate Android chess app project. This work lives on the `bluetooth-chess` branch and does not modify the existing 3D chess files on `main`.

## First milestone
- Native Android project (Kotlin).
- 2D board and local two-player play.
- Bluetooth Classic RFCOMM host/join transport, with explicit pairing/permissions.
- Turn/state synchronization using compact, versioned messages.
- Later: legal-move engine, computer opponent, Arabic/English UI, APK build and device testing.

## Current status
Project scaffold only. No APK has been built or tested yet. Bluetooth interoperability must be tested on two physical Android phones before release.

## Build
Open this folder in Android Studio, allow Gradle sync, then build the debug APK. Android 12+ requires runtime Bluetooth permissions; location permission may be needed for discovery on older Android versions.
