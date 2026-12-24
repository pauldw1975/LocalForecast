# Local Forecast for Android — v1.4

An independent, personal-use native Android viewer of weather data served by WRAL.com. It is not the official WRAL app and has no affiliation with WRAL.

## Updating from versions 1.0 through 1.3
Install the v1.4 APK signed with the original signing key directly over the original app; do not uninstall first.
The original v1.4 release uses the package name `com.paul.localforecast`, original signing certificate, and a higher Android version code (5). The same `forecast` preferences file preserves the selected city, favorites and existing forecast cache.

## What's new in v1.4
- A **Sun & Moon** tab shows WRAL's sunrise, sunset, solar noon, civil dawn and dusk, daylight duration, moon phase, illumination, moonrise and moonset for the selected city.
- Each event displays its actual date and local time. WRAL sometimes returns sunrise/sunset for a different date (e.g. around midnight), or moonrise and moonset on different dates. These are labeled rather than silently treated as today's times. The almanac's separate historical date is not used for these events.
- Current conditions, hourly forecasts, and daily details show wind gusts and humidity from WRAL. Hourly conditions also show the source's feels-like temperature. Weekly rows show daytime gusts and humidity; day details show daytime and nighttime values. Daily forecasts do not supply a dedicated feels-like value, so it is not estimated.
- Additional measurements are rendered as high-contrast 16sp values; missing fields are displayed as an em dash. Astronomy updates independently of the weather forecast and has its own selected-city cache.
- No changes to favorites, the package ID, or signing key.

## What's new in v1.3
- A dedicated **Map** tab embeds WRAL's own live iControl interactive radar. The map is not redrawn or approximated by this app; the controls, layers, panning, zoom and playback are served by WRAL.
- Radar begins at the coordinates of the currently selected city. Switching favorites while on the map updates the radar location.
- **Center city** returns to the selected city's coordinates; **Full screen** expands the map (tap **Exit full screen** or Android Back to return); **Browser** opens the same radar URL in the browser.
- WRAL's map may store settings in its own cookies and web storage. The app does not guarantee that WRAL preserves every choice or zoom level between sessions, location changes or rotations.
- Live radar requires internet connectivity and a functioning Android System WebView/Chrome installation with hardware acceleration. If the main page fails or the renderer stops, retry or use the browser fallback.
- No GPS permission, account or other location provider is added; only the coordinates of the selected city are passed to the map.

## What's new in v1.2
- Seven-day forecast high and low temperature labels are equally prominent at 20sp.
- Precipitation chances and hourly wind speed are 16sp medium-weight text; the precipitation and low temperature blue is darker.
- Hourly temperature is 22sp. Slightly taller, flexible-height rows accommodate the larger fonts and support larger system text settings. Narrow screens place supporting information on a second line.
- Favorites and WRAL forecast data behavior are unchanged.

## Use
- The first launch automatically loads Dunn, NC. Select **Change city** to enter a US city/state or ZIP code. Confirm the result; the city is remembered.
- Tap the star next to the current city to save or remove it. **Favorites** opens the saved locations list; tap a city to switch, **Add city** to search and save another, or **Remove** to delete an entry. The first launch of v1.1 seeds Dunn and your previously selected city (if different). Favorites are stored locally and remain after closing the app.
- Select **7-day forecast** or **Hourly forecast**. Tap a day for its detailed daytime/night forecast and, when available, an hourly shortcut.
- Use **Refresh** for fresh observations and forecasts. The source generates typically about 72 hourly entries; not every day of a seven-day forecast has hourly entries.
- Fahrenheit, mph, and forecast-location local time are used. Missing numerical fields use an em dash, not zero.
- The last complete successful snapshot can be shown offline, with a warning if the refresh fails. Date/time stamps identify the data's age.
- The app needs internet access but no device GPS/location permission, account, or analytics. It requests forecast coordinates at WRAL. If WRAL's city search has no match, the Android geocoding service may be used for the typed city; city/ZIP confirmation is required before forecast retrieval.
- This is not a severe-weather alerts app.

## Data
The app calls the live endpoints used by WRAL's public weather website:
- https://api.wral.com/geo/v1/search
- https://api.wral.com/geo/v1/zips/{zip}/cities
- https://api.wral.com/wxdata/v2/conditions/point
- https://api.wral.com/wxdata/v2/forecast/daily/point
- https://api.wral.com/wxdata/v2/forecast/hourly/point
- https://api.wral.com/wxdata/v2/almanac/point

The Map tab navigates to WRAL’s public interactive radar at https://icontrol.wral.com/latest/index.html with the selected city coordinates. External navigation is restricted to user-clicked HTTPS links opened in the browser.

Data availability and schemas are controlled by WRAL and may change. The app does not substitute forecasts from another provider.

## Build from source
Install Java 17 or 21 JDK, Android SDK Platform 34 and Build Tools 34.0.0 (including aapt2, d8, zipalign, apksigner). Then, on Linux or WSL:
```bash
export ANDROID_HOME="$HOME/Android/Sdk"
./build.sh
```
The signed output is `build/LocalForecast.apk`. The app uses Android API 26 (Android 8.0) or later.

**Signing:** The signing key and its credentials are deliberately excluded from this repository. To install an update over an existing Local Forecast installation, use the original development keystore from your private backup and keep it outside version control. Place it at `signing/debug.keystore` or set `KEYSTORE_PATH` to its location. The original key alias is `localforecast`. Do not commit the key or its passwords.

For a fresh installation, you may instead create your own Android signing keystore (with a distinct key) and set `KEYSTORE_PATH` and `KEY_ALIAS`; that APK will not install over a copy signed with the original key. Use a securely managed, separate release key for public app distribution.

The build prompts for the keystore password; on noninteractive systems supply `KEYSTORE_PASSWORD` as an environment variable. Set `KEY_PASSWORD` if the private key uses a different password. Keep these credentials out of Git and shell history. The build does not automatically generate a signing key.

Optional build-tool overrides: ANDROID_JAR, BUILD_TOOLS_DIR, ECJ_JAR (if javac is unavailable).

## Verification
The live WRAL responses were checked for Dunn and other example cities, as were the daily/hourly data shape, timezone, and ZIP lookup. Run tests/ForecastDataTest.java using a Java org.json library and four WRAL response JSON files (city search, ZIP lookup, daily and hourly) if needed. APK signature and manifest can be checked with the Android build tools.
`tests/FavoriteLocationsTest.java` checks upgrade defaults, add/remove, deduplication, persistence and preservation of an empty list.
`tests/RadarUrlTest.java` checks the selected-city radar URL, decimal formatting and main-frame navigation allowlist.

`tests/AstronomyTest.java` checks event dates, time zones, missing fields, moon phase formatting and daylight duration, and reads WRAL response files for current, daily, hourly and almanac data.
