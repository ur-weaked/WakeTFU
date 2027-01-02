# Changelog

## 0.7.3-beta (versionCode 24)

### Added
- **About card in side menu:** Added an animated **About** popup showing the current version, offline/MIT summary, and **GitHub** and **Obtainium** update badges with zero extra permissions.

### Improved
- **Smoother Stop ripples:** Isolated the two expanding **Stop** ripples on their own drawing layer with no per-frame allocations or parent redraws, keeping animations smooth on dim-only screens.

## 0.7.2-beta (versionCode 23)

### Changed
- **Larger Stop circle & unclipped ripples:** Enlarged the centered **Stop** button and let its expanding soft cobalt ripples fill the screen without clipping on narrow displays, while keeping the **Snooze** pill and 2-second hold behavior unchanged.
- **Readable locked alarm cards:** When an alarm is ringing, paused, or snoozed, its clock, label, and schedule stay readable on the left while the switch makes room for the red lock icon and right-aligned live status (**Tap to stop now**) on the right.
- **Smoother transitions:** Opening and closing the alarm editor now fades and settles in place as a smooth overlay instead of snapping, tab switches glide slightly in the direction you move, and repeat-schedule options adjust height smoothly.

## 0.7.0-beta (versionCode 22)

### Fixed
- **Steady Snooze button:** The **Snooze** pill no longer widens while filling or shifts vertically when the **Hold to snooze** hint appears.
- **No floating banner on the alarm screen:** Suppresses the app's own floating notification during test rings and while the alarm screen is open, while keeping alerts working on locked screens and when using other apps.

### Changed
- **Bigger Stop target & ripples:** Enlarged the centered **Stop** circle and expanding cobalt ripples by about 14% for easier half-asleep tapping.
- **Once-per-ringing snooze hint:** **Hold to snooze** now sits in a fixed space above the button, appears on the first short tap, hides once you hold for 0.8s (or finish snoozing), and stays hidden for that alarm ringing (even if you visit the scanner or math exit and return). It still resets for the next day/time occurrence and keeps the 2-second hold to snooze.
- **Sunday-start day chips:** Updated the weekday selector to single-letter Material 3 chip styling starting on Sunday (**S M T W T F S**) with smooth color and border transitions.
- **Clearer Alarms hint & Settings copy:** Waits 1.5 seconds before sliding **hold an alarm for options** into view while showing your active count, and adds a short helper subtitle under **Permissions** in Settings.

## 0.6.2-beta (versionCode 21)

### Added
- **Locked active alarm cards:** While an alarm is ringing, paused, or snoozed, its card stays dimmed with toggle and hold options locked, showing a live timer and **Tap to stop now**. Deleting a QR code assigned to an active, snoozed, or soon-due alarm also requires verification.
- **QR scanner frame cropping:** Scanning now focuses strictly inside the visible corner brackets so partial codes outside the guide cannot stop an alarm.

### Changed
- **Redesigned ringing screen:** Always-dark dimmed backdrop with soft wallpaper blur on supported phones, higher clock and date matching the widget, a transparent centered **Stop** button with expanding flat cobalt ripples, and a **Snooze for X min** pill that fills over a 2-second press-and-hold (with a quick hint if tapped too briefly).
- **One snooze per alarm & cleaner return flow:** Snoozing is limited to once per alarm, and cancelling a snooze re-rings with no Snooze button. Dismissing an alarm now returns you to wherever you came from.
- **Visual & contrast polish:** Deeper cobalt light-mode **Next alarm** card, lifted dark-mode alarm options sheet for clearer separation, unified side menu and card surfaces across tabs, tighter clock widget spacing, and **Emergency exit rules** moved above **Alarm check** in Settings.
- **Smoother Alarms header hint:** Waits for alarms to finish loading before sliding **hold an alarm for options** into view, holds for 4 seconds, and fades smoothly out as the active count settles flush right.
- **Updated Compose libraries:** Upgraded underlying UI libraries for smoother transitions.

## 0.5.8-beta (versionCode 20)

### Changed
- **Refreshed cobalt theme & M3 polish:** Sharpened light/dark cobalt colors with clearer card contrast, unified alarm card and sheet colors, checkmark-only toggles (no X when off) across every screen including the editor, and removed the editor's bottom-left close button (Back exits cleanly or prompts to save).
- **Redesigned time & interval pickers:** Highlight pills on active values, partially visible fading neighbors, a stacked **AM** / **PM** toggle, and tap-to-type entry without extra header buttons.
- **Clock widget & Alarms header:** Larger regular-weight widget text with matching alarm icon and `dd MMM` dates for alarms 6+ days away; one-time **hold cards for options** hint on Alarms pushed aside by the active count after 4 seconds.
- **Cleaner Settings:** Removed **Lock-screen alerts** and the permission readiness count.

