<p align="center">
  <img src="docs/icon.png" width="120" style="border-radius: 24px" />
</p>

<h1 align="center">Tapodoro</h1>

<p align="center">
  <strong>Block distracting apps — the physical way.</strong>
</p>

<p align="center">
  Tapodoro makes you earn your screen time back. Start a focus session and your chosen apps are locked — the only way out is scanning an NFC tag or QR code you've placed somewhere inconvenient. No digital bypass. No "just this once."
</p>

<p align="center">
  <a href="https://github.com/sacparker09/Tapodoro/releases/latest">
    <img src="https://img.shields.io/github/v/release/sacparker09/Tapodoro?label=Download&logo=android&color=00C27A" />
  </a>
</p>

<p align="center">Android 7.0+ &nbsp;·&nbsp; Apache 2.0 &nbsp;·&nbsp; Free, no subscription</p>

---

<p align="center">
  <img src="docs/screenshots/screenshot_01_main_inactive.png" width="28%" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/screenshot_02_main_active.png" width="28%" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/screenshot_04_blocking_screen.png" width="28%" />
</p>

<p align="center">
  <img src="docs/screenshots/screenshot_03_app_selection.png" width="28%" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/screenshot_05_focus_break.png" width="28%" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/screenshot_06_qr_code.png" width="28%" />
</p>

<p align="center">
  <img src="docs/screenshots/screenshot_07_nfc_write.png" width="28%" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/screenshot_08_reports.png" width="28%" />
</p>

---

## ✨ Features

- **🏷️ NFC Tag Support** — Write Tapodoro's token to any NDEF-compatible tag (NTAG213/215/216, under $1 each). Tap to toggle a session.
- **📷 QR Code Support** — Generate a QR code in-app and print it. Hide it somewhere that requires real effort to reach. Every install gets its own unique code.
- **🔐 Strict Mode** — Sessions can only be stopped by scanning with Tapodoro open. Scanning on a block screen grants a short timed unlock for that one app instead of ending the session.
- **🔒 Block Any App** — Choose any launchable app on your device. Critical system apps (dialer, camera, settings, launcher) are permanently excluded so you can't lock yourself out.
- **☕ Smart Breaks** — Take five-minute breaks without ending the session. Choose how many per session (0–5) in Settings.
- **🔁 Boot Persistence** — If your device restarts mid-session, Tapodoro picks right back up.
- **🚨 Emergency Override** — Lost your tag? A hold-to-stop last resort. Hold for 30 seconds, 1, 2 or 3 minutes. Always available, so nobody gets locked out.
- **⏰ Scheduled Blocking** — Sessions start (and optionally stop) automatically on the days and times you choose.
- **🤖 Automation Ready** — Opt-in broadcast actions let Tasker, MacroDroid, or Samsung Routines start and stop sessions.
- **📊 Attempt Counter** — See how many times you tried to open a blocked app. Accountability you can't ignore.
- **⚡ App Shortcut** — Long-press the Tapodoro icon to start a session instantly.
- **🔓 Open Source** — Every line of code is on GitHub. No black boxes, ever.
- **🆓 Completely Free** — No subscription, no in-app purchases, no tracking, no cloud.

---

## 🚀 Getting Started

