# Dobby Assistant

A private voice assistant for Android. Say "Hi Dobby" to talk, plan, remember and get things ready in other apps. Its everyday speech and language models run on the phone. An optional Mac helper does longer file work.

<p>
  <img src="docs/home-light.jpg" width="24%" alt="Home in the light theme">
  <img src="docs/home-dark.jpg" width="24%" alt="Home in the dark theme">
  <img src="docs/spaces.jpg" width="24%" alt="A water tracker in Spaces">
  <img src="docs/settings.jpg" width="24%" alt="Settings">
</p>

> **Early project.** Checked on one phone, a Galaxy S20 Ultra with Android 13. It has not had an independent security review. The wake phrase is less reliable when other people are talking.

## What it does
- **Talks:** wake phrase, back-and-forth conversation, and a listening screen that opens over the lock screen.
- **Learns your voice (optional):** a two-minute training screen adds the way you say "Hi Dobby" to the detector. It runs on the phone, and the recordings can be deleted.
- **Remembers:** learns facts you state about yourself, shows them, and forgets them when asked. It never learns from private chats.
- **Plans:** reminders that can repeat daily, on chosen weekdays, monthly or yearly, goals, trackers, lists, countdowns and a daily briefing.
- **Catches missed things (optional):** alerts before events, for messages and missed calls you have not opened, and for late tasks. Each is off until you switch it on.
- **Points out clashes:** a weekday that does not match the date, overlapping plans, or food you said you do not eat. Only while you are talking to it.
- **Researches and writes:** reads several Wikipedia articles and saves notes with sources, or drafts letters and reports, all without the Mac.
- **Helps with messages:** reads waiting notifications, suggests replies and drafts email. Nothing is sent until you tap.
- **Prepares shopping and travel:** offers a choice of apps with your search filled in where the app supports it. You order and pay there.
- **Records meetings** and picks out key points.
- **Works on files with a Mac:** documents, tables, charts, slide decks and simple web pages, with approval before anything is saved.

Speech is understood in English and Tamil. Replies are in English.

## Try saying
"Brief me" · "Remind me every Monday at 9 am to send the report" · "What did I miss?" · "I'm vegetarian" · "What do you know about me?" · "Research solar panels" · "Write a letter about a late delivery" · "What should I reply to Ravi?" · "Order biryani" · "Track water 8 glasses a day"

## Build and install
You need macOS on Apple silicon, JDK 17, `adb`, and an arm64 phone with Android 11 or later. The models and tools take several gigabytes.

```bash
export JAVA_HOME=/path/to/jdk-17
export DOBBY_DEPS="$HOME/Library/Caches/dobby-build/deps"
./prepare.sh    # once: downloads the build tools
./test.sh       # checks the phone's text rules
./build.sh      # makes Dobby.apk
./install.sh    # downloads the models, then installs on the connected phone
```

No ready-made APK is published. See [THIRD_PARTY.md](THIRD_PARTY.md) before you share one.

## Mac helper (optional)
Connect the phone by USB, then run one of these with [uv](https://docs.astral.sh/uv/):

```bash
uv run mac_review.py              # model runs on this Mac through Ollama
uv run mac_review.py --cloud      # agent work uses NVIDIA's hosted model
uv run mac_review.py --allow-web  # web pages offered, each approved on the phone
```

With `--cloud`, agent tasks, research, automations, meeting minutes and the files they read are sent to NVIDIA. File review and Ask Mac stay local. The key is read from the macOS Keychain (account `dobby`, service `dobby-nvidia-api`). Helper data is in `~/Library/Application Support/Dobby` and is not encrypted by Dobby.

Run its tests with:

```bash
uv run --no-project --with openpyxl --with python-docx --with pypdf --with defusedxml --with pytest python -m pytest -q tests
```

`export_dobby.py` can export a sales and balance snapshot from a Frappe or BrightERP site that you are allowed to access.

## Privacy
- **Internet is off until you allow it.** Search words go to Wikipedia, city names or a location rounded to about 10 km go to Open-Meteo, and headlines and exchange rates come from BBC News and Frankfurter. Pages you ask for are opened directly.
- **Notifications are read only when you ask**, for a count in the briefing, or every half hour if you switch on message alerts. Alerts show who a message is from, not what it says. Messages that mention codes or passwords are skipped by keyword, which can miss some.
- **Highlights are optional.** When on, Dobby keeps selected text from nearby speech. Tell people around you, and check the recording laws where you live.
- **Voice training recordings** stay in the app's private storage and are never exported.
- **Private chats are not saved.** Other chats can be switched off or deleted in Settings.
- Dobby cannot see or control what happens inside other apps.

## Licence
[Apache 2.0](LICENSE) for Dobby's own code. Models, voices and libraries have their own terms in [THIRD_PARTY.md](THIRD_PARTY.md). This is an independent project, not connected to the owners of any name or app it mentions.
