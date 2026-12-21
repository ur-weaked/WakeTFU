# Changelog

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
