<div align="center">

<img src="docs/logo.svg" width="112" alt="Dobby Assistant logo">

# Dobby Assistant

**A private voice assistant for Android, with AI that runs on your phone.**

Say "Hi Dobby" to talk, plan, remember and get things ready in other apps.

[![Licence: Apache 2.0](https://img.shields.io/badge/licence-Apache%202.0-1F7A66?style=flat-square)](LICENSE)
![Android 11 or later](https://img.shields.io/badge/Android-11%2B-1F7A66?style=flat-square&logo=android&logoColor=white)
![Everyday AI runs on the phone](https://img.shields.io/badge/everyday%20AI-on%20device-E8A33D?style=flat-square)
![Status: early project](https://img.shields.io/badge/status-early%20project-6B7280?style=flat-square)

[Features](#features) · [Try saying](#try-saying) · [Quick start](#quick-start) · [Mac helper](#mac-helper) · [Privacy](#privacy) · [Contributing](#contributing)

<br>

<img src="docs/home-light.jpg" width="23%" alt="Home screen in the light theme">&nbsp;
<img src="docs/home-dark.jpg" width="23%" alt="Home screen in the dark theme">&nbsp;
<img src="docs/spaces.jpg" width="23%" alt="A water tracker in Spaces">&nbsp;
<img src="docs/settings.jpg" width="23%" alt="Settings screen">

</div>

> [!NOTE]
> **This is an early project.** It has been checked on one phone, a Galaxy S20 Ultra with Android 13, and has not had an independent security review. The wake phrase is less reliable when other people are talking.

## Why Dobby

- **On your phone:** everyday speech and language models run on the device.
- **You stay in control:** nothing is sent, ordered or paid for until you do it yourself.
- **Private by choice:** internet, alerts and highlights are off until you turn them on.

## Features

### Talk and remember

| | What it does |
|---|---|
| 🎙️ **Voice chat** | A wake phrase, back-and-forth conversation, and a listening screen that opens over the lock screen |
| 🗣️ **Voice training** | Optional. Learns how you say "Hi Dobby" in about three minutes, on the phone |
| 🧠 **Memory** | Keeps facts you tell it, shows them, and forgets them when asked. Never learns from private chats |

### Plan your day

| | What it does |
|---|---|
| ⏰ **Reminders** | Once, daily, on chosen weekdays, monthly or yearly |
| ☀️ **Daily briefing** | Weather, calendar, tasks and how many notifications are waiting |
| 🔔 **Missed things** | Optional alerts for upcoming events, unopened messages, missed calls and late tasks |
| ⚠️ **Clash checks** | Points out wrong dates, overlapping plans, and food you said you don't eat |
| 📊 **Spaces** | Goals, trackers, lists and countdowns |

### Get things done

| | What it does |
|---|---|
| 🔎 **Research** | Reads several Wikipedia articles and saves notes with sources |
| 📝 **Documents** | Drafts letters and reports on the phone |
| 💬 **Messages** | Reads waiting notifications, suggests replies and drafts email. You tap to send |
| 🛍️ **Shopping and travel** | Offers a choice of apps, with your search filled in where the app supports it. You order and pay there |
| 👥 **Meetings** | Records, transcribes and picks out key points |
| 💻 **File work** | With a Mac: documents, tables, charts, slide decks and simple web pages, approved before saving |

Dobby understands English and Tamil speech. It replies in English.

## Try saying

| For | Say |
|---|---|
| **Your day** | "Brief me" · "What did I miss?" |
| **Reminders** | "Remind me every Monday at 9 am to send the report" |
| **Memory** | "I'm vegetarian" · "What do you know about me?" |
| **Research** | "Research solar panels" |
| **Writing** | "Write a letter about a late delivery" |
| **Messages** | "What should I reply to Ravi?" |
| **Food** | "Order biryani" |
| **Habits** | "Track water 8 glasses a day" |

## How it works

```mermaid
flowchart LR
    You(["You"]) -->|voice or text| Phone["<b>Dobby on your phone</b><br/>speech, chat, memory, reminders"]
    Phone -->|"only if you allow it"| Web["Weather, Wikipedia,<br/>news, exchange rates"]
    Phone -->|"you tap to continue"| Apps["Messages, maps,<br/>shopping apps"]
    Phone <-->|"USB, optional"| Mac["<b>Mac helper</b><br/>longer file work"]
    Mac -.->|"only with --cloud"| Cloud["NVIDIA hosted model"]
```

## Quick start

**You need:** a Mac with Apple silicon, JDK 17, `adb`, and an arm64 phone with Android 11 or later. The models and tools take several gigabytes.

```bash
git clone https://github.com/shibinsp/dobby-assistant.git
cd dobby-assistant

export JAVA_HOME=/path/to/jdk-17
export DOBBY_DEPS="$HOME/Library/Caches/dobby-build/deps"

./prepare.sh    # once: downloads the build tools
./test.sh       # checks the phone's text rules
./build.sh      # makes Dobby.apk
./install.sh    # downloads the models, then installs on the connected phone
```

> [!IMPORTANT]
> There is no ready-made APK. Read [THIRD_PARTY.md](THIRD_PARTY.md) before you share one you built, because some parts have stricter licences.

## Mac helper

Optional, for longer work on files. Connect the phone by USB, then run one of these with [uv](https://docs.astral.sh/uv/):

| Command | What it does |
|---|---|
| `uv run mac_review.py` | Runs the model on this Mac through Ollama |
| `uv run mac_review.py --cloud` | Uses NVIDIA's hosted model for agent work |
| `uv run mac_review.py --allow-web` | Offers web pages, each approved on the phone |

> [!WARNING]
> With `--cloud`, agent tasks, research, automations, meeting minutes and the files they read are sent to NVIDIA. File review and Ask Mac stay local.

<details>
<summary><b>Keys, storage, tests and business data</b></summary>

<br>

- **NVIDIA key:** read from the macOS Keychain (account `dobby`, service `dobby-nvidia-api`).
- **Storage:** helper data is in `~/Library/Application Support/Dobby` and is not encrypted by Dobby.
- **Business data:** `export_dobby.py` can export a sales and balance snapshot from a Frappe or BrightERP site that you are allowed to access.

Run the helper's tests with:

```bash
uv run --no-project --with openpyxl --with python-docx --with pypdf --with defusedxml --with pytest python -m pytest -q tests
```

</details>

## Privacy

| | What happens |
|---|---|
| 🌐 **Internet** | Off until you allow it |
| 🔔 **Notifications** | Read when you ask, counted for the briefing, or checked every half hour if you turn on message alerts. Alerts show who wrote, not what they wrote |
| 🎧 **Highlights** | Optional. Keeps selected text from nearby speech, so tell the people around you and check your local recording laws |
| 🗣️ **Voice training** | Recordings stay in the app's private storage, are never exported, and can be deleted |
| 🔒 **Private chats** | Not saved. Other chats can be switched off or deleted in Settings |
| 📱 **Other apps** | Dobby cannot see or control what happens inside them |

<details>
<summary><b>What each online service receives</b></summary>

<br>

| Service | Receives |
|---|---|
| Wikipedia | Your search words |
| Open-Meteo | A city name, or your location rounded to about 10 km |
| BBC News | A request for headlines |
| Frankfurter | The two currencies |
| Pages you ask for | Opened directly from your phone |

</details>

Messages that mention codes or passwords are skipped by keyword, which can miss some. Chats, facts and recordings are not encrypted by Dobby. See [SECURITY.md](SECURITY.md) for details and for how to report a problem privately.

## Contributing

Ideas, bug reports and fixes are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md), and never include real chats, contacts, keys or recordings.

## Licence

Dobby's own code is under [Apache 2.0](LICENSE). Models, voices and libraries keep their own terms, listed in [THIRD_PARTY.md](THIRD_PARTY.md).

<div align="center">
<sub>An independent project, not connected to the owners of any name or app it mentions.</sub>
</div>
