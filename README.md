<p align="center">
  <img src="docs/logo.png" width="120" alt="IPO Tracker logo">
</p>

# IPO Tracker

An Android app for following Indian IPOs, mainboard and SME, from the day an issue is
announced to the day it lists. It shows live subscription, grey market premium (GMP) with a
daily trend, the issue timeline, and checks allotment status for all your PANs in one go.

There is no backend. The app talks directly to public sources (NSE, the registrars, a few
IPO data feeds), keeps everything in a local database and works offline from that cache.

<p align="center">
  <img src="docs/screenshots/home.png" width="230" alt="IPO list">
  <img src="docs/screenshots/detail.png" width="230" alt="IPO details">
  <img src="docs/screenshots/gmp.png" width="230" alt="GMP trend">
</p>
<p align="center">
  <img src="docs/screenshots/allotment.png" width="230" alt="Allotment status">
  <img src="docs/screenshots/calendar.png" width="230" alt="IPO calendar">
  <img src="docs/screenshots/calculator.png" width="230" alt="Application calculator">
</p>

## Download

Get the latest APK from [Releases](https://github.com/ItsPrabhaTS/Bidwise/releases/latest).
It runs on Android 7.0 or newer. Android asks once for permission to install apps from your
browser or file manager.

For GMP on every open and upcoming issue, paste a free IPO Guru API key in **Settings >
Grey market premium** (see [below](#gmp-for-every-issue-optional)).

## Features

- **IPO list** with filters for All, GMP, Upcoming, Open, Closing today, Allotment, Listing
  today, Listed, SME and Mainboard, plus search, filters and seven sort orders. Each card
  shows price band, lot size, minimum amount, subscription, GMP and a countdown.
- **Refreshes on its own.** The list checks for new data every few minutes while it is on
  screen and when you come back to the app. A background job syncs every 3 hours.
- **IPO details** in five tabs: overview (terms, registrar, lead managers, timeline,
  filings), subscription by investor category with a demand curve, GMP, financials and news.
- **GMP trend.** The app stores one GMP reading per issue per day and plots the history,
  with a day-by-day table of the premium and its change.
- **Allotment status.** Save the PANs you apply with (yours and your family's), pick a
  closed issue, and the app checks each PAN with the registrar: allotted, not allotted or no
  application.
  - KFin Technologies, Bigshare Services and Maashitla Securities are checked directly.
  - MUFG Intime, Skyline, Purva and MAS Services are checked on the registrar's own page,
    loaded out of sight: the app picks the issue, fills in each PAN, submits and reads the
    result, with progress shown on each PAN.
  - Cameo needs a CAPTCHA typed for each PAN, so its page opens in the app with everything
    else filled in.
- **Calendar** of opening, closing, allotment and listing dates.
- **Watchlist** with reminders for opening, last day, allotment and listing.
- **Calculator** for lots, shares, amount needed and expected listing gain.
- **Compare** up to three issues side by side.
- Light and dark themes, Material You colours on Android 12+.

## Data sources

| Source | Used for |
|---|---|
| NSE India public endpoints | IPO list, issue details, registrar name, subscription, demand curve |
| [FinAPI](https://finapi.upvaly.com) | BSE SME issues, published allotment and refund dates, lot sizes |
| [IPO Guru](https://www.ipoguru.in/) | GMP for all open and upcoming issues (free API key) |
| [gmptoday.in](https://gmptoday.in) | GMP fallback when no IPO Guru key is set (top few issues only) |
| Registrar status pages | Allotment status by PAN (8 registrars) |
| Google News RSS | Company news |

More on each source, and the quirks the app handles, in
[docs/DATA_SOURCES.md](docs/DATA_SOURCES.md).

GMP is an unofficial grey market price. The app always shows who published a figure and on
which day, and never fills in a premium on its own.

## Tech stack

Kotlin, Jetpack Compose, Material 3, Ktor (OkHttp), kotlinx.serialization, Room, DataStore,
WorkManager, Koin, Coil, Coroutines and Flow. Charts are drawn directly on Canvas.

The app follows a layered MVVM structure (UI, domain, data) with Room as the single source
of truth: screens read from the database, and network refreshes write into it. See
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Getting started

Requirements: Android Studio with AGP 9.1 or newer, JDK 17+. The app targets Android 7.0
(API 24) to Android 16 (API 36).

Clone the repository, open the folder in Android Studio and run the `app` configuration. No
setup is needed for the app to work.

### GMP for every issue (optional)

Without a key, GMP comes from gmptoday.in's free feed, which only covers its top few
issues. For GMP on every open and upcoming issue, get a free API key from
[IPO Guru](https://www.ipoguru.in/ipo-gmp-details-developer-api) and paste it in
**Settings > Grey market premium**. The key stays on your phone.

The free plan allows 10 requests a day, so the app reads it at most once every 3 hours.

For your own debug builds you can put the key in `local.properties` instead (this file is
not committed). Release builds always leave it out, so a published APK never carries one:

```properties
ipoguru.apiKey=YOUR_KEY
```

### Release builds

Published APKs are signed with a release keystore through **Build > Generate Signed App
Bundle or APK** in Android Studio. The keystore and its passwords are kept out of the
repository.

### Tests

```bash
./gradlew :app:testDebugUnitTest
```

The unit tests cover the parts most likely to break quietly: parsing NSE's and the feeds'
inconsistent formats, registrar page parsing, matching the same issue across sources, GMP
mapping, IPO status and timeline rules, and the calculator.

On Windows, if `gradlew.bat` fails with `-classpath requires class path specification`, run
`./gradlew` from Git Bash or use Android Studio.

## Project structure

```
app/src/main/java/com/prabh/ipotracker/
├── core/          config, result types, formatting, dates, network helpers
├── domain/        models, repository interfaces, use cases
├── data/
│   ├── remote/    NSE, FinAPI, GMP providers, registrar clients, news
│   ├── local/     Room database, DataStore (settings, saved PANs)
│   ├── mapper/    API and database models to domain models
│   └── repository/
├── di/            Koin modules
├── sync/          background sync (WorkManager)
├── notification/  reminders
└── ui/            theme, shared components, navigation, one package per screen
```

## Limitations

- NSE's endpoints and the registrars' status pages are public but undocumented, so a
  redesign on their side can break parsing until the app is updated.
- Cameo protects its status page with a CAPTCHA. The app fills in everything else, but you
  type the CAPTCHA for each PAN. The app never tries to solve it.
- Integrated Registry has no public allotment page at the moment, so its issues link to
  the registrar's site.
- The IPO Guru free plan is for non-commercial use.
- Expected dates (allotment, refund, listing) skip weekends but not exchange holidays, so
  they are labelled as expected until the real date is published.

## Credits

Inter typeface by Rasmus Andersson, under the SIL Open Font License 1.1. GMP figures from
IPO Guru and gmptoday.in, as credited in the app.

## License

Copyright (c) 2026 Prabhat.

The source is published so you can read it, under the
[PolyForm Strict License 1.0.0](LICENSE.md). You may install and use the app, and study
the code, for personal and other noncommercial purposes. You may not copy it into another
project, modify it, redistribute it or use it commercially without my written permission.
The Bidwise name and logo are not covered by the license.

## Disclaimer

For information only, not investment advice. Grey market premiums are unofficial and
unregulated. Check the offer document before applying to any issue.
