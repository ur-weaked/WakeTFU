# Changelog

## 0.3.1-pre (versionCode 9)

### Fixed
- **Direct foreground service alarm launch:** Scheduled alarms now invoke `AlarmService` directly via `PendingIntent.getForegroundService()` (removing the `AlarmReceiver` broadcast hop) to eliminate delayed wake-ups on strict OEM ROMs.
- **Alarm delivery validation & missed-alarm alerts:** Added `AlarmDeliveryValidator` to wait briefly for early triggers (up to 5s), ignore triggers more than 5s early, and post a missed-alarm notification when an alarm arrives more than 10 minutes late.
- **Direct Boot device-protected storage:** Moved Room database, DataStore settings, and `AlarmEventLog` to device-protected storage with automatic one-time migration from credential-encrypted storage when the device is unlocked, keeping existing alarms and QR codes intact across upgrades.
- **Broader boot & manifest hardening:** Marked `AlarmActivity`, `AlarmService`, and `BootReceiver` as `directBootAware`, added `showForAllUsers="true"` on `AlarmActivity`, added `ACTION_SHOW_ALARMS` handling on `MainActivity`, simplified foreground service type to `mediaPlayback`, switched `AlarmService` to `START_NOT_STICKY` with `stopSelfResult(lastStartId)`, and expanded boot/quickboot/time-change receiver actions.
- **Clean alarm cancellation:** Cancelled existing alarm `PendingIntent` instances with `FLAG_NO_CREATE` and `.cancel()` before clearing or rescheduling.

### Changed
- **Accurate, OS-gated permissions UI:** Shown **Exact alarms** only on Android 12–12L (API 31–32) and **Full-screen alarms** only on Android 14+ (API 34+), removing non-toggleable/unsupported rows on devices like Android 13 (itel RS4) and Android 15 (HyperOS).
- **Lock-screen alerts shortcut:** Added a direct channel settings shortcut (`ACTION_CHANNEL_NOTIFICATION_SETTINGS`) for the ringing notification channel to help locate OEM "Show on lock screen" toggles.
- **Green-tinted original permission icons:** Kept each permission row's original icon and turned only its circular background green when granted (with `"On"` / `"Allow"` labels), mirrored across both Android and the web preview alongside the 3-row **Alarm check** group.

## 0.2.5-pre (versionCode 8)

### Fixed
- **Locked-screen alarm wake-up hardening:** Kept `AlarmReceiver` alive across the foreground service handoff using `goAsync()` alongside the partial wake lock, added `Intent.FLAG_ACTIVITY_NO_USER_ACTION` on alarm launch and full-screen intents, and declared `android:showOnLockScreen="true"` on `AlarmActivity`.
- **OEM background & overlay support:** Added optional **Display over other apps** permission status (`SYSTEM_ALERT_WINDOW`) and an **Auto-start & background** shortcut in Settings to help alarms wake locked phones on strict ROMs such as Transsion (itel, Tecno, Infinix).
- **Clearer alarm diagnostics:** Expanded **Alarms Events** history from 12 to 30 entries, logged screen/lock state (`screen=off` / `screen=locked` / `screen=on`) when the receiver fires, and listed WakeTFU!'s own upcoming active alarms right beneath `Next OS alarm`.

### Changed
- **Nunito rounded typeface:** Bundled offline SIL OFL **Nunito** font weights (`Regular` through `ExtraBold`) across Material 3 typography for softer, more legible text with tabular numerals.
- **Next alarm clock emblem:** Added the scalloped clock badge to the top-right corner of the **Next alarm** card to match the web preview.
- **Long-press bottom sheet spacing:** Moved circular icon badges back to the left with wider start padding (`22dp`) and a tighter gap (`12dp`) to each action label while keeping the centered pill header and inline delete confirmation.

## 0.2.4-pre (versionCode 7)

### Fixed
- **Wake-up reliability & alarm registration:** Re-sync all enabled alarms with Android `AlarmManager` on app launch, always attempt `setAlarmClock()` directly with error logging instead of silently falling back, add `Intent.FLAG_RECEIVER_FOREGROUND` to alarm broadcasts, and record boot/time-change reschedules.
- **Stale `Once` alarm dates:** Editing or re-enabling a `Once` alarm with an old start date now schedules for today (when the time is still ahead) instead of skipping to tomorrow.
- **Alarm ringing & dismissal safety:** Prevented stale pause-timer callbacks from restarting audio after math/QR dismissal, updated `AlarmActivity` to handle incoming intents cleanly with Compose state, preserved label and vibration on snooze, split `MediaPlayer.stop()`/`release()`, and added an audible fallback notification channel.
- **Scanner stability:** Reused frame buffers during CameraX + ZXing QR decoding to reduce GC churn and added YUV stride bounds checks and dismissal guards.

### Changed
- **Cobalt blue Material 3 Expressive theme:** Switched to the cobalt blue palette across light and deep cobalt dark modes with segmented card groups.
- **Minimal alarm cards & bottom sheet actions:** Simplified alarm cards to time, label, frequency, next ring, and toggle; long-pressing opens a rounded bottom sheet with pill header, right-aligned circular icon badges, and inline delete confirmation (no Undo snackbar).
- **1-hour alarm lock:** Editing, disabling, skipping, or deleting an alarm due within 60 minutes now requires QR scan or emergency exit verification.
- **Settings cleanup:** Added a **Permissions** status block with circular badges, moved **Test alarm** to Settings, renamed **Alarms Events** (now showing which app owns Android's next alarm clock), and made the events dialog scrollable.
- **Camera scanner overlay:** Lightened the red/green tint and switched to 4 solid rounded corner brackets.
