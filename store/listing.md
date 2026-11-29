# Google Play listing: Tapodoro 2.0.0

Everything to paste into Play Console, plus the answers for its forms. Keep the word
"Pomodoro" out of the listing (title, descriptions and screenshots): it's Francesco
Cirillo's registered trademark.

Translations of the store text: `listing-es.md` (Spanish), `listing-it.md` (Italian) and
`listing-ja.md` (Japanese), for Store listing → Manage translations. The app itself is in all
four languages, and so are the screenshots (see Graphics).

## Store listing

**App name** (30 max)

```
Tapodoro: Focus & App Blocker
```

**Short description** (80 max)

```
Focus rounds that block distracting apps. Start with an NFC tag or QR code.
```

**Full description** (4000 max)

```
Tapodoro helps you focus by putting real-world friction between you and your distractions.

Pick a focus length, start a round, and the apps you've chosen stay blocked until it ends. Want out early? Your NFC tag or printed QR code is somewhere else in the room, and walking over to it is usually enough to change your mind.

FOCUS ROUNDS AND BREAKS
• Focus for 15 to 60 minutes, then a short break starts on its own, then the next round
• A long break after every few rounds, with a nudge a minute before each break ends
• Label rounds (Work, Study, Homework, Chores, or your own) to see where the time goes
• Watch the sugo pot fill with every round, and get a plate of pasta when the long break is served
• Work shift breaks (optional): rests and meal breaks at the times your job sets, from presets such as California, the UK or Germany, or your own

BLOCKING WITH FRICTION
• Choose which apps to block; calls, alarms, the camera and your chosen apps stay available
• A full-screen cover keeps blocked apps out of reach during a round
• Strict mode: stopping a round means opening Tapodoro and scanning your tag
• A limited number of short pauses per round, and an emergency hold-to-stop button
• Do Not Disturb during rounds (optional), back on for breaks

NFC TAGS AND QR CODES
• Tap an NFC tag to start a round; the tag can carry its own focus length, breaks and label
• One tag works on every phone in the house
• Create a QR code, print it, and share it with the household

SEE YOUR PROGRESS
• Today's rounds, focus time and streak on the main screen
• Reports: focus time per day or month (up to a year), time per label, and which blocked apps you tried to open
• Export your history as a CSV file

PRIVATE BY DESIGN
• No account, no ads, no tracking
• Tapodoro has no internet access: everything stays on your phone
• Free and open source (Apache 2.0)

IN YOUR LANGUAGE
• English, Español, Italiano and 日本語
• Works with TalkBack and other screen readers

Permissions: Tapodoro needs usage access (to see which app is open during a round) and display over other apps (to show the block screen). The camera is used only to scan Tapodoro QR codes.

Tapodoro is an independent app and is not affiliated with, associated with, or endorsed by Francesco Cirillo. Pomodoro Technique® and Pomodoro® are registered trademarks of Francesco Cirillo.
```

**Category:** Productivity
**Tags:** Productivity, Time management, Focus (pick the closest offered)
**Website:** https://sacparker09.github.io/Tapodoro/
**Email:** your developer contact email (shown publicly on the listing)
**Privacy policy:** https://sacparker09.github.io/Tapodoro/privacy.html

## Graphics

| Asset | File | Spec |
|---|---|---|
| App icon | `docs/icon.png` | 512 × 512 PNG |
| Feature graphic | `docs/feature_graphic.png` | 1024 × 500 |
| Phone screenshots (English) | `store/screenshots/01_start.png` … `08_shift.png` (8) | 1080 × 1920 (Play allows at most 2:1) |
| Phone screenshots (es, it, ja) | `store/screenshots/es/`, `it/`, `ja/` (7 each; no NFC screen) | 1080 × 1920; add them under each translation |

## Release notes (2.0.0)