### Fixed
- **Reliable pause & Focus Lock:** Moved the 1-minute pause timer into the foreground alarm service so alarms always resume ringing even if the screen is closed or reclaimed, kept you on the scanner/math screen when the pause ends, immediately cancelled pauses and retried returning on app switch while Focus Lock is on, and restored the exact screen and remaining pause time when reopening from the notification.

## 0.5.4-beta (versionCode 19)

### Changed
- **Compact Next alarm card:** Removed the redundant **Current time** block and moved **Next alarm** (with the date stacked neatly underneath) or **No active alarms** beside the emblem.
- **Single-line Save changes popup:** Added a top-right **×** button to keep editing, keeping **Discard** and **Save** cleanly on one bottom row.
- **Side-by-side `4×1` clock widget:** Placed the stacked date and compact next-alarm time (with a balanced monochrome WakeTFU! icon and weekday when upcoming) right beside the clock for cleaner spacing and alignment across launchers.

## 0.5.3-beta (versionCode 18)

### Fixed
- **Snooze notification lock:** Tapping **Tap to stop now** on an active snooze notification now immediately re-opens the ringing alarm instead of silencing it, keeping QR code and math dismissal enforced.
- **Test alarm dismissal:** Tapping **Stop test** in the test alarm notification now closes the ringing screen automatically without requiring QR or math, while keeping the ringing screen identical to real alarms.
- **Math exit keypad:** Hard subtraction no longer produces negative answers, so math exit prompts always auto-focus a numeric keypad.
- **Consistent blank alarm labels:** Blank alarm labels on snooze notifications and upcoming alarm events now show **Alarm**.

### Changed
- **Clock widget sizing & spacing:** Switched the home-screen clock widget to a cleaner, lighter, taller `4×1` layout with a larger, tighter date and alarm line separated by clean spacing instead of a dot (still resizable).
- **DND volume override badge:** Keeps the icon badge neutral to match **Preferences** while coloring only the **Allow** / **On** status text.
- **Improved readability:** Slightly increased base text sizes across the app and enlarged the **Snooze** label on the ringing screen.

### Added
- **New alarm launcher shortcut:** Long-press the app icon to jump straight into creating a new alarm.

## 0.5.1-beta (versionCode 17)

### Added
- **Home-screen clock widget:** Flush-left clock with the date, a monochrome WakeTFU! bell icon, and your next alarm (showing your WakeTFU! alarm label when set, or **Set alarm** when none is active). Tap the clock for your stock clock app, the date for your calendar, or the alarm to open WakeTFU!.

### Changed
- **First-run welcome flow:** Notification permission now waits until after tapping **Get started** so it never covers the welcome screen.
- **Clearer status bar & notification icons:** Scaled up the monochrome notification icon by 15% and applied the cobalt blue accent color across ringing, upcoming, snoozed, and missed notifications.
- **Refreshed Next alarm card:** Slightly larger text, cleaner `Alarm · in ...` and `QR Code: Any` copy, and removed the redundant counter line and divider.
- **Unified cobalt branding:** Updated the dark-mode app title to cobalt blue and matched side menu icon colors to Settings.
- **Cleaner Settings layout:** Added a **Preferences** header, moved **DND volume override** under **Focus lock**, dropped **Display over other apps**, and simplified **Test alarm** and **Alarms Events** descriptions.

## 0.4.2-beta (versionCode 16)

### Changed
- **Updated package ID (`wake.tfu.alarm`):** Improves background alarm delivery on devices with strict battery-saving restrictions. Because the package ID changed, this installs alongside older beta builds — uninstall the previous beta once before switching.
- **Tighter missed-alarm window:** Alarms delayed more than 10 minutes now post a missed-alarm notification instead of ringing unexpectedly later.
- **Redesigned Every X days picker:** Compact rotating wheel (2–99 days) with tap-to-type support for 2–365 days, plus a cleaner **Start date** row with a formatted date and calendar button.

