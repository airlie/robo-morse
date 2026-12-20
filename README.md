# Robo Morse

An Android app for learning Morse code (CW) by ear, built around the methods that
serious CW training groups use, with an adaptive engine that spends more time on
what you find hard and less on what you've mastered.

There is also a [web version](https://airlie.github.io/robo-morse/), built from the same code, that runs in a recent browser.
It has everything except daily reminders and Listen along with the screen locked, and
keeps your progress in the browser (Settings → Back up moves it between the two).

<p>
  <img src="docs/screenshots/welcome.png" width="200" alt="Welcome screen">
  <img src="docs/screenshots/home.png" width="200" alt="Home screen with daily goal, streak and the listening and sending modes">
  <img src="docs/screenshots/lesson.png" width="200" alt="Koch lesson showing results for a group">
  <img src="docs/screenshots/sending.png" width="200" alt="Free sending with paddle, decoder and rhythm score">
</p>

## Why another Morse app?

Most of what works in Morse training is well established. The clubs that turn out
competent operators (Long Island CW Club, CW Academy, LCWO and others) agree on the
basics, and learning research explains why they work. Robo Morse puts those basics
in one place and adds an engine that adapts to the learner.

| Principle | What the app does | Basis |
|---|---|---|
| Learn by sound | Receive training is sound only: no dot-dash charts or mnemonics | Koch (1936); club consensus |
| Fast characters from day one | Characters at 20 WPM; extra Farnsworth spacing between them, reduced as you improve | Avoids counting dits and the ~10 WPM plateau |
| Koch method | Start with two characters; add one only after sustained accuracy of 90% or more | Koch; LCWO; LICW |
| Instant recognition | Response time counts toward mastery, not just accuracy | CW Academy; Morse Code Ninja |
| Retrieval practice | Every drill is a recall test with immediate feedback | Roediger & Karpicke (2006) |
| Spaced, short sessions | Daily goals, a "done for today" point, spaced review of each character | Cepeda et al. (2006) |
| Desirable difficulty | Selection keeps accuracy near 85% | Wilson et al. (2019) |

The motivation features (character map, goals, forgiving streaks, breathers) reward
real skill rather than time spent, and the app tells you when to stop.

See [PLAN.md](PLAN.md) for the full design, including the evidence behind each choice.

## Features

**Receiving**
- **Koch lessons:** groups weighted toward weak characters and pairs you confuse. Groups
  start at one character and grow a step at a time (1, 2, 3, 4, then 4–5) while you're
  accurate, step back when you struggle, and drop to one at a time when a new character
  arrives, with half the picks on the new one at first. A new character is offered only
  once groups are long again. Tap a letter you've typed to change it. Includes
  introductions of new characters and between-session speed adjustment.
- **Paced groups:** within a group, the space between characters matches how long you
  usually take to type one (about your slowest quarter of recent answers), so you don't fall
  behind and have to hold letters in memory. It shrinks back to normal spacing as you get
  quicker, and is never more than 2 seconds. Very slow answers (over 3 seconds, likely a
  distraction) are left out. Characters themselves stay at full speed.
- **Mix-up drill:** mix up the same two characters 3 times in 30 answers and the lesson
  pauses for a short focused drill: hear them side by side, then just those two, one at a
  time until 7 of 8 are right, then in short groups (RKR) until 4 of 5 groups are right.
  If a whole group comes back with two letters' names swapped (RRKK typed KKRR), the lesson
  says so and plays the two side by side. A lesson opens with the same drill as a warm-up when a pair
  has been mixed up often lately, and Stats offers a drill on each of your worst pairs.
- **ICR sprint:** one character at a time, timed from the moment its sound ends, with a
  few seconds' automatic rest every 20 characters and a full breather less often.
- **Word & callsign copy:** hear a whole word, ham abbreviation or callsign and type it.
  Levels run Short words → Words → Callsigns → Mixed and follow how you're doing; misses
  are replayed and come back a few items later, and shorthand like QTH or 73 is explained.
- **Refresher:** for coming back after a break. Characters return two at a time in Koch
  order, each reintroduced with its sound and pattern, in short, slightly slower groups.
  Missed characters are always replayed. Suggested on the home screen after 5 days
  away, and offered mid-lesson if accuracy drops near guessing.
- **Head copy:** a word or phrase plays with nothing to type, then you pick it from four
  look-alike choices (for example HAS, HAD, HIS, WAS). Levels run from short words to
  contact phrases.
- **Resting a character:** on a character's page in Stats, rest it for a while. It is left out
  of lessons, ICR sprints and Listen along and doesn't hold up new characters, so you can move
  on past a stubborn mix-up and bring it back later.
- **Listen along:** hands-free and eyes-free, for when you are doing something else. Learned
  characters (one to three at a time), words, abbreviations, Q codes or prosigns play, any
  mix of them; there is a pause to name each in your head, then its name (and meaning) is
  spoken and it plays again. Weaker characters come up more often. It can also put the name
  first, for getting to know something new, or say nothing and just show the answer. It keeps
  playing with the phone locked, as a media player on the lock screen with a Stop button.
  Nothing is scored or saved.
- **Say it:** hear a character, group or word and say it out loud, as a phonetic word
  ("Kilo") or letter name, using Android's speech recognizer. Untimed and hands-free: a
  short sound tells you right or wrong, a miss is spelled out ("Kilo", then K's sound),
  and the screen stays on while you practice. The answer is also shown with each
  character's phonetic word and pattern. Needs microphone permission; on Android
  12+ recognition runs on the phone where supported, otherwise through the system speech
  service.

**On the air**
- **Callsign ladder:** a run of 25 callsigns at full speed. Each one copied makes the
  next 2 WPM faster, each miss slower; points are length × speed, and your best run is kept.
- **On-air practice:** a simulated contact, one over at a time: CQ, then report, name and
  location, then power, antenna and weather. Copy what goes in the log, check it, and see
  the whole over with its shorthand explained. Set your own callsign in Settings.
- **Accurate timing:** tones are synthesized with click-free edges, and character end
  times come from the audio clock (`AudioTimestamp`), so output latency doesn't distort
  response times.
- **Fixed-layout answer keyboard:** large keys that never move, with unlearned keys
  dimmed and timing taken from touch-down. Bluetooth keyboards work too.
- **Answer sounds:** a short rising or falling tone for right and wrong answers (can be
  turned off).
- **Easing off:** when accuracy drops late in a session, characters are spaced a little
  further apart for the rest of it, and the app suggests stopping.
- **Pacing:** adjustable gap between groups, periodic breathers, pause and automatic
  pause when interrupted, and optional replay of missed characters.
- **Sound:** pitch and volume (an even, decibel-scaled slider), and a "louder tone" option
  that rounds the tone towards a buzz so it carries in a noisy room on a phone speaker.
  The louder tone has its own button on every practice screen, for when the room gets noisy
  mid-session.
- **Adding a character early:** a new character is offered when you are ready, but a quiet
  button on a lesson's start and pause screens adds the next one sooner if you want to move on.

**Just for fun**
- **Beat the Jammer:** a small game. A rogue robot keys characters you have learned; tap
  each one before its charge fills and your robot fires it back as dits and dahs. Each
  Jammer you beat brings a tougher, faster one; three misses and it wins. Your best is kept,
  and it doesn't touch your stats.

**Sending**
- On-screen **straight key** or **iambic paddle** (Mode A/B, with dit/dah memory).
- Low-latency sidetone (about 10 ms buffer on a mid-range phone).
- **Free sending** with a live decoder that adapts to your speed.
- **Echo:** hear a character or group, then send it back.
- **Rhythm feedback:** a timeline of your marks, the dah:dit ratio and gaps compared
  with ideal timing, and a 0–100 rhythm score.

**Progress**
- A character map coloured by mastery tier (New → Learning → Solid → Instant).
- A daily goal ring, forgiving streaks (two freezes a month) and a weekly goal.
- Stats: an overview, session history chart, per-character accuracy and response time
  history, and a confusion heatmap.
- An optional daily reminder, skipped if you've already practiced.

Everything runs offline, with no account. The one exception is an update check (on by
default, off in Settings → Updates, with a "Check now" button instead): once a day it asks
GitHub for the latest release and shows it on Home if newer, sending nothing about you.
Data stays on the device unless you choose to share it: Settings → Back up or share saves all progress and settings (without your
callsign) to a JSON file and opens Android's share menu, and Restore loads such a file,
for example on a new phone.

## Building

Requirements: JDK 17 and the Android SDK (platform 37.2). Android Studio provides both.

```sh
./gradlew :morse-core:jvmTest                  # core logic unit tests
./gradlew :app:assembleDebug                   # build the APK
./gradlew :app:installDebug                    # install on a connected device
./gradlew :shared:wasmJsBrowserDevelopmentRun  # run the web app locally
./gradlew :shared:wasmJsBrowserDistribution    # web app in shared/build/dist/wasmJs/productionExecutable
```

The web app is static files: serve that folder from any web server. Publishing a GitHub
release also publishes it to GitHub Pages (the "Web app" workflow). It needs a browser
with WebAssembly garbage collection (Chrome and Edge 119+, Firefox 120+, Safari 18.2+).

Minimum Android version: 8.0 (API 26).

## Project layout

```
morse-core/   Pure Kotlin, no Android: Morse table, PARIS/Farnsworth timing, Koch
              curriculum, learner model and adaptive engine, streaks, send decoder,
              fist analysis, iambic keyer. Unit-tested. JVM and web.
shared/       The app itself, for Android and the web (Compose Multiplatform)
  ui/         Screens: onboarding, home, practice, summary, stats, settings, send
  data/       Settings, repository, storage interface
  audio/      Tone synthesis and the sound, speech and voice interfaces
  wasmJsMain/ Web: Web Audio, speech, local storage, index.html
app/          Android: Room, DataStore, AudioTrack playback, low-latency sidetone,
              speech, reminders, the Listen along service
PLAN.md       Design document and roadmap
```

## Roadmap

- Common words, Q-codes and prosigns; callsign copy; head-copy self-grading
- Games: Callsign Chase, Word Sprint, Pileup
- Saving sending results to stats; badges and personal bests
- Contest/POTA exchanges and a simulated QSO
- Band conditions (noise, fading); USB key/paddle support

## Credits and references

Method and order of characters follow the Koch method as used by
[LCWO](https://lcwo.net), with ideas from the
[Long Island CW Club](https://longislandcwclub.org) and
[CW Academy](https://cwops.org/cw-academy/). Research references are listed in
[PLAN.md](PLAN.md#15-references). This project is not affiliated with any of them.

## Use of AI

This project was built with heavy AI assistance, and it's fair to say so up front.

- **Who did what:** the design, research summary and nearly all of the code were
  written by Anthropic's Claude (via Claude Code), working from the project owner's
  goals and feedback. The owner decided what to build, tested each version on real
  phones, and asked for the changes (pacing, pause, replay behaviour and so on).
- **How it was checked:** the core logic (timing, adaptive engine, decoder, keyer,
  streaks) has unit tests, and every feature was run on an Android device before
  being committed. That doesn't make it bug-free; issues are welcome.
- **What still needs a human check:** the research claims in [PLAN.md](PLAN.md) and
  the in-app "Did you know?" facts were written from the AI's knowledge plus limited
  web searches. They haven't all been checked against primary sources yet (this is
  tracked in the code). Treat them as a starting point, not citations.
- **Commits:** commits that include AI-written code carry a `Co-Authored-By: Claude`
  trailer.

## License

[MIT](LICENSE)
