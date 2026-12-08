# Plant Care Life

Houseplant care reminders for Android that follow the seasons, learn from when you actually water, and work with no internet at all.

## What it does

- **Plant guide:** 49 common houseplants, searchable by any of their names, fill in watering, light, humidity, feeding and pet safety.
- **Seasons:** each plant has a summer and a winter watering schedule; the app moves between them by month, for your hemisphere. Feeding can rest in winter.
- **Learning:** after a few waterings, if your real rhythm differs from the schedule, it suggests a better one.
- **Still wet:** snoozes a watering for a couple of days. Undo for mistaken taps.
- **One daily reminder** listing everything due, at a time you choose. Water a whole room with one tap.
- **Light meter:** reads the phone's light sensor and says whether the spot suits the plant.
- **Going away:** what to water before you leave, a list for a plant sitter to send by any app, reminders paused while away.
- **Photos, backup and restore** (backup is a JSON file you save where you like; photos are not included).
- Big buttons, dark mode, screen reader labels.

## Privacy and permissions

No account, no ads, no trackers, no Google libraries or services. The internet permission is optional and is only ever used to send a bug report you write. Nothing else in the app goes online, and your data stays on your phone. Report a bug sends your words, the app version and the Android version to the Victis bug intake (bugs.victis.systems), only when you tap Send. Everything stays on the phone: cloud backup and phone-to-phone copying are off, and moving to a new phone uses the app's own backup file.

Delete protection: an optional PIN before anything is deleted, and Recently deleted keeps what you delete for 30 days, on this phone only.

Questions about privacy: victis.systems@gmail.com

- `POST_NOTIFICATIONS`: the daily reminder.
- `RECEIVE_BOOT_COMPLETED`: put the reminder back after a restart.
- `INTERNET` (optional): only to send a bug report you write.
- `ACCESS_NETWORK_STATE`: lets a bug report written offline send once the phone is back online.

## Building

Kotlin, Android framework only (no AndroidX or other libraries). minSdk 26, target 35. Text is in the Inter font (SIL Open Font License 1.1), shipped in the app in `app/src/main/res/font/` and set in the theme, so nothing is drawn in the phone's Google font.

```
./gradlew assembleDebug testDebugUnitTest
```

The emulator check (`scripts/emulator-test.sh`) runs silently in GitHub Actions on pull requests to main, on Android 8 and Android 14.

## License

Apache-2.0. The plant guide was written for this app; it is general guidance, not expert advice.

Note: possible F-Droid upload.