### Added
- **Delete after ringing (Once mode):** Optional toggle (off by default) to automatically remove one-time alarms after dismissal.
- **Days mode presets:** Quick **Daily**, **Weekdays**, and **Weekends** buttons above the weekday selector.
- **Smart default weekday:** Automatically highlights today when the selected time is still ahead, or tomorrow once it has passed.

### Improved
- **Code cleanup:** Removed obsolete scheduling and notification remnants from earlier beta builds.

## 0.3.7-beta (versionCode 15)

### Fixed
- **More reliable background wake-ups:** Scheduled alarms now start the ringing service directly instead of hopping through an extra receiver, improving on-time delivery while the app is in the background.

### Improved
- **Cleaner background profile:** Simplified the foreground ringing configuration and removed extra background wake flags and an unneeded system permission.
- **Upgrade cleanup:** Automatically clears older scheduled triggers when updating or re-saving an alarm so duplicates never fire.

## 0.3.6-beta (versionCode 14)

### Changed
- **Updated status bar icon:** Replaced the generic clock icon with a clean monochrome silhouette matching the WakeTFU! logo.
- **Cleaner upcoming alarm notification:** Shows **Upcoming Alarm** as the title with the label and time (or just the time when blank) underneath, and moved the reminder window to **30 minutes** before an alarm rings.
- **Consistent 12/24-hour time format:** Upcoming reminders, snooze notifications, and event timestamps now follow your app's 12/24-hour setting.
- **Shorter ringing banner text:** Displays **Tap to stop or snooze** when snooze is enabled on that alarm, or **Tap to stop** when snooze is off.
- **Wider emergency math exit placement:** The subtle calculator icon can now appear across a much wider area above and below the center controls instead of only the top and bottom edges.

### Improved
- **Stricter offline privacy:** Explicitly removes network-state access and disables automatic cloud backup in the app manifest.

## 0.3.4-beta.2 (versionCode 13)

### Added
- **1-hour upcoming alarm notification:** Shows a quiet notification 1 hour before an enabled alarm rings (or right away if scheduled less than an hour ahead). It stays informational so your 1-hour alarm lock stays intact.
- **Active snooze notification with Cancel:** Snoozing an alarm now displays a clear notification showing when it will ring again, with a **Cancel snooze** button right inside the notification.
- **Device & background summary in Alarms Events:** Added a quick status header showing battery, standby, and alert settings to make troubleshooting delayed alarms easier.

### Changed
- **Smarter ringing presentation:** When your phone is unlocked and in use, alarms now ring with a tappable banner instead of taking over your screen; when locked or screen-off, the full-screen alarm opens automatically.
- **Display over other apps is clearly optional:** Optional helper permissions are now labeled **Optional** and excluded from the core readiness count.

### Improved
- **Alarm wake-up & icon polish:** Strengthened background wake flags for stopped-app recovery and matched the app icon bell curves to the animated logo.

## 0.3.4-beta.1 (versionCode 12)

### Fixed
- **On-time alarm delivery:** Switched scheduled alarms back to a high-priority wake-up receiver so alarms fire promptly even while your phone is idle or the screen is off.
- **Delayed alarms still ring:** Raised the late-delivery window from 10 minutes to 60 minutes so a delayed alarm still wakes you instead of being silently marked as missed.
- **Backup audible alert:** Added an emergency audible notification backup if your phone blocks starting the ringing screen in the background.
- **Upgrade cleanup & event logging:** Automatically clears older pending alarm schedules when updating and writes event log entries immediately so they are never lost if the system closes the app.

## 0.3.4-beta (versionCode 11)

### Added
- **Animated welcome screen:** On first open, a solid cobalt screen plays the animated shouting WakeTFU! face once with **Wake The F*ck Up!** and a **Get started** button straight into your alarms.
- **Manual Every X days input:** Tap the number between **−** and **+** to clear and type any interval from 2 to 365 days smoothly.

### Improved
- **More reliable screen wake-up:** Added a brief screen wake-up pulse and paired lock-screen window flags when an alarm begins ringing so more phones turn the display on promptly.
- **One-tap unrestricted battery prompt:** Tapping **Battery & background** in Settings now opens Android's direct allow prompt first, with a fallback to the full battery settings list if needed.

## 0.3.2-pre (versionCode 10)

