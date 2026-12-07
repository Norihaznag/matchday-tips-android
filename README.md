
# Whispers for Android

Whispers is an original football information and analytics app. It contains fixtures, results, standings, recent form and head-to-head history. It does not publish betting picks, odds, bookmaker links or wagering recommendations.

## Data provider

The app uses the football-data.org API through a Cloudflare Worker proxy.

1. Create an account at https://www.football-data.org/client/register.
2. Review and accept the provider's current terms for this application.
3. Deploy the Worker in `backend/worker` and store the API token as the Worker secret `FOOTBALL_DATA_TOKEN`.
4. Set the Worker URL as GitHub Actions secret `WHISPERS_API_BASE_URL`.

The Worker caches responses to reduce API usage. The free plan covers the 12 supported competitions (Champions League, Primeira Liga, Premier League, Eredivisie, Bundesliga, Ligue 1, Serie A, La Liga, Championship, Brazil's Serie A, World Cup and European Championship), with delayed scores/schedules, fixtures and league tables, and 10 calls/minute. The app can be distributed worldwide, but the free data plan does not provide worldwide competition coverage; a broader plan may be required later. Scores and schedules are delayed on this tier.

The app displays the required attribution: **Football data provided by the Football-Data.org API**.

## Graphics and fonts

No club or league crests are bundled. The provider's terms say team logos and profile photos remain copyrighted by their owners and require separate consent. Whispers uses original typographic team initials. Inter is bundled under the SIL Open Font License; see `app/src/main/assets/licenses/Inter-OFL.txt`.

## AdMob

Debug builds use Google's test app and banner IDs. Before production:
1. Register Whispers in AdMob.
2. Create an AdMob App ID and banner ad unit.
3. Create applicable privacy messages under AdMob Privacy & Messaging.
4. Add GitHub secrets `ADMOB_APP_ID` and `ADMOB_BANNER_ID`.

Google Mobile Ads SDK and UMP are integrated. The app requests consent information on launch and initializes ads only when the UMP flow permits it. Test IDs are used in debug builds.

## Play release

Create and back up your own upload keystore. Do not commit it to GitHub. Add repository secrets:
- `SIGNING_KEYSTORE_BASE64`
- `SIGNING_KEY_ALIAS`
- `SIGNING_STORE_PASSWORD`
- `SIGNING_KEY_PASSWORD`
- `WHISPERS_API_BASE_URL`
- `ADMOB_APP_ID`
- `ADMOB_BANNER_ID`

Then run the **Build Whispers Play AAB** workflow. It refuses to build a release if required values are missing.

## Build locally

JDK 17, Android SDK Platform 36 and Gradle 8.11.1.

Debug APK: `gradle :app:assembleDebug`  
Play bundle: after configuring the release values, `gradle :app:bundleRelease`.

## Privacy policy

A draft is in `docs/privacy-policy.html`. Replace the contact placeholder, publish it at a stable public HTTPS URL and use that URL in Play Console and AdMob. Complete the Play Console Data safety form accurately after checking SDK disclosures.

## Current limitations

- Free data tier: up to 12 competitions, subject to the provider's coverage.
- No official team or competition crests are included.
- Live-score availability is not included in the free plan.
- Google Play and AdMob approval are not guaranteed.

## Commercial-use confirmation

The public Football-Data.org general terms describe one API key per application, fair use and visible attribution, but they do not clearly spell out ad-supported commercial use of the free tier. Because Whispers will show AdMob ads, obtain written confirmation from Football-Data.org before the public launch (support contact on their terms page: daniel@football-data.org). Do not move the API key into the Android app. The free plan is limited to the 12 listed competitions and 10 requests/minute.
