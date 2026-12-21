# WakeTFU!

**The alarm that actually gets you out of bed.**

No accounts. No ads. No tracking. No internet. Just max volume, a QR code, and a morning you won't sleep through.

---

## Why WakeTFU!?

If you've ever muted an alarm in your sleep and woke up two hours late, WakeTFU! is built for you. It keeps things dead simple — and stubbornly effective.

### Highlights

- **Always max volume** — When an alarm rings, WakeTFU! turns alarm volume all the way up to 100% and keeps the volume buttons from quieting it. Once you actually dismiss the alarm, your previous volume comes right back. *(Optional Do Not Disturb access lets it break through strict Total Silence mode.)*
- **Scan to stop** — Every alarm requires scanning a QR code to turn off. Put one in the bathroom, by the coffee maker, or choose **Any scannable QR code** when you're traveling.
- **1-minute pause while you act** — Tap **Stop** to open the scanner (or tap the emergency exit icon) and the ringing pauses for 60 seconds so you can scan or think in peace. Take too long or hit Back, and it starts ringing again at full volume.
- **Sneaky emergency math exit** — Locked out of your QR code? Set **Easy**, **Medium**, or **Hard** per alarm (or **None** for zero mercy). A small, low-key calculator icon pops up immediately at a random safe spot on the ringing screen.
- **Snooze stays optional** — Still want a quick safety net on rough mornings? Snooze is right there whenever you turn it on for an alarm.
- **Repeat every X days** — Great for shift work, alternate-day routines, or anything a weekly schedule can't handle. One-time and specific-day alarms work too.
- **Simple, modern feel** — Spin a smooth digital wheel clock to pick your time, switch between **System**, **Light**, and **Dark** themes, and enjoy fluid, snappy animations with no cluttered bottom bar.

---

## Privacy First

WakeTFU! is built to live quietly on your phone and never phone home.

- **100% offline** — The app doesn't even ask for internet access.
- **No accounts, no ads, no tracking** — Zero analytics, crash trackers, or cloud sync.
- **On-device camera only** — QR scanning runs locally using open-source ZXing. Camera frames are never recorded, stored, or uploaded.
- **Your data stays yours** — Every alarm, saved QR code, and preference lives only on your device.
- **Open source & F-Droid ready** — Built entirely with open-source libraries, MIT licensed, and includes store metadata for F-Droid.

### Permissions explained

| Permission | Why it's needed |
| --- | --- |
| Camera | Scans QR codes on-device to stop alarms (never saved or sent anywhere). |
| Exact alarms | Fires alarms right on time, even when your phone is asleep. |
| Full-screen & Notifications | Shows the ringing screen right over your lock screen. |
| Vibrate & Wake lock | Keeps your phone awake and vibrating while an alarm goes off. |
| Run after restart | Automatically puts your alarms back in place if you reboot. |
| Do Not Disturb access *(optional)* | Lets alarms ring at full volume even in strict *Total Silence* mode. |

---

## Download & Build

- **Version:** `0.3.1-pre` (pre-release)
- **Package ID:** `com.waketfu`
- **License:** [MIT](LICENSE)

### Build automatically on GitHub

1. Upload the files in this folder to a new GitHub repository (keep `.github/workflows/build-apk.yml`).
2. Add your persistent release signing secrets in GitHub (**Settings → Secrets and variables → Actions**):
   - `ANDROID_KEYSTORE_BASE64`
   - `ANDROID_KEYSTORE_PASSWORD`
   - `ANDROID_KEY_ALIAS`
   - `ANDROID_KEY_PASSWORD`
   *(Using the same keystore lets every future release install cleanly on top of the previous one and keeps all your alarms & QR codes.)*
3. Push to `main` (or run manually in **Actions**) and download **`WakeTFU-v0.3.1-pre.apk`** from **Artifacts**.
4. To publish a GitHub **Pre-release** or **Release** automatically, tag a version:
   ```bash
   git tag v0.3.1-pre   # tags containing '-' publish as a GitHub Pre-release
   git push origin v0.3.1-pre

   # Later, once tested (bump versionName & versionCode first):
   git tag v0.3.1       # publishes as a full Release (detected as newer by Obtainium)
   git push origin v0.3.1
   ```

### F-Droid submission checklist

Already included in this repo:
- Pure open-source QR scanning (powered by ZXing — no proprietary Google libraries)
- `LICENSE` file (MIT)
- `dependenciesInfo` disabled in Gradle for clean, reproducible builds
- Store metadata & `512×512` `icon.png` in `fastlane/metadata/android/en-US/`
- Adaptive & monochrome launcher icons in `res/drawable/` and `res/mipmap-anydpi-v26/`

Before submitting to F-Droid, add phone screenshots under `fastlane/metadata/android/en-US/images/phoneScreenshots/`, create a signed Git tag (e.g. `v0.1.5`), and follow the [F-Droid inclusion guide](https://f-droid.org/docs/Submitting_to_F-Droid_Quick_Start_Guide/).
