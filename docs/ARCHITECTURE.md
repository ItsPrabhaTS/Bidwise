# Architecture

## Layers

```
ui (Compose screens + ViewModels)
  │  observes Flows, calls refresh
  ▼
domain (models, repository interfaces, use cases)
  ▲
  │  implements
data (repositories, Room, DataStore, network clients, mappers)
```

- **ui**: one package per screen, each with a `Screen` composable and a `ViewModel` that
  exposes a single `StateFlow` of UI state.
- **domain**: plain Kotlin models (`Ipo`, `GmpQuote`, `SubscriptionSnapshot`, ...) and the
  repository interfaces the UI depends on. No Android or network code.
- **data**: repository implementations, the Room database, DataStore, the Ktor clients for
  each source, and mappers from wire formats to domain models.

Dependencies are wired with Koin in `di/AppModule.kt`. Swapping a data source (for example
a different GMP provider) is a change to one binding there.

## Single source of truth

Room is the source of truth for everything the screens show. Screens never wait on the
network: they collect Room `Flow`s, so they render from the cache immediately and update by
themselves when a refresh writes new rows. A failed refresh shows a banner but never clears
data that is already on screen.

Each kind of data has a freshness window (`AppConfig.Cache`): the live IPO list 15 minutes,
subscription 10 minutes, issue details 6 hours, GMP 30 minutes, news 3 hours. A refresh
inside the window is skipped unless the user pulls to refresh.

## Refreshing

- **While the list is on screen**, `HomeViewModel.keepFresh()` checks every 5 minutes and
  whenever the app comes back to the foreground. Because of the freshness windows, a check
  only hits the network when data is actually stale.
- **In the background**, `IpoSyncWorker` (WorkManager) runs every 3 hours when auto sync is
  on. It refreshes the list and live subscription, stores the day's GMP reading, and posts
  due reminders.

## Merging sources

The same issue can arrive from several NSE endpoints and from FinAPI. Rows are keyed by the
NSE symbol, and `mergedWith` fills gaps without overwriting known values, so a list refresh
never blanks fields that only the detail endpoint provides (registrar, lead managers).

Sources don't always agree on the symbol. `IssueIdentity.kt` decides when two records are
the same issue: matching names (one extra word such as "India" is allowed) and agreeing
bidding dates. FinAPI rows are folded onto NSE's symbol before saving, and duplicates left by
older data are removed after each refresh.

## GMP

GMP providers implement `GmpProvider`:

- `IpoGuruGmpProvider`: all open and upcoming issues in one call. The free plan allows 10
  requests a day, so the provider declares a minimum fetch interval (3 hours), which the
  repository enforces on every path and stores in the database so app restarts can't reset it.
- `GmpTodayProvider`: free public sample of the top few issues, used when no IPO Guru key is
  set.
- `HttpGmpProvider`: any licensed feed configured in `local.properties`.

`GmpSource` picks the provider at fetch time rather than at start-up: IPO Guru when the user
has saved a key in Settings (or a debug build has one in `local.properties`), gmptoday.in
otherwise. The repository resolves it once per refresh, so the quota check and the request
always concern the same provider. Quota records are kept per key, so a newly pasted key
isn't held back by the previous one's window. Release builds blank the bundled key, so a
published APK never carries one.

Neither feed carries an exchange symbol, so entries are matched to stored issues by name
(and dates where available). Readings are stored one per issue per day in `gmp_quotes`, and
the trend chart is built from that history.

## Allotment

`AllotmentRepositoryImpl` works out which registrar handles an issue (from the registrar
name NSE publishes, or by searching the registrars' issue lists by company name), then checks
each saved PAN one at a time through a `RegistrarClient`:

- `KfinClient`: issue list read from the status page's JS bundle, PAN sent in a header.
- `BigshareClient`: issue list read from the page's dropdown, JSON page method for lookups.
- `MaashitlaClient`: JSON issue list and lookup.

Registrars with a CAPTCHA or a form-only flow (MUFG Intime, Cameo, Skyline, Purva, MAS
Services) resolve to `AllotmentLookup.InApp`. `AllotmentViewModel` then runs a page session:
the registrar's page loads in a WebView, a per-registrar script fills it in and reports
`ready`, `result`, `message`, `needsInput` or `notListed` through a JavaScript bridge, and the
result is recorded against the PAN before moving to the next one. Without a CAPTCHA the
WebView is invisible (`BackgroundRegistrarPage`) and the rows show progress; Cameo's page is
shown full screen (`RegistrarPageDialog`) so the user can type its CAPTCHA.

Saved PANs live in their own DataStore file, excluded from backups. Allotment requests use a
separate HTTP client with no response cache, results are never stored, and error messages
never include response bodies (which can contain the applicant's name).

## Notifications

Reminders are local. The sync worker decides from the database which reminders are due for
watchlisted issues (opening, last day, allotment, listing) and logs each one so it fires
once. Tapping a reminder opens the issue through the `ipotracker://ipo/{symbol}` deep link.
