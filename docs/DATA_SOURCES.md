# Data sources

All requests go straight from the phone to these sources. None of them need an account
except IPO Guru, which is optional.

## NSE India

The exchange's website loads its IPO data from JSON endpoints, and the app calls the same
ones.

| Endpoint | Provides |
|---|---|
| `/api/ipo-current-issue` | Open issues and headline subscription |
| `/api/all-upcoming-issues?category=ipo` / `sme` | Upcoming issues |
| `/api/public-past-issues` | Closed and listed issues, final price, listing date |
| `/api/ipo-detail?symbol=&series=` | Issue terms, registrar, lead managers, filings, demand curve |
| `/api/ipo-active-category?symbol=` | Subscription by investor category |

Things the client has to handle (`data/remote/nse/NseApi.kt`):

- The JSON endpoints expect the session cookies a normal page visit sets, so the client loads
  a page first and re-does that when the session expires.
- An endpoint that normally returns a list returns `{}` when there is nothing to show, and
  numbers come as `"9193800"` or `"1.4352274E7"` depending on the endpoint. All fields are
  read as strings and converted in the mappers.
- Issue terms are written as prose (`"Rs. 120 to Rs. 127 per Equity Share"`), so
  `NseIssueInfoParser` has a small extraction rule per field.

## FinAPI

`https://finapi.upvaly.com/api/ipo` returns every live, upcoming and recent issue in one
response. The free tier provides name, type, price range, lot size and the published
schedule. The app uses it for:

- BSE SME issues, which NSE doesn't list
- published allotment, refund and share credit dates (used instead of estimates)
- lot sizes before NSE's issue details have loaded

FinAPI sometimes uses a different symbol from NSE for the same issue. Those rows are matched
by name and bidding dates and stored under NSE's symbol.

## GMP

### IPO Guru (recommended)

`GET https://www.ipoguru.in/api/v2/gmp` with an `X-API-KEY` header returns GMP for every
open and upcoming issue, mainboard and SME. The free plan allows 10 requests a day for
non-commercial use, so the app fetches it at most every 3 hours. The response has no
exchange symbol or dates, so entries are matched by company name against issues that haven't
listed yet. IPO Guru is credited, with a link, next to its figures.

### gmptoday.in (fallback)

`https://gmptoday.in/api/gmp.json` is free and needs no key (CC BY 4.0, credited in the
app), but it is a sample: only the few issues with the strongest grey market signal. It is
used when no IPO Guru key is configured.

Both feeds only give the current premium, so the app stores one reading per issue per day
and draws the trend from its own history.

## Registrars (allotment status)

Allotment is published by the registrar that ran the issue. The app checks a registrar
directly only when its status page uses a plain request with no CAPTCHA, and sends the same
request the page itself sends.

| Registrar | Issue list | PAN lookup |
|---|---|---|
| KFin Technologies | Compiled into the status page's JS bundle | `GET .../api/query?type=pan`, PAN in a header |
| Bigshare Services | Dropdown in the status page HTML | `POST Data.aspx/FetchIpodetails` |
| Maashitla Securities | `GET api.maashitla.com/api/company-directory` | `GET .../check/{slug}?pan=` |

Lookups go one PAN at a time with a gap of at least 1.5 seconds per registrar, and retry once
when the registrar asks to slow down.

### Registrar pages opened in the app

The other registrars are checked on their own status page, loaded in a WebView. A small
script per registrar (`ui/screens/allotment/RegistrarPageScripts.kt`) picks the issue from
the page's list by name, fills in the PAN, and reports the result area back to the app,
which reads it in `RegistrarPageMappers.kt`.

Where no CAPTCHA has to be typed, the WebView is invisible and the PANs are checked one after
another, with progress on each row like a direct check. A PAN whose page needs the user (or
whose answer can't be read) is marked with an "Open page" button instead, and the run moves
on. Cameo's page is shown full screen, because its CAPTCHA has to be typed.

| Registrar | Page | CAPTCHA |
|---|---|---|
| MUFG Intime | `in.mpms.mufg.com/Initial_Offer/public-issues.html` | Shown but not checked; submitted by the app |
| Cameo | `ipostatus1.cameoindia.com` | Yes, typed by the user |
| Skyline | `skylinerta.com/ipo.php`, then the PAN form | No, submitted by the app |
| Purva | `purvashare.com/investor-service/ipo-query` | No, submitted by the app |
| MAS Services | `masserv.com/opt.asp`, then the issue's PAN search | No, submitted by the app |

If a submitted page shows no result within a few seconds (for example, MUFG turns its
CAPTCHA check back on), the app asks the user to complete the page. The app never tries to
solve a CAPTCHA. The page is excluded from Android autofill, so PANs
typed into it are not saved by an autofill service, and the PAN only ever goes to the
registrar. If a result can't be read, it stays on screen for the user.

Integrated Registry currently has no public allotment page (`ipo.integratedregistry.in` is a
staff login), so its issues link to the registrar's website.

## Google News RSS

Company headlines come from Google News search RSS, parsed on the device. Its terms allow
personal, non-commercial use.