```
Tapodoro 2.0
• Focus rounds with automatic short and long breaks
• NFC tags and QR codes can carry their own focus settings
• Share one QR code with everyone in the house
• Round labels, Reports and a daily streak
• Distraction log: which blocked apps you tried to open
• Blocked apps stay blocked even behind permission pop-ups
• Work shift breaks, Do Not Disturb during rounds
• 12-month reports and CSV export
• Spanish, Italian and Japanese
```

## App content (Policy → App content)

**Privacy policy:** https://sacparker09.github.io/Tapodoro/privacy.html (GitHub Pages must be on)

**Ads:** No, the app doesn't contain ads.

**App access:** All functionality is available without special access (no login). If asked
for notes: "No account needed. On first launch, grant Usage access and Display over other
apps when prompted. Start a round from the main screen; NFC tags and QR codes are optional."

**Content rating (IARC questionnaire):** Category: Utility, Productivity, Communication or
other. Answer No to violence, sexuality, language, controlled substances, gambling,
user-to-user communication, sharing location and digital purchases. Expected rating:
Everyone / PEGI 3.

**Target audience:** 13 and over (13–15, 16–17, 18+). Including under-13s brings in the
Families policy requirements; the app works for younger children, but listing them isn't
needed.

**Data safety:**
- Does your app collect or share any of the required user data types? **No.**
- (There's no internet permission, so nothing can leave the device. Data kept on the device
  only doesn't count as "collected".)

**Government app:** No. **Financial features:** None. **Health:** No. **News:** No.

## Permission declarations

**Foreground service (special use)** — Play Console asks for a description and may ask for a
short video:

```
Tapodoro is a focus timer and app blocker. During a focus round the user starts, a
foreground service checks once a second which app is in front (via usage access) and shows
a block screen over apps the user chose to block. It runs only for the length of the round,
shows an ongoing countdown notification the whole time, and stops when the round ends or the
user stops it. No existing foreground service type covers app blocking.
```

Video idea (screen recording, under 30 s): start a round, open a blocked app, show the block
screen and the countdown notification, end the round.

**Exact alarms (USE_EXACT_ALARM)** — declare the app as a **timer app**:

```
Tapodoro is a focus timer. Exact alarms end each focus round on time, start the next round
when a break ends, give a one-minute warning before a break ends, and start scheduled focus
sessions at the time the user set. Late alarms would end rounds and breaks at the wrong time.
```

If Play rejects USE_EXACT_ALARM, the fallback is SCHEDULE_EXACT_ALARM with an in-app prompt
to allow "Alarms & reminders" (a code change).

**Usage access (PACKAGE_USAGE_STATS):** no Play Console form, but reviewers read the
description: the full description above explains it.

## Release checklist

1. **Developer account:** Play Console, one-time US$25, identity verification. New personal
   accounts must run a **closed test with at least 12 testers opted in for 14 days** in a row
   before production is unlocked, so start that early.
2. **Upload key:** create it once (see below) and back it up somewhere safe. Enrol in Play
   App Signing when creating the app (the default).
3. **Build:** `./gradlew bundleRelease` → `app/build/outputs/bundle/release/app-release.aab`.
4. **GitHub Pages:** turn on (Settings → Pages → `main` / `docs`) so the privacy policy URL works.
5. **Create the app** in Play Console: name, default language English (US), App, Free.
6. Fill in **App content** and **Store listing** from this file; upload graphics.
7. **Closed testing** track: upload the AAB, add 12+ testers (email list or Google Group),
   release, wait 14 days.
8. Apply for **production access**, then promote the release.

### Creating the upload key

Run in a terminal, choosing your own passwords when prompted (don't paste them anywhere):

```
"C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore "%USERPROFILE%\keys\tapodoro-upload.jks" -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

Then add to `local.properties` (it's git-ignored, never commit it):

```
RELEASE_STORE_FILE=C:/Users/<you>/keys/tapodoro-upload.jks
RELEASE_STORE_PASSWORD=<store password>
RELEASE_KEY_ALIAS=upload
RELEASE_KEY_PASSWORD=<key password>
```
