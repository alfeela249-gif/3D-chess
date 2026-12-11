# Build status

This branch now contains:
- Android Kotlin application scaffold
- 2D board screen and local two-player moves
- Basic chess legal-move validation
- Paired-device Bluetooth Classic RFCOMM transport
- Host/join flow using already-paired devices
- State transfer after a move
- GitHub Actions debug APK workflow

Not yet complete or verified:
- Bluetooth discovery directly inside the app (currently pair devices in Android Settings first)
- Physical two-phone connection and move-sync test
- Checkmate/draw edge-case test suite and promotion choice UI
- Computer opponent
- Release APK signing

Do not describe this build as release-ready until CI succeeds and two-device testing is complete.
