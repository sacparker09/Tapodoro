<p align="center">
  <img src="docs/icon.png" width="120" style="border-radius: 24px" />
</p>

<h1 align="center">Tapodoro</h1>

<p align="center">
  <strong>Focus rounds with real-world friction.</strong>
</p>

<p align="center">
  Pick a focus length, start a round, and the apps that pull you away stay blocked until it ends. Want out early? Your NFC tag or printed QR code is across the room, and getting up for it is usually enough to change your mind. Every finished round adds sauce to the sugo pot; the long break is served as a plate of pasta.
</p>

<p align="center">
  <a href="https://github.com/sacparker09/Tapodoro/releases/latest">
    <img src="https://img.shields.io/github/v/release/sacparker09/Tapodoro?label=Download&logo=android&color=00C27A" />
  </a>
</p>

<p align="center">Android 7.0+ &nbsp;·&nbsp; Apache 2.0 &nbsp;·&nbsp; Free, no account, no tracking &nbsp;·&nbsp; English · Español · Italiano · 日本語</p>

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

**Focus**
- **🍅 Focus cycle** — Focus for 15–60 minutes, then a short break starts on its own. When it ends, your phone (and watch) buzz every 30 seconds until you start the next round, and the countdown runs on below zero. A long break after every few rounds, with a nudge a minute before each break ends.
- **🏷️ Round labels** — Work, Study, Homework, Chores or your own, each with a colour. Their time adds up on the Today card and in Reports.
- **🎯 Weekly goal and streak** — Rounds this week against your goal, and how many days in a row you've focused.
- **🧑‍💼 Work shift breaks** (optional) — Start a shift and rest and meal breaks take the place of the usual break when they're due: presets for California, Washington, Oregon, the UK, Germany and Spain, or your own rules. Reminders if you're not running rounds. A reminder, not legal advice.
- **🔕 Do Not Disturb during rounds** (optional) — Priority-only while a round runs, back on for breaks. Never overrides Do Not Disturb you turned on yourself.

**Blocking with friction**
- **🔒 Block any app** — Calls, alarms, the camera and Tapodoro itself are never blocked, even if they're on the list.
- **🛡️ Focus cover** — A full-screen countdown over everything except the few apps you allow.
- **🔐 Strict mode** — A round can only be stopped by scanning with Tapodoro open. Scanning on a block screen unlocks just that app, briefly.
- **☕ Pauses** — A limited number of short pauses per round (0–5).
- **🚨 Emergency hold** — Lost your tag? Hold for 30 seconds to 3 minutes to stop. Works with TalkBack too.

**Tags and codes**
- **📡 NFC tags** — Tap to start or stop. A tag can carry its own focus length, breaks and label. One tag works on every phone in the house.
- **📷 QR codes** — Make one, print it, and share it with the household: other phones add it once and then accept it too.

**Progress**
- **📊 Reports** — Focus time per day or month (up to a year), time per label, and which blocked apps you tried to open. Export everything as a CSV file.
- **🧱 Quick Settings tile and home-screen widget** — Start a round or see the countdown without opening the app.

**Everything else**
- **⏰ Scheduled blocking** — Sessions start (and optionally stop) on the days and times you choose.
- **🤖 Automation** — Opt-in broadcasts for Tasker, MacroDroid or Samsung Routines.
- **🔁 Survives restarts** — A reboot or an app update mid-round picks right back up.
- **♿ Accessible** — Every control works with TalkBack and Voice Access.
- **🌍 Four languages** — English, Spanish, Italian and Japanese.
- **🔓 Private and open** — No account, no ads, no internet access: everything stays on your phone. Free and open source.

---

## 🚀 Getting Started