### Changed
- **Clearer light-mode contrast:** Gave the **Next alarm** card and active side menu highlight a richer cobalt tint on a cleaner drawer background, softened active alarm cards slightly lighter to sit cleanly between **Next alarm** and inactive cards, and gave dark-mode active cards a subtle cobalt lift.
- **Improved long-press bottom sheet:** Crisp contrasting action rows, a clearer time pill header, and matching cobalt icon circles for **Skip next alarm** and **Copy alarm** while keeping **Delete alarm** red.
- **Active alarm counter:** Replaced **Hold for options** next to **Your alarms** with a quick `• #/# active` count.
- **Two-tap Back and X navigation:** On **QR Codes** or **Settings**, the first tap on **X** or Back opens the side menu over that tab with its title highlighted. A second tap on **X** or Back returns to **Alarms** with the menu closed, while tapping the dimmed area closes the menu and stays on your tab.

## 0.3.1-pre (versionCode 9)

### Improved
- **More reliable wake-ups:** Scheduled alarms now start the ringing service directly instead of hopping through an extra broadcast, reducing delays on locked and idle phones.
- **Direct Boot support:** Alarms, saved QR codes, settings, and event logs now live in device-protected storage so alarms can work even before unlocking after a restart. Existing data moves over automatically the first time you open the app unlocked.
- **Timing checks & missed-alarm alerts:** If an alarm triggers slightly early (within 5 seconds), the app waits for the exact time before ringing. If it arrives more than 10 minutes late, you get a missed-alarm notification.
- **Stronger restart handling:** Reschedules alarms reliably after reboots, quick boots, date changes, and time zone updates.
- **Cleaner cancellation:** Editing, disabling, or deleting an alarm cleanly clears any pending system schedule.

### Changed
- **Smarter Permissions list:** **Exact alarms** only appears on Android 12–12L and **Full-screen alarms** only appears on Android 14+, hiding options that cannot be toggled on your Android version.
- **Lock-screen alerts shortcut:** Added a quick link straight to the ringing notification channel so you can make sure lock-screen alerts stay enabled.
- **Auto start moved to Permissions:** Moved and renamed **Auto start** inside the **Permissions** group (labeled **Open** since Android cannot read its toggle state).
- **Clearer permission icons & copy:** Kept each row's original icon and turned only its circular background green when allowed, with a clearer description for **Display over other apps**.
- **Simpler Theme header:** Shortened **Theme mode** to **Theme** and removed the extra subtext.
- **Side menu polish:** Closing out of **QR Codes** or **Settings** keeps that screen open behind the side menu with the right item highlighted. In light mode, the **WakeTFU!** header and side menu links use cobalt blue.

## 0.2.5-pre (versionCode 8)

### Fixed
- **Locked-screen alarm reliability:** Kept the wake lock active while starting the alarm screen and marked the ringing screen to appear over the lock screen.
- **Extra background options:** Added optional **Display over other apps** status and an **Auto start** shortcut for devices with stricter background limits.
- **More helpful Alarms Events:** Increased log history from 12 to 30 entries, added screen lock state notes, and listed your active WakeTFU! alarms right beneath the system's next alarm.

### Changed
- **Nunito font:** Switched the app to the soft, rounded **Nunito** typeface for easier reading.
- **Next alarm clock emblem:** Added the clock badge to the top-right corner of the **Next alarm** card.
- **Bottom sheet alignment:** Moved long-press action icons to the left with cleaner spacing while keeping inline delete confirmation.

## 0.2.4-pre (versionCode 7)

### Fixed
- **Alarm scheduling reliability:** Re-synced enabled alarms on app launch, registered alarms as true alarm-clock events with error logging, and added an audible fallback notification.
- **Old one-time alarm dates:** Editing or re-enabling a past **Once** alarm now schedules for today when the time is still ahead instead of jumping to tomorrow.
- **Ringing & scanner safety:** Stopped paused timers from restarting audio after dismissal, preserved label and vibration on snooze, and smoothed out QR camera scanning.

### Changed
- **Cobalt blue design:** Introduced the cobalt blue light and dark themes with grouped rounded cards.
- **Minimal alarm cards & bottom sheet:** Simplified alarm cards and moved edit actions into a long-press bottom sheet with inline delete confirmation.
- **1-hour alarm lock:** Alarms due within 60 minutes now require QR scan or emergency exit verification before changes.
- **Settings refresh:** Added **Permissions**, moved **Test alarm** into Settings, and renamed **Alarms Events** with a scrollable log showing which app owns Android's next alarm.
- **Lighter QR scanner overlay:** Softened the tint and updated the guide frame to rounded corner brackets.