1. **Install** — Download the APK from the [latest release](https://github.com/sacparker09/Tapodoro/releases/latest) and install it.
2. **Grant permissions** — Usage Access and Display Over Other Apps are required. Tapodoro will prompt you.
3. **Pick your apps** — Open **Settings → Manage Blocked Apps** and select the apps you want to block.
4. **Set up your unlock method** — Write an NFC tag in-app, or generate a QR code and print it.
5. **Start a session** — Tap **Start Focus** and put the tag somewhere out of arm's reach.

### NFC Tags

Any NDEF-compatible NFC tag works (NTAG213, 215 or 216). Low-profile adhesive sticker tags blend in wherever you put them, and a pack of 10 is a few dollars.

1. Open **Settings → Write NFC Tag**
2. Hold your tag to the back of your phone
3. Done — place the tag somewhere that adds friction (not next to your phone)

### QR Code

1. Open **Settings → Create QR Code**. Like an NFC tag, the code can carry a focus length, break lengths and a label, or leave them to each phone
2. Tap **Share or print**
3. Put it somewhere that requires getting up — another room, your wallet, your desk drawer

**Sharing a code in the house:** each phone's codes carry a random household key, so a code can't be made up by someone else. To use the same printed code on another phone, open **Settings → Read QR Code** there and add it (not possible during a session). After that, scanning it starts or stops a focus on that phone too. **Settings → QR Codes This Phone Accepts** lists the codes a phone accepts; remove one, or make a new code for your phone if a printed one gets out.

> **Upgrading from before v1.5.0?** Codes from those versions used one shared code that no longer works. Make a new one. Codes printed since then keep working on the phone that made them.

### Strict Mode

Enable **Settings → Strict Mode** and a running session can only be stopped by opening Tapodoro first, then scanning your tag or QR code. Scanning on a block screen doesn't end the session — it unlocks just that one app for a limited time (1–30 minutes, your choice). Combine with zero pauses and the longest (3-minute) emergency hold for maximum friction.

### Scheduled Blocking

Open **Settings → Scheduled Blocking** to start sessions automatically — pick a start time, an optional auto-stop time, and the days of the week. Overnight windows (e.g. 22:00–07:00) work, and schedules survive reboots.

### Automation (Tasker, MacroDroid, Samsung Routines)

Enable **Settings → Allow automation apps**, then have your automation app send a broadcast:

```
# Start a session
am broadcast -n io.github.sacparker09.tapodoro/.ScheduleReceiver -a io.github.sacparker09.tapodoro.SCHEDULE_START

# Stop a session
am broadcast -n io.github.sacparker09.tapodoro/.ScheduleReceiver -a io.github.sacparker09.tapodoro.SCHEDULE_STOP
```

In Tasker: **System → Send Intent** with Action `io.github.sacparker09.tapodoro.SCHEDULE_START` (or `SCHEDULE_STOP`), Package `io.github.sacparker09.tapodoro`, Class `io.github.sacparker09.tapodoro.ScheduleReceiver`, Target `Broadcast Receiver`. This opens up location-based blocking, calendar-triggered sessions, and similar automations. External triggers are ignored unless the toggle is on.

---

## 🏗️ Architecture

Built entirely in Kotlin using modern Android development practices.

| Component | Purpose |
|---|---|
| `AppMonitoringService` | Foreground service — polls the foreground app every second, launches `BlockingActivity` on a match |
| `BlockingActivity` | Full-screen overlay shown when a blocked app is detected |
| `AppSelectionActivity` | Lets users pick which apps to block |
| `NfcHandlerActivity` | Toggles the service when a Tapodoro NFC tag is scanned |
| `NfcWriteActivity` | Writes Tapodoro's NDEF record to an NFC tag |
| `QrCodeActivity` | Generates and displays the unlock QR code |
| `BootCompletedReceiver` | Restarts the service after device reboot if a session was active |

**Stack:** Jetpack Compose · Material 3 · Room · Kotlin Coroutines · ZXing · Coil

---

## 🤝 Contributing

Contributions are welcome.

1. Fork the repo
2. Create a feature branch
3. Commit your changes
4. Open a Pull Request

---

## 📄 License

Apache 2.0 — see [LICENSE](LICENSE) and [NOTICE](NOTICE) for details.

## 🙏 Credits

Tapodoro is a fork of [TapBlok](https://github.com/cajdata/TapBlok) by Chris Johnson, used and modified under the Apache License 2.0. TapBlok is the original author's project; Tapodoro is independent of it and not endorsed by its author.

## ™️ Trademark Notice

Tapodoro is an independent app and is not affiliated with, associated with, or endorsed by Francesco Cirillo. Pomodoro Technique® and Pomodoro® are registered trademarks of Francesco Cirillo.
