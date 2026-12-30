<div align="center">

<img src="images/icon.png" width="96" alt="日盈 Gain">

# 日盈 Gain · OpenAssetBoard

*Act every day, gain every day.*

**A local-first personal life & asset dashboard — Assets (with Bookkeeping & Health), Todos, AI Super Agent, Diary, and Notes — on Android and the web.**

Open it to see what you're worth, plan what to do today, delegate cross-module tasks to a local-first AI Super Agent, and record what happened. Android needs no account, has no ads, and backs up automatically out of the box; sign in to a self-hosted sync service for seamless incremental sync across Android devices and a read-only asset dashboard on the web.

[![Release](https://img.shields.io/github/v/release/konghw-git/OpenAssetBoard?style=flat-square&color=1E5B4F)](https://github.com/konghw-git/OpenAssetBoard/releases/latest)
[![License](https://img.shields.io/github/license/konghw-git/OpenAssetBoard?style=flat-square)](../LICENSE)
[![Platform](https://img.shields.io/badge/Android-10%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#install)
[![Web](https://img.shields.io/badge/Web-browser-1E5B4F?style=flat-square)](#web-client-read-only-asset-dashboard)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](#stack)

[Open Gain on the web](https://gain.magnusk.top/) · [Download for Android](https://github.com/konghw-git/OpenAssetBoard/releases/latest)

**English** · [简体中文](../README.md)

</div>

<img src="images/banner.webp" width="100%" alt="日盈 Gain — asset board, todo and diary">

<img src="images/24-overview-fold.webp" width="100%" alt="Asset overview on a foldable, two-pane layout">

## Why another money app

Most expense trackers want you to **log every transaction**. Plenty of people actually work the other way: once a month (or once a week) they open an app, correct each account's balance to the truth, and look at whether net worth went up or down. That's the whole workflow.

This app is built for it. One stocktake walks every account, you change the three or five that moved, and you save — the goal is **under 60 seconds**. On top of that, investment accounts record buys, redemptions and dividends with a cumulative P&L that doesn't lie to you. When you do want to log a bill, pull the page down, and the account's balance moves with it. Todos and a diary put "what I have to do today" and "what happened today" into the same local database.

| It is | It is not |
|---|---|
| Net worth at a glance with prior-day closing comparisons & allocation one tap away | Useless until you log every transaction |
| Batch stocktakes, inline balance edits; pull down to log a bill (with refund offsets & custom categories) | Rigid budgets or bank-credential scraping |
| Investment flows, net invested, cumulative P&L | Live market feeds, auto valuation, return promises |
| Things-3-style todos with a dual-track progress bar and punctual reminders | Deep tag trees, team boards, pomodoro timers |
| A 5-module local AI Super Agent with risk-tiered autonomy & sync-safe Time-Machine Undo | Cloud-hosted personal data or irreversible black-box edits |
| Plain-text daily diary (lunar date, weather, habits, countdowns) & GFM Markdown topic notes | A bloated rich-text word processor |

## Features

### Assets

- **Net worth & multi-period prior-day comparisons**: a macOS-inspired clear frosted-glass hero card (cool translucent white in light mode, smoky obsidian glass in dark mode) shows net worth and changes anchored to prior-day closing stocktakes (so multiple same-day stocktakes never wash out daily gains/losses), with one-tap switching across Yesterday / Last Week / Last Month / 3M / 1Y / First Stocktake, account-level delta breakdowns, and multi-currency display units (`¥` / `$` / `JP¥` / `€` / `HK$` / `£`). Tap Asset Breakdown for total assets, liabilities, debt ratio, and allocation; each account group sits in its own card with recessed sub-account slots.
- **Savings goal**: set a target net worth on the net worth card; it shows a progress bar, what is left, and roughly how long at the pace of the last half year's stocktakes.
- **Stocktake**: a clear frosted summary bar compares live totals against pre-stocktake balances while you edit accounts inline on single-line rows, touching only the ones that moved; supports historical backfill.
- **Trend**: 3 months / 6 months / 1 year / all time, with period high, low, change and change ratio; a bar-and-line chart of assets vs liabilities.
- **Investment accounts**: buy, redeem, dividend, transfer, repay, borrow, external in/out. Fees have a payer, so the P&L arithmetic stays honest. Market value and net invested drawn as two lines.
- **Account management**: groups, icons (automatic marks for common banks, payment apps and funds, or pick your own), include-in-net-worth switch, suspend, "locked until" dates, moving the baseline earlier. Swipe left to delete (including full cascade deletion that preserves counterparty balances, undoable), swipe right to edit balance in place.
- **Bookkeeping, refund offsets & custom categories**: pull the assets page down to record spending or income with a built-in `+`/`−` receipt keypad and local draft autosave; customize expense and income categories (create, rename, reorder, hide), and **link refunds or reimbursements to offset specific expense categories** so monthly and daily net spending stay accurate.
- **Cash at hand**: counted accounts minus investments and locked balances, shown in the net worth card with a segmented cash / locked / invested bar.
- **Health as an asset**: weigh in once a day (kg or jin, body fat optional) and track weight, body fat, and BMI with a 7-day average, nine-cell body type, and target progress. Missed days stay empty — no fake interpolation.
- **Food & calorie-optional fast logging**: log guessed kcal, copy a per-100 g/ml nutrition label (kJ converts to kcal automatically), or **log food by name alone with calories left blank** (marked as "unrecorded calories" to fill in anytime without fabricating a full-BMR deficit).
- **Four Bento glass home-screen widgets**: follow system light/dark themes and resize freely. Net Worth mirrors the clear glass hero card with trend sparkline, one-tap stocktake, and privacy eye; Today Todo features a dual-track progress bar (tasks + checklist sub-items), inline checkbox completion, and quick sheet actions; Notes renders journal-paper cards with brass pin bars and direct home-screen editing; Countdown pairs a warm-jade hero card and high-DPI progress ring with solar & lunar yearly recurring anniversaries.

<img src="images/01-overview.webp" width="24%" alt="Asset overview"> <img src="images/28-health.webp" width="24%" alt="Health"> <img src="images/04-trend.webp" width="24%" alt="Net worth trend"> <img src="images/07-account-investment.webp" width="24%" alt="Investment account">

### Todo

- **Things 3 structure & dual-track progress bar**: inbox → today → upcoming → someday, plus custom lists and sections. Items carry deadlines, an important flag (starring automatically floats to top), notes, threaded checklists, and exact **edit & completion timestamps**. When today's todos contain checklist items, the top bar expands into a pixel-aligned **dual-track crystal progress bar** (upper track for top-level tasks, lower track for granular sub-items).
- **Dedicated reorder handle & direct drag-to-merge**: each sortable todo has a dedicated drag handle on the right for smooth vertical reordering, cross-section moves, and edge auto-scrolling without colliding with long-press multi-select; to merge one or more todos into another todo's checklist, **long-press the card body and drop it directly onto the target todo** (undoable).
- **Cross-card checklist drag & free drag-out extraction**: hold a checklist item to reorder within its parent or drag across into another todo's checklist; **drag a checklist item out into any gap between cards or blank space outside its card to extract it in place as an independent todo** at that exact position (inheriting list, section, plan date, deadline, important flag, and completion state; undoable).
- **Direct list selector**: tapping the compact `清单` pill opens a clean, direct list picker supporting one-tap navigation, inline list creation, swipe edit/delete, and drag reordering.
- **Write into the phone calendar**: export an individual planned todo or all of today's planned todos into a chosen system calendar (30-minute blocks for timed todos, all-day events otherwise; re-exporting updates in place).
- **Tidy a selection**: batch-reschedule, move, delete, gather into a new todo with checklist, merge into an existing todo, or dissolve a checklist back into standalone todos.
- **Daily habits, historical backfill & streaks**: customize up to 7 active daily habits (name, icon, color, rubric); check off or mark rest days from Todo or Diary, **backfill missed check-ins on past dates**, and track **streak counts alongside four-petal cumulative growth badges**.
- **Reminders that fire**: normal notifications, strong full-screen ringing alarms (on time even in deep doze), solar & lunar recurring rules, advance reminders (on time, 5 / 15 / 30 min, 1 / 2 hr, 1 day), boot catch-up, and permission-revocation recovery.
- **Quick capture, swipes, trash & logbook**: tap `+` on widgets for <5s capture; pull down to add; swipe left to dissolve into particles (with undo capsule), swipe right into a damped dock for complete / reschedule / star; deleted items stay in Trash for 30 days.

<img src="images/11-todo-home.webp" width="24%" alt="Todo"> <img src="images/12-todo-composer.webp" width="24%" alt="Quick capture"> <img src="images/25-todo-unfold.webp" width="24%" alt="Todo on a foldable"> <img src="images/15-todo-detail.webp" width="24%" alt="Todo detail">

### Diary

- **One plain-text entry per day**, annotated with lunar date, solar term, public holidays/workdays, and weather. Mood, two-column daily habit micro-cards, an integrated **countdown summary strip** (supporting both solar and **lunar yearly recurring anniversaries**, advance reminders, and one-tap widget pinning), prior-day-anchored stocktake summary, and completed todos sit in a collapsible overview card above borderless writing space.
- **Nothing gets lost**: autosaves 1 second after typing pauses and at least every 4.5 seconds during continuous typing; sync conflicts and pre-AI versions are preserved as diary drafts.
- **Calendar and search**: browse by month, search across date ranges with in-entry match jumping, and revisit "On This Day" across past years.

<img src="images/18-diary.webp" width="24%" alt="Diary"> <img src="images/19-diary-calendar.webp" width="24%" alt="Calendar"> <img src="images/20-diary-dark.webp" width="24%" alt="Diary, dark"> <img src="images/23-reminder-guide.webp" width="24%" alt="Reminder setup check">

### Notes

- **Diary by day, notes by topic**: one idea per note, with list/grid toggle, `#tag` highlighting & autocomplete, and native **GFM Markdown table rendering** (styled headers, zebra rows, horizontal scroll for wide tables).
- **Extract from the diary**: tap the light bulb to pick paragraphs or select text and choose `提炼到笔记` to create or append to a note while preserving a clickable link back to that diary day.
- **Today's review**: surfaces one long-untouched note in a compact top banner each day.
- **Horizontal topic bar & management sheet**: filter notes in one tap from the top horizontal topic/tag bar and manage topics (create, rename, reorder, delete) from a clean bottom sheet, paired with full-text search and in-note find.
- **Read/edit split & batch organization**: dedicated reading mode (interactive task checkboxes, one-tap convert-to-todo, copy/share) and editing mode with live formatting toolbar and inline AI actions; drag-reorder, multi-select batch filing/deletion, swipe left to delete, right to pin or re-file.
- **Zero lost text**: same autosave and conflict-to-draft guarantees as the diary, flushed before any restore or profile switch.

<img src="images/32-notes.webp" width="32%" alt="Notes"> <img src="images/33-note.webp" width="32%" alt="A note"> <img src="images/34-extract.webp" width="32%" alt="Extract from the diary">

### AI Super Agent (Android)

- **Full-app local Super Agent (5 dynamic Toolsets, 32+ tools)**: the center **AI** tab reuses your account-bound encrypted API key, OpenAI-compatible base URL, and model presets (Bailian Qwen / Vision, DeepSeek Chat / Reasoner, SiliconFlow, OpenAI). Supports up to 16 autonomous tool rounds, parallel read-only calls, reasoning streams (Full / Compact / Off modes), `/` workflow commands, `@` record mentions with **zero-round 300-char excerpt pre-injection**, local EXIF-stripped image recognition, opt-in SSRF-guarded read-only Web Fetch, transparent local Core Memory (up to 50 items), and a live context-window usage ring.
- **Native Generative UI cards**: deterministically renders clear-glass asset snapshot cards, **interactive todo checklist cards you can tick directly in chat**, bill summary cards, and life/health pulse cards, plus clickable source cards back to original records.
- **3 autonomy modes × 4 risk tiers**: in default **⚡ Smart Execution**, low-risk reversible writes (creating 1–3 todos, logging a bill, toggling habits, logging weight/food, creating/appending notes) **execute immediately with an instant one-tap Undo receipt card**; content rewrites, multi-account stocktakes, large batches, and all deletions present line-level Diffs, full-text preview sheets, or per-item checkboxes for confirmation (also undoable after applying). Switch anytime to **👁 Read-Only** or **🛡 Confirm All**.
- **LWW sync-safe Time-Machine Rollback Engine**: records exact row-level before/after snapshots bound to the active ledger replacement epoch, supporting single undo/redo, full-turn undo, and rollback-to-checkpoint in a single `WriteGate` transaction with fresh `ChangeStamps`, tombstones, manual-edit conflict detection, alarm rescheduling, and automatic refresh across all 4 home-screen widgets.
- **Privacy masking, archiving & offline HTML export**: honors global Hidden Amounts (locking asset chats against blind sends/exports and masking figures across Time Machine, proposals, receipts, and finance memories); keeps local-only history per profile (20 active + 30 archived conversations) with one-tap offline HTML export and sharing.

[AI architecture and implementation details](ai-assistant.md)

### Web client (Read-only Asset Dashboard)

The web client is a dedicated **read-only asset dashboard**: sign in with your Gain sync account to view your net worth overview, liquidity & goal progress, interactive trend chart, asset allocation donut, grouped account details, and recent stocktake snapshots, with privacy masking, light/dark themes, and configurable gain/loss colors. Accounts are created by the sync server administrator; the web client never mutates cloud data and keeps ledger data strictly in page memory.

**Use it online at [gain.magnusk.top](https://gain.magnusk.top/)**. Sign in with an existing Gain account; public registration is not available.

The client lives in [`web/`](../web/). To run it locally with Node.js 24 or later:

```bash
cd web
npm start
```

Open <http://127.0.0.1:4173> and sign in with a sync account. The client uses the project's configured sync server by default; set `ASSETBOARD_UPSTREAM` when starting it to use your own. See [`server/README.md`](../server/README.md) for server deployment and account management.

### Shared

- **Local-first with zero-config real-time backup**: data lives in on-device SQLite by default, and automatic backup works out of the box — **writing atomically to `Documents/日盈/asset-board-backup.json` without requiring manual folder setup** (falling back to `Download/日盈` or an optional custom SAF folder, surviving app uninstall). Debounced 3 seconds after every edit, flushed on app background, and backed up daily via WorkManager, always overwriting a single file.
- **Optional account & seamless incremental sync**: accounts are created by your server administrator; login probes server reachability and latency up front. Once signed in, edits upload automatically after a 2.5s debounce (plus foreground/network-recovery catch-up), AI credentials sync with your account, and multiple accounts stay isolated in separate local databases. Concurrent edits across devices **merge automatically at the record level (LWW)**: newer changes win, while losing diary/note versions are archived as drafts. See [`server/README.md`](../server/README.md).
- **Versioned backup and safe restore**: **format v20 (reads v1–v19), Room schema v18**. Older clients refuse newer snapshots cleanly instead of overwriting them. Restore is a deliberate whole-database replace that re-stamps imported rows, writes tombstones for removed rows, saves a pre-restore copy, and advances the data epoch behind `WriteGate` so stale operations can never write into restored data.
- **Networking is optional and one switch away**: turn it off and the app makes no request at all — holidays come from built-in data and no weather is shown.
- **Two-layer glass aesthetic & clear hero card**: separates crisp, high-legibility content cards (0.5–0.75 dp hairline borders and subtle top rim light) from frosted floating chrome (bottom bar, header chips, and soft Scroll Edge fade), paired with hand-drawn editorial headers across all five tabs and a macOS-inspired clear frosted-glass net worth card (Clear or Deep glass preference).
- **Critically damped spring motion**: instant press-scale feedback, overshoot-free spring transitions, theme-colored check ripples, and smooth pager tab highlights; respects system reduced-motion settings.
- **Ink green, mineral neutrals and champagne accents**, with dark mode, system theme, adjustable up/down colours and a two-pane layout on foldables.
- **In-app updates**: Settings › 应用更新 downloads the latest GitHub release (with built-in direct and domestic mirror speed testing), verifies its certificate fingerprint, and hands it to the system installer.
- **Launcher shortcuts** open a new bill, stocktake, quick todo or today's diary.

<details>
<summary>More screenshots</summary>

<br>

<img src="images/02-overview-dark.webp" width="24%" alt="Asset overview, dark"> <img src="images/09-account-edit.webp" width="24%" alt="Account settings"> <img src="images/10-flow-buy.webp" width="24%" alt="Buy flow"> <img src="images/08-account-cash.webp" width="24%" alt="Cash account">

<img src="images/03-stocktake.webp" width="24%" alt="Stocktake"> <img src="images/30-cash.webp" width="24%" alt="Cash at hand"> <img src="images/29-health-figures.webp" width="24%" alt="Body composition"> <img src="images/31-health-dark.webp" width="24%" alt="Health, dark">

<img src="images/13-todo-upcoming.webp" width="24%" alt="Upcoming"> <img src="images/14-todo-list.webp" width="24%" alt="List with sections"> <img src="images/17-todo-inbox.webp" width="24%" alt="Inbox"> <img src="images/16-todo-dark.webp" width="24%" alt="Todo, dark">

<img src="images/05-trend-balance.webp" width="24%" alt="Assets and liabilities"> <img src="images/06-trend-change.webp" width="24%" alt="Change"> <img src="images/21-trash.webp" width="24%" alt="Trash"> <img src="images/22-settings.webp" width="24%" alt="Settings">

<img src="images/26-account-icons.webp" width="49%" alt="Built-in account icons"> <img src="images/27-account-icons-dark.webp" width="49%" alt="Built-in account icons, dark">

</details>

## Install

Download the latest `OpenAssetBoard-x.y.z.apk` from [Releases](https://github.com/konghw-git/OpenAssetBoard/releases/latest) and open it on the phone (you'll need to allow installing from unknown sources).

- **Android 10 (API 29) and up.**
- The app is written for Chinese Android phones (vivo, Xiaomi, OPPO and friends). **Reminder punctuality depends on background permissions**: after installing, open Settings → reminder setup and follow the checklist for autostart, background running, notifications and exact alarms. It works without Google services.
- **Upgrading from an official release up to 1.4.6:** The signing key changed in 1.4.7. Export a backup for each local profile and confirm you can read the files from Downloads or a computer. Then uninstall the old app, install the new release and restore your backups. Uninstalling clears app data.
- From 1.4.7 onward, use Settings › 应用更新 to install subsequent releases signed with the same key.
- The launcher name is 「日盈」 (Gain; 「强者之路」 before 0.9.0) and the package is `com.assetboard`; the repository is OpenAssetBoard. Same app.

> ⚠️ This is a personal project, not audited financial software. Try it with a few days of test data before you trust it with real balances, and back up regularly.

## Data and privacy

- **By default, Android keeps your assets, todos and diary on the phone.** Its local features work without an account; there is no telemetry or advertising.
- **Account sync is an optional, self-hosted service on Android and required for the web client.** Only after you sign in is the whole backup JSON uploaded over HTTPS to **your own server**. Snapshots on that server are plaintext (no end-to-end encryption), and an administrator creates the accounts; signing out keeps the data on the phone. The web client keeps user data in page memory and reloads it from the server after closing or refreshing.
- Every write goes through a write gate (`WriteGate`): restores reject new writes while they run, and an operation carrying a stale data epoch cannot write into restored data.
- **Networking is on by default**, but you can switch it off. It is used only for:
  - To attach the day's weather when you write a diary entry, rough coordinates go to [Open-Meteo](https://open-meteo.com/) (open, no API key). Coordinates only — never your text.
  - From November each year, a weekly check for next year's public holidays: one public JSON from [NateScarlet/holiday-cn](https://github.com/NateScarlet/holiday-cn).
  - Update checks: at most once a day, the latest release's details from this repository; the APK is downloaded only when you ask. Nothing is uploaded.
  - Syncing after you sign in: only to the server address you enter on the login page. No such request exists while signed out.
- The backup file is plain JSON in `Documents/日盈` by default (or a folder you choose), **unencrypted**. Snapshots on the server are unencrypted too; keep the VPS and its backups safe.

## Build from source

JDK 21 and the Android SDK (platform 36 / 37) are required.

```bash
# Installs JDK 21, the Android SDK and Gradle under ~ and accepts the SDK licences (no sudo)
scripts/setup-toolchain.sh
source ~/.local/share/dev-dl/android-env.sh

./gradlew testDebugUnitTest   # every unit test: rules, repositories, restore, migrations, UI
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

A release build needs your own key (none is in the repo):

```bash
scripts/create-keystore.sh    # first key for your own distribution; restore the existing key for official releases
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

> The debug build uses `com.assetboard.debug`, so it never replaces — or wipes — a release install. Android refuses a release upgrade signed with a different key, and uninstalling clears the local database: back up first.

### Automated gate & on-demand screenshot comparison

Delivery runs through one unified automated gate, while core-screen pixel baselines are rendered and compared on demand on the JVM by Roborazzi (no device or emulator needed):

```bash
scripts/dev-test.sh --all      # unified delivery gate: Android logic/repo/UI behavior & layout tests + AppClock guard + lintRelease + Web + Go
scripts/dev-test.sh --shots    # on-demand pixel comparison of 5 core screens against app/screenshots/
scripts/dev-test.sh --accept   # accept newly rendered core-screen screenshots after an intentional UI change
```

`--all` is decoupled from slow pixel-by-pixel screenshot comparison so a clean clone passes the full gate without needing local `app/screenshots/`. "Today" in tests and screenshots is pinned to a fixed timestamp so baselines never go stale overnight. `scripts/publish-release.sh` runs the same `--all` before a release, and `scripts/dev-test.sh --brand` redraws the README banner and icon assets.

## Stack

| | |
|---|---|
| Language / UI | Kotlin 2.4, Jetpack Compose, Material 3 |
| Architecture | MVVM with `StateFlow`, a hand-written `AppContainer` (no DI framework) |
| Storage | Room, with exported schemas committed and explicit migrations through version 18 |
| Web / sync | Vanilla JavaScript + Node.js 24+; optional Go sync server (Go 1.24+ / `go.mod` 1.27) |
| Background | WorkManager, AlarmManager, a foreground service |
| Home screen | Jetpack Glance widgets (4 Bento glass widgets) |
| Charts | Hand-drawn on Canvas, no chart library |
| Lunar calendar | [cn.6tail:lunar](https://github.com/6tail/lunar-java) plus built-in official holiday tables |
| Tests | JUnit, Robolectric & Compose UI behavior tests, plus on-demand Roborazzi core-screen shots |
| Minimum | Android 10 (API 29) |

## Layout

```
app/src/main/java/com/assetboard/
├── domain/           pure rules: balances, net invested, P&L, net worth trend, health grades and trend, todo views and recurrence, lunar calendar
├── data/             the only way in: validation, transactions, the write gate, backup and restore, migrations
├── ui/               Compose screens (assets / health / todo / AI / diary / notes / settings); components holds the charts and shared widgets
├── reminder/         alarms, notifications, the strong-reminder ring service, full-screen alarms, boot catch-up
└── widget/           Glance home-screen widgets
```

The rule is **calculation out of the UI**: every number on screen comes from a pure function in `domain/`, and every write in `data/` happens inside one transaction, with constraints enforced by `Rules.kt` and the repositories. That is why the core rules can be tested on the JVM without a device.

| File | What |
|---|---|
| `domain/Ledger.kt` | Balance, net invested, P&L, stocktake totals |
| `domain/health/` | BMI, body-fat grades, body type, health trend and moving average |
| `domain/todo/` | View membership and ordering, recurrence, reminder state, invariants |
| `data/WriteGate.kt` | The read-write gate and data/replacement epochs |
| `data/backup/BackupManager.kt` | JSON export (v20, reads v1–v19), real-time auto-backup, validation, restore coordinator |
| `data/ai/RollbackEngine.kt` | Sync-safe Time-Machine undo/redo engine for the AI Super Agent |
| `domain/calendar/` | Lunar calendar, solar terms, festivals, the official workday table |

## Roadmap

- [x] Asset overview, stocktake, net worth trend, investment flows, bookkeeping
- [x] Todos, diary, daily habits, trash
- [x] Backup / restore, reminders, widgets
- [x] Health as an asset (weight, body fat, BMI), cash at hand
- [x] Food energy log (label conversion, intake compared with estimated basal metabolic rate)
- [x] Notes: one level of topics, extracted from the diary, traced back to their day, searchable
- [x] Today's note review, extracting a selection, GFM table rendering
- [x] Central AI Super Agent (32+ cross-module tools, risk-tiered autonomy, sync-safe Time-Machine Undo)
- [ ] `[[links]]` note graph
- [ ] Rates of return (XIRR, money-weighted annualised)
- [ ] Target allocation comparison
- [ ] Credit-card statement and due-date reminders
- [ ] Automatic valuation from shares × NAV
- [ ] App lock

## Going deeper

Rules written down can be argued with. These are the answers to "why is it calculated that way":

- [Calculation rules](calculations.md) — balances, net invested, cumulative P&L, net worth trend, and why a fee is counted once
- [The write gate and the data epoch](write-gate.md) — why an operation from before a restore cannot land in restored data
- [How reminders stay on time](reminders.md) — exact alarms, strong reminders, recovery after a permission is revoked, tokens
- [Backup and restore](backup-format.md) — the file format (v20 / schema v18), zero-config real-time backup, atomic replacement, whole-database restore
- [Sync merge semantics](sync-merge-semantics.md) — record-level LWW merge, tombstones, invariant repair, and canonical hashing
- [Central AI assistant](ai-assistant.md) — 5 dynamic Toolsets, risk-tiered autonomy, generative UI cards, and Time-Machine rollback
- [Health](health.md) — one record a day, missed days, anchored periods, where the grade tables come from

## Contributing

Issues and pull requests are welcome, and so is a note in [Discussions](https://github.com/konghw-git/OpenAssetBoard/discussions) about how you actually use the app. See [CONTRIBUTING.md](../.github/CONTRIBUTING.md) first:

- `scripts/dev-test.sh --all` passes (Android unit/repo/UI behavior tests, `AppClock` guard, `lintRelease`, Web checks/tests, and Go server tests; run `--shots` on demand for visual changes).
- Rule changes belong in the pure functions under `domain/` with a test, not in the UI layer.
- Changes to the data model or the backup format also update `app/schemas/` and the migration tests.
- UI copy is hard-coded Chinese for now; multi-language UI is not planned. The two READMEs are the exception.

Security reports go through [SECURITY.md](../.github/SECURITY.md).

## Credits

- [6tail/lunar-java](https://github.com/6tail/lunar-java) — lunar calendar, solar terms and festivals (MIT)
- [NateScarlet/holiday-cn](https://github.com/NateScarlet/holiday-cn) — Chinese public holiday and workday data
- [Open-Meteo](https://open-meteo.com/) — free weather and geocoding APIs
- Account icons include the trademarks of banks, payment apps and fund companies. They identify the user's own accounts and remain the property of their owners.

## Licence

[Apache License 2.0](../LICENSE)
