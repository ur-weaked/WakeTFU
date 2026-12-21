# WakeTFU!

**The offline QR alarm that actually gets you out of bed.**

No accounts. No ads. No tracking. No internet permission. Just full volume, a QR code, and a morning you won't sleep through.

---

## Highlights

- **Always full volume** — When an alarm rings, WakeTFU! raises alarm volume to 100% and stops the volume buttons from silencing it. Your previous volume is restored once you dismiss the alarm.
- **Scan to stop** — Every alarm stops only after scanning a QR code. Place one in the bathroom or kitchen, or pick **Any scannable QR code** when traveling.
- **1-minute pause while you act** — Tap **Stop** to open the scanner (or open the emergency math exit) and the sound pauses for 60 seconds so you can scan or solve in peace. If time runs out or you leave, ringing starts right back up.
- **Optional emergency math exit** — Locked away from your QR code? Set **Easy**, **Medium**, or **Hard** per alarm (or **None** for no shortcut) and customize equation count, operators, and mistake reset in Settings.
- **1-hour alarm lock** — Once an enabled alarm is within 60 minutes of ringing, editing, disabling, skipping, or deleting it requires scanning its QR code or completing the emergency exit.
- **Flexible schedules** — Set one-time alarms, specific weekdays, or repeating **every X days** intervals for rotating shifts and routines.
- **Snooze when you need it** — Snooze stays optional per alarm for mornings that need a backup.
- **Reliable lock-screen wake-ups** — Works even right after a reboot before the phone is unlocked (Direct Boot) and notifies you if an alarm is ever missed.
- **Soft, modern design** — Rounded **Nunito** typography, cobalt blue light and dark themes, smooth clock wheel picker, and simple navigation.

---

## Privacy First

- **100% offline** — WakeTFU! does not request internet access.
- **Zero accounts, ads, or trackers** — No analytics, crash reporting, or cloud sync.
- **On-device QR scanning** — Powered locally by open-source ZXing. Camera frames are never saved or uploaded.
- **Local storage only** — Your alarms, saved QR codes, preferences, and alarm events never leave your phone.

---

## Permissions

| Permission | Why it's needed |
| --- | --- |
| Camera | Scans QR codes on your device to stop alarms. Frames are never stored or shared. |
| Notifications | Shows the active alarm alert and missed-alarm warnings. |
| Lock-screen alerts | Opens the alarm channel settings so ringing alerts stay visible on your lock screen. |
| Exact alarms *(Android 12–12L)* | Lets alarms ring at the exact scheduled minute on Android 12 devices. Built in automatically on Android 13+. |
| Full-screen alarms *(Android 14+)* | Allows the ringing screen to launch automatically when the alarm fires. |
| Battery & background | Prevents the system from putting WakeTFU! to sleep before your alarm rings. |
| Auto start | Shortcut to your phone's background start setting so alarms can wake after long idle periods. |
| Display over other apps *(optional)* | Lets the ringing screen pop up over other apps and the lock screen. |
| Do Not Disturb access *(optional)* | Keeps alarms at full volume even in strict *Total Silence* mode. |
| Vibrate & wake lock | Keeps the phone awake and vibrating while an alarm is ringing. |
| Run after restart | Automatically restores your scheduled alarms after a reboot or time change. |

---

## Compatibility & License

- **Current version:** `0.3.2-pre` (pre-release)
- **Requires:** Android 8.0 or newer
- **Package ID:** `com.waketfu`
- **License:** [MIT](LICENSE)