1. **Install** — Download the APK from the [latest release](https://github.com/sacparker09/Tapodoro/releases/latest).
2. **First run** — Tapodoro walks you through the two permissions it needs (Usage access and Display over other apps), the apps to allow (everything else is blocked during a round), and making a key.
3. **Make a key** — Write an NFC tag or create a QR code, and keep it somewhere you have to get up for.
4. **Start a round** — Pick a length and a label and tap **Start Focus**.

> **Samsung, Xiaomi, OnePlus and similar phones** can put apps to sleep to save battery, which can stop blocking mid-round. Tapodoro shows a one-time tip; in **App info → Battery**, choose **Unrestricted**.

### NFC Tags

Any NDEF-compatible NFC tag works (NTAG213, 215 or 216). Low-profile sticker tags blend in anywhere, and a pack of 10 is a few dollars.

1. Open **Settings → Write NFC Tag**. Optionally give the tag its own focus length, breaks and label
2. Hold your tag to the back of your phone
3. Put the tag somewhere that adds friction (not next to your phone)

### QR Code

1. Open **Settings → Create QR Code**. Like an NFC tag, the code can carry a focus length, break lengths and a label, or leave them to each phone
2. Tap **Share or print**
3. Put it somewhere that requires getting up — another room, a drawer, the fridge door

**Sharing a code in the house:** each phone's codes carry a random household key, so a code can't be made up by someone else. To use the same printed code on another phone, open **Settings → Read QR Code** there and add it (not possible during a session). **Settings → QR Codes This Phone Accepts** lists the codes a phone accepts; remove one, or make a new code for your phone if a printed one gets out.

> **Upgrading from before v1.5.0?** Codes from those versions used one shared code that no longer works. Make a new one.

### Strict Mode

Enable **Settings → Strict Mode** and a running session can only be stopped by opening Tapodoro first, then scanning your tag or QR code. Scanning on a block screen unlocks just that one app for a limited time (1–30 minutes). Combine with zero pauses and the longest emergency hold for maximum friction.

### Work Shift Breaks

Enable **Settings → Work Shift → Work shift breaks**, pick a preset or set your own rest and main breaks, then tap **Start work shift** on the main screen. When a round ends and a break is due, that break becomes the rest or meal; if finishing the current round would make one late, **Take your break now** appears. Shift time and breaks taken show up in Reports and the CSV export. The presets are common rules as a starting point, not legal advice: your employer provides your breaks.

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

In Tasker: **System → Send Intent** with Action `io.github.sacparker09.tapodoro.SCHEDULE_START` (or `SCHEDULE_STOP`), Package `io.github.sacparker09.tapodoro`, Class `io.github.sacparker09.tapodoro.ScheduleReceiver`, Target `Broadcast Receiver`. External triggers are ignored unless the toggle is on.

---

## 🏗️ Architecture

Built entirely in Kotlin with Jetpack Compose.

| Component | Purpose |
|---|---|
| `AppMonitoringService` | Foreground service during a round: checks the app in front every second (less often with the screen off) and blocks or covers it |
| `SessionCover` | The full-screen focus cover over everything except allowed apps |
| `BlockingActivity` | The block screen shown over a blocked app |
| `SessionEndActivity` | The break screen between rounds |
| `FocusCycle`, `FocusRestart` | Round counting, short and long breaks, and starting the next round |
| `WorkShift`, `ShiftReminders` | Work-shift rest and meal breaks, and their reminders |
| `FocusDnd` | Optional Do Not Disturb during rounds |
| `FocusStats`, `ReportsActivity` | History kept on the phone, Reports and the CSV export |
| `NfcTags`, `NfcWriteActivity`, `NfcReadActivity` | NFC tags and their settings |
| `QrCodes`, `QrCodeActivity`, `QrReadActivity` | Household QR codes |
| `FocusTileService`, `TapodoroWidget` | Quick Settings tile and home-screen widget |
| `BootCompletedReceiver` | Picks a round, break or schedule back up after a reboot or app update |

**Stack:** Jetpack Compose · Material 3 · Room · Kotlin Coroutines · ZXing · Coil

**Tests:** unit tests (`./gradlew testDebugUnitTest`) and on-device tests that run the real app on an emulator (`./gradlew connectedDebugAndroidTest`). Both run on every push.

---

## 🤝 Contributing

Contributions are welcome, including translations: copy `app/src/main/res/values/strings.xml` to `values-xx/` and translate.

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
