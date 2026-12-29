# Portal

[![Get it on Google Play](https://img.shields.io/badge/Google%20Play-get%20it-34A853?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=com.portal.tv)
[![Release](https://img.shields.io/github/v/release/plecos/portaltv?label=release)](https://github.com/plecos/portaltv/releases/latest)
[![Release build](https://img.shields.io/github/actions/workflow/status/plecos/portaltv/release.yml?label=build)](https://github.com/plecos/portaltv/actions/workflows/release.yml)
[![Tests](https://img.shields.io/github/actions/workflow/status/plecos/portaltv/ci.yml?label=tests)](https://github.com/plecos/portaltv/actions/workflows/ci.yml)
[![License: PolyForm Noncommercial](https://img.shields.io/badge/license-PolyForm%20Noncommercial%201.0.0-blue)](LICENSE)
[![Android 14+](https://img.shields.io/badge/Android-14%2B-3DDC84?logo=android&logoColor=white)](#quick-install)
[![Android TV and Google TV](https://img.shields.io/badge/platform-Android%20TV%20%7C%20Google%20TV-4285F4?logo=googletv&logoColor=white)](#quick-install)
[![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)

<a href="https://buymeacoffee.com/portal.tv"><img src="https://img.buymeacoffee.com/button-api/?text=Buy%20me%20a%20coffee&emoji=%E2%98%95&slug=portal.tv&button_colour=FFDD00&font_colour=000000&font_family=Inter&outline_colour=000000&coffee_colour=ffffff" alt="Buy me a coffee" height="48"></a>

A home-screen launcher for Android TV and Google TV. It replaces the stock launcher with a clean home screen that has a live video background, the time and weather, your apps, per-person profiles, parental controls, a screen saver, and a search box that can find apps, chat with your own AI, and search the web.

Android 14 or newer (`minSdk 34`). Package `com.portal.tv`. Website: [getportaltv.net](https://getportaltv.net). If Portal is useful to you, you can [buy me a coffee](https://buymeacoffee.com/portal.tv).

> **Source-available, not open source.** Portal is free for personal and other noncommercial use under the [PolyForm Noncommercial License 1.0.0](LICENSE). Commercial use needs a separate license: write to license@getportaltv.net. If you share it, modified or not, keep the notices in [NOTICE](NOTICE). See also [CONTRIBUTING](CONTRIBUTING.md) and [third-party notices](THIRD_PARTY_NOTICES.md).

## Quick install

**Easiest: [get Portal on Google Play](https://play.google.com/store/apps/details?id=com.portal.tv)** and install it on the TV like any app; Play keeps it updated. (Once a day the Play build asks Google Play whether there is a newer version, and if so shows an Update button that leads to Portal's page on Google Play; Check automatically in Settings, System, Updates turns that off. The Play build doesn't self-update or install extensions from the catalog; see [Build](#build).) The rest of this section is for the GitHub build: a release APK you load yourself.

You need `adb` (part of the Android SDK platform-tools) and a way to reach your TV. Turn on Developer options on the TV (Settings, Device Preferences, About, press Build several times), then enable USB debugging and network debugging.

### From the TV itself

Once Portal is installed (for example from the release APK), its first-run setup can do the rest without a computer. It walks you through turning on Developer options and Wireless debugging, then connects to the TV's own debug service (the TV asks you once to allow it: choose Always allow) and does what the script below does: turns off the TV's own home screen, makes Portal the home app, allows alerts over other apps and voice search, and makes Portal the TV's screen saver in place of its ambient mode, so it also starts over other apps. You can turn Wireless debugging off afterwards. Settings, System, Restore the TV's own home screen undoes the launcher and screen saver changes. If your TV doesn't offer Wireless debugging (it needs Wi-Fi on some TVs), the setup falls back to asking for each permission, and the script below still does everything.

Basic TV mode: tested on a TCL Google TV (Android 14) that was factory reset and set up as a **Basic TV** instead of a Google TV. Developer options, Wireless debugging and installing Portal with `adb` all still worked, the setup above finished normally, and installing other apps and creating profiles worked afterwards. Other TVs may differ, so if Developer options or Wireless debugging is missing in Basic TV mode, switch the TV to Google TV mode, or use the script below from a computer.

### One script

[`scripts/install.sh`](scripts/install.sh) (macOS, Linux) and [`scripts/install.ps1`](scripts/install.ps1) (Windows PowerShell) do every step below in one go: connect, install, make Portal the home screen, make Portal the TV's screen saver in place of its ambient mode, and start Portal. They are safe to run again.

```bash
scripts/install.sh 192.168.1.20
```

```powershell
.\scripts\install.ps1 192.168.1.20
```

With no APK given they use a `portal*.apk` in the current folder, then your release build, then download the latest GitHub release (this needs the [GitHub CLI](https://cli.github.com) installed and signed in with `gh auth login`). Options:

| Bash | PowerShell | |
|---|---|---|
| `--apk FILE` | `-Apk FILE` | install this APK |
| `--keep-launcher` | `-KeepLauncher` | leave the stock launcher alone |
| `--keep-screensaver` | `-KeepScreensaver` | leave the TV's screen saver alone |
| `--restore` | `-Restore` | undo the launcher and screen saver changes |

### By hand

**1. Connect to the TV.**

```bash
adb connect <tv-ip>:5555
```

If the connection fails on a recent adb, set `ADB_MDNS_OPENSCREEN=0` first.

**2. Install the APK.** Either use a prebuilt one or build it (see [Build](#build)):

```bash
adb install -r portal-1.0.0-build1-release.apk
```

**3. Make it the home screen.** Press Home on the remote and choose Portal if the TV asks. If the stock launcher still wins, list what answers Home and turn those off for your user:

```bash
adb shell cmd package query-activities --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME
adb shell pm disable-user --user 0 <stock-launcher-package>
adb shell cmd role add-role-holder --user 0 android.app.role.HOME com.portal.tv
```

Repeat the `pm disable-user` for each package the first command lists, except `com.portal.tv` and `com.android.tv.settings` (its `FallbackHome` has to stay). Disabling one launcher can reveal another, so run the list again until only those two are left. On Google TV devices that is usually `com.google.android.apps.tv.launcherx` and `com.google.android.tungsten.setupwraith`.

To undo that later: `adb shell pm enable --user 0 <package>` for each one you disabled.

**4. Make Portal the TV's screen saver.** Google TV's ambient mode (`com.google.android.apps.tv.dreamx`) would draw over Portal. Making Portal the TV's screen saver replaces it, and lets Portal's screen saver (your videos with the time and weather) start over other apps too, once the TV has been idle for Portal's "Start after" time. From adb (the last line is the start time in milliseconds, here 10 minutes):

```bash
adb shell settings put secure screensaver_components com.portal.tv/com.portal.tv.screensaver.ScreensaverService
adb shell settings put secure screensaver_enabled 1
adb shell settings put secure screensaver_activate_on_sleep 1
adb shell settings put system screen_off_timeout 600000
```

Portal's own setup does this for you, and Settings, Screen Saver, Also over other apps turns it on or off. Portal keeps the TV's start time (`screen_off_timeout`) the same as its "Start after" setting, and "Start after: Off" stops the screen saver everywhere. After setup Portal is allowed to change those two settings itself, so changing "Start after" needs no Wireless debugging.

To give the TV's own screen saver back, clear Portal's:

```bash
adb shell settings delete secure screensaver_components
adb shell settings delete secure screensaver_activate_on_sleep
adb shell settings put secure screensaver_enabled 1
```

If you would rather have no screen saver over other apps, turn the TV's off instead (Settings, System, Ambient mode, start time Never; older Android TV: Settings, Device Preferences, Screen saver) or run `adb shell settings put secure screensaver_enabled 0`. Portal's screen saver still starts from its home screen.

**5. First run.** Portal asks you to create a profile (a plain Portal profile, or one linked to a Google account). That's all the setup it needs. Everything else is optional and lives in Settings.

> Updating: the GitHub build can update itself. Settings, System, Updates checks GitHub for a newer release, shows what's new, and downloads and installs it when you ask. Once a day, when the home screen comes up, Portal also looks by itself, and if there is a newer version an Update button appears next to the profile, search and settings buttons; select it to go straight to the update. Turn the daily look off with Check automatically in the same place (Settings also looks when it opens, at most every six hours, unless that is off). It never downloads or installs anything without you. Android asks you to confirm with its own "Do you want to update this app?" screen, then Portal restarts. The download is about 150 MB. Portal checks that the file is complete, matches GitHub's checksum, and is signed with the same key as the installed app before it hands it to Android, which would refuse a different key anyway. Updating needs Portal to be allowed to install apps; setup turns that on over adb, and if it wasn't, Portal turns it on itself the first time over Wireless debugging. You can still install a newer build with `adb install -r` (or run the script again). Your profiles and settings are kept as long as the new APK is signed with the same key.
>
> Switching between a debug build and a release build is different. They are signed with different keys, so Android refuses the install until you run `adb uninstall com.portal.tv`, and that erases the app's data.

## What it does

- **Home screen:** time (with seconds, if you turn them on in Settings) and weather, your apps in tiles, icons, or a list, grouped into Frequently Used and All Apps. Hold select (or press Menu) on an app to hide it, move it, open its app info, or uninstall it. A fresh start of Portal, and choosing a profile, opens with a ring that draws itself and breathes while the home screen is built out of sight, then grows to reveal it with its background already playing (any key skips it). Opening an app flies its icon to the middle of the screen while the home screen dims and the name appears (it follows Android's animation setting).
- **Backgrounds:** video, an animated color shader (11 styles in 16 colors, with an optional slow color-cycling mode), your own photos and videos (see [Your own photos and videos](#your-own-photos-and-videos)), or off. A speed setting slows or quickens the video and the shader. Pick one video, or Random for a different one each day. Holiday videos play on the days around each holiday (Halloween, Thanksgiving, Christmas and New Year's to begin with). In Settings, Videos, Holidays you give a holiday as many videos as you like (a different one plays each day), add more holidays such as Valentine's Day, Easter or Mother's Day or make your own, change when each one starts, and remove the ones you don't want. A birthday video plays for birthdays you add.
- **Profiles:** each person has their own apps view, usage history, background, weather units and search settings (the screen saver is one setting for the whole TV). Profiles can be linked to a Google account (sign in with a QR code).
- **Reminders:** in Settings, Reminders, a profile adds reminders with a title, a date and time, and an optional repeat (every day or every week). When one is due, a card with the name and picture of the profile that set it shows across the top of the screen, over whatever app is open and whoever is using the TV, with a tone. Each reminder has its own settings: the tone (No sound, Beeps, Chirp, Prompt or Alert, plus any sounds the TV itself offers; choosing one plays it), whether the card goes away by itself after 30 seconds and leaves the remote to the app underneath, or stays until you dismiss it, and an optional Snooze button (5, 10, 15 or 30 minutes; it adds the reminder again that much later). A card with a Dismiss or Snooze button takes the remote until you choose; Back dismisses it. It needs the Display over other apps permission; without it a reminder is an ordinary notification. A reminder that came due while the TV was off can be shown when it is next on, shown only if it is under an hour late, or skipped (a setting in Settings, Reminders). Reminders start again after the TV restarts. Kid profiles can't set them.
- **Kid profiles:** only the apps a parent allows, a small Settings with just the background, app layout and weather units, a parent PIN to leave the profile, a daily time limit and a bedtime, the time left shown over apps only now and then, starting once 2 hours or less are left (at 2 hours, 1 hour, 30, 15 and 5 minutes, then a second-by-second countdown for the last minute), colored green over 30 minutes, yellow from 30 minutes to 1 minute, and red for the countdown, and a full-screen lock when time is up. The PIN is entered on a remote-friendly picker that doesn't show which digits you press.
- **Parent PIN:** a four digit PIN, set in Settings, Family, that guards leaving a kid profile and changing what kids and extensions may do. On an adult profile, once it has been entered it isn't asked again for a while: 10 minutes by default, or until the profile is switched. Each profile chooses this for itself in Settings, Family (on or off, and for 1, 5, 10, 15, 30 or 60 minutes), the time is counted from when the PIN was entered, and it is forgotten when the TV turns off or Portal restarts. A kid profile never skips the PIN, and changing or removing the PIN always asks.
- **Waking the TV:** with more than one profile, or a profile with a code, Portal comes back to the profile picker after the TV has been off or restarted, with the last profile selected. To return over another app as the TV wakes, Portal must be the home app and have Display over other apps; otherwise the picker shows the next time Portal is on screen. If Android has closed Portal completely and it misses the TV going off, it starts at the picker when it was last on screen 3 hours ago or more (a shorter time off can go unnoticed, and 3 hours or more in another app can bring the picker too).
- **Screen saver:** your videos fade through (or, if you set its type to Shaders, a slowly moving shader in the style and color you pick, or to My photos, your own photos and videos) while the time and weather bounce around the screen like the logo on an old DVD player (or sit in a corner that changes every minute, or are left off; the weather under the time can be switched off too, and seconds switched on). It is one setting for the whole TV, the same whichever profile is in use, and doesn't follow a profile's background. From Portal's home screen it starts after the idle time you choose. Setup also makes Portal the TV's screen saver, so it starts over other apps too, such as a paused video, after the same time (Settings, Screen Saver, Also over other apps turns this on or off). It can dim or go dark at night.
- **Extensions:** other people's apps can add tiles, buttons and text, a settings page, a home screen background, reminders and cards to Portal, and nothing happens until an adult allows it. Find and install them from a signed catalog. Even the weather is one (it comes with Portal), so another source or page can replace it. See [Extensions](#extensions).
- **Search:** find installed apps as you type, speak to it, or ask an AI. With tool calling the AI can open apps, see your app names (if you allow it), search the web and look after your reminders: add one (with a tone, manual or automatic dismissal and a snooze), list them, change one and delete one. It only sees the active profile's reminders, it shows every addition, change and deletion and waits for you to confirm before anything happens, and kid profiles don't get reminders. The AI's replies can be read aloud with the TV's own voice: after a question you spoke (the default), always, or never. Each profile chooses, in Settings, Search.
- **Weather:** current conditions, 12 hours and 10 days, plus sunrise and sunset, UV, wind gusts, pressure, visibility, rain and air quality, and the moon (phase, how much is lit, next full and new moon, moonrise and moonset). The page sits on a weather video if you add one, or a drawn animated sky (sun, stars, clouds, rain, snow, fog, lightning) if not. Location is your city or a rough one from your connection. In the US, active National Weather Service alerts show as a colored badge on the home screen and as cards on the weather page (select one for the full text); turn them off in Settings, Weather. A severe alert (a Severe or Extreme warning such as Tornado, Severe Thunderstorm or Flash Flood, or a Tornado Watch) also shows as a red banner on the home screen and, when a new one is issued, as a red banner with a tone over whatever app is open for about 30 seconds (it checks every two minutes and needs the Display over other apps permission; Settings, Weather has a switch). A radar card loops recent rain and snow over a dark map, with buttons to zoom (to street level; the rain is stretched past its source's detail), pause and play, switch the map (dark, light, satellite, streets, topo), move the map with the arrow keys, and open it full screen (Back returns). Move the map to your house and press the pin button to save that spot as the location for the forecast, radar and alerts (it applies to every profile; Settings, Weather can go back to automatic); in the lower 48 it uses the National Weather Service's radar mosaic, elsewhere RainViewer. OK on the map also pauses and plays. The weather comes from an extension (see [Extensions](#extensions)): with no weather provider installed, Portal shows no weather at all, not the last it had, and Settings, Weather says what to do instead (install Portal TV Weather, which comes with Portal, or find another under Extensions, Browse extensions).

## Languages

Portal follows the TV's language: English, or Latin American Spanish on a TV set to Spanish. The AI is asked to answer in the same language. Two things stay in English because they come from elsewhere: US National Weather Service alerts, and what the extension catalog says about each extension.

To add a language, copy each `values/strings.xml` (in `app`, `weather-core` and `weather-extension`) to a folder for it, such as `values-fr`, and translate it. `core_language` and the date patterns in `weather-core` are part of the translation. `TranslationsTest` checks that nothing is missing.

## Extensions

An extension is an ordinary Android app, made by someone else, that tells Portal what it offers. Portal never loads or runs an extension's code: it reads a small declaration in the app's manifest and opens the extension's own screens like any other app. An extension can add:

- **Tiles** among your apps, which can be hidden, moved and found by search like any app.
- **Buttons and text** in the top bar (next to the profile, search and settings buttons) and under the clock, each with a small extension badge. Portal draws them itself, and an extension can't remove or change Portal's own buttons, the weather, alerts or a kid's time left.
- **A settings page,** opened from Settings, Extensions.
- **A home screen background** that the extension draws, chosen under Settings, Background.
- **Reminders and cards** shown over other apps, the same way Portal's own reminders are, and the current weather and rough location.
- **The weather source:** where Portal gets the forecast, alerts, city search and radar. Portal asks the extension, checks what comes back, and draws it itself, so the source never sees your profiles.
- **The weather page:** the full-screen page that opens from the home screen's time and weather. A weather page reads the report through Portal and never contacts a source itself.

Portal's own weather (Open-Meteo for the forecast, the National Weather Service for US alerts and radar) is one of these: a first-party extension, **Portal TV Weather**, that comes inside Portal and is also listed in the catalog. Setup offers to install it after you create your profile (install or skip; Android asks you to confirm, and may first ask you to let Portal install apps, which it calls "unknown apps" because they don't come from the Play Store). A Portal that was upgraded, so has no setup to show, explains it once on an adult's home screen with Install or Not now, and only on a TV the extension has never been on; Portal never opens Android's installer by itself, and Settings, Weather can install it later. It updates through the catalog like any other. Portal allows that one package for the two weather things automatically, and only when it is signed with Portal's own key. After that an adult can switch it off or choose a different source or page under Settings, Weather, and there is one of each at a time, with no fallback. Settings, Weather shows the choice of source and of page only when there is something to choose between (a second one installed and allowed); until then a line says which extension provides the weather. The forecast, alerts and radar of a source another person made are never given more trust than any other extension's: Portal checks every value and decides the place, the city name and the credit shown.

### Using them

1. **Install one.** Settings, Extensions, **Browse extensions** opens a full-screen grid of what the catalog lists. Search it by words or tag, select a card for details (author, licence, what it asks to do in plain words, signer, version, size and source link), then **Install**. Android always asks you to confirm the install itself. You can also install an extension's APK like any other app.
2. **Allow it.** A new extension starts as "Needs your permission". Open it in Settings, Extensions, turn on only the things you are happy with, and save. Each thing is allowed one at a time, a capability added in an update stays off until you allow it, and a parent PIN is asked for if one is set (or you are asked to set one first). Installing and changing what an extension may do both ask for the PIN (not again for a while after you entered it, see Parent PIN above). In the list, a solid amber shield with an exclamation mark means nothing it asks for is allowed yet, and a half-filled shield means only some of it is; no shield means everything it asks for is allowed.
3. **Stay in control.** What was allowed is forgotten when the app is uninstalled. If the app ever turns up signed by someone else, nothing stays allowed until an adult allows it again. Opening a tile or button is checked again every time.

Kid profiles never see Extensions in Settings, and get no extension items. A parent can allow one extension tile for a kid in Manage apps.

### The catalog

The catalog is a list of extensions that people have submitted, at getportaltv.net/extensions. Each entry is a link, a checksum and the signer's fingerprint, and authors host their own APKs. It is a review by pull request, **not an audit**: being listed means a person read the entry and checked the source link, not that the extension is safe.

- **It is signed.** Portal reads the catalog only if it carries a valid signature from a key built into the app, is newer than the last one it saw, and has not expired. Anything else is refused and the last good copy is kept.
- **Installs are checked against it.** Before Android's confirmation screen, Portal checks the file's size, SHA-256, package, version, signer and requested capabilities against the entry. A listing can't be reviewed for one thing and ship another.
- **Withdrawals reach installed extensions.** If the catalog withdraws an extension, or everything one signer made, Portal switches it off, forgets what was allowed and offers to uninstall it, even if the author changed the signing key. Portal keeps its copy up to date by itself once a day, but only while at least one extension is installed, and the request carries nothing about your TV.
- **Paid extensions** are listed as "Get it on Google Play" with their price. Portal never handles money.
- **Extensions that aren't in the catalog** say so on their page, with a stronger warning before you allow something new.

So far the catalog lists Portal TV Weather, Scenic Travel and Kanopos. To get an extension listed, follow [docs/CATALOG.md](docs/CATALOG.md); the entries live in [plecos/portaltv-extensions](https://github.com/plecos/portaltv-extensions).

### Trust

Extensions are separate apps made by other people. Portal can't vouch for them, can't see what they do inside their own apps, and they are not covered by its no-ads, no-tracking promise. What an extension does with your data is between you and its author.

### Writing one

You need no SDK and no library: any Android app, in any language, can be an extension. Start with [docs/EXTENSIONS-QUICKSTART.md](docs/EXTENSIONS-QUICKSTART.md), which has a working sample running in ten minutes. [docs/EXTENSIONS.md](docs/EXTENSIONS.md) is the contract, [docs/EXTENSIONS-ARCHITECTURE.md](docs/EXTENSIONS-ARCHITECTURE.md) explains how trust and permissions work, and `sample-extension/` and `conformance-extension/` are in this repository.

## Search and the AI

Search has three levels per profile: Off, Apps only, and Apps + AI. Kid profiles start Off and only a parent (with the PIN) can change it. Kids on Apps + AI are told the user is a child and to keep answers age appropriate, and they never get web search.

**The AI service** (Settings, Search) is one of OpenAI, Anthropic (Claude), Google Gemini or OpenRouter with your own API key, or **your own server**: anything OpenAI-compatible, such as llama.cpp, Ollama or LM Studio on your network. The hosted services are reached through their OpenAI-compatible addresses; each keeps its own key and model, so switching between them loses nothing.

- **API key:** choose **Enter on your phone** and scan the code: it opens a one-time page, served by the TV on your home network, where you paste the key and press Save (a second code opens the service's page for making a key). Or type it with the remote. Keys are stored encrypted. The page works once and for five minutes, and is plain `http://` on your own network.
- **Model:** pick from the service's own list (hosted services list only their chat models), or type a name.
- **Let the AI see your app names** (on by default): with it on, the AI can ask for the names of the apps it may open, to suggest or find one. Only names are sent, to your AI service; apps hidden from the profile's home screen and apps a kid's profile isn't allowed are left out. With it off the AI can still open an app you name.
- **Your own server:** enter its address, for example `http://192.168.1.50:8080/v1`. Plain `http://` is accepted only for addresses on your own network; anything else must be `https://`. The model is optional ("Server default"), and so is the key.
- Set **Context size** to what your model really supports. Portal summarizes older messages before the chat fills it.
- Press **Test connection** to check the setup.

**Opening apps, web search and reminders need tool calling.** With llama.cpp, start `llama-server` with `--jinja` and use a model that supports tools. If a server refuses tools, Portal falls back to a plain chat and says so; pressing Test connection tries tools again.

**Web search** (Settings, Search, Web search for the AI) is off until you pick one of these. DuckDuckGo isn't offered: it has no search API and turns automated searches away.

| Service | Setup |
|---|---|
| SearXNG | Your own server's address. JSON output must be on: in `settings.yml`, list `json` under `search: formats:`. |
| Brave Search | An API key from Brave. |

## Get the source

```bash
git clone https://github.com/plecos/portaltv.git
```

## Build

Requirements: Android Studio (or the Android SDK) and any JDK 17 or newer to start Gradle. The project pins Gradle's own Java to version 25 (`gradle/gradle-daemon-jvm.properties`), which Gradle downloads on first use. The app itself compiles for Java 11.

```bash
./gradlew assembleDebug installDebug     # debug build onto a connected device
./gradlew assembleGithubRelease          # signed release build (GitHub)
./gradlew bundlePlayRelease              # signed app bundle for Google Play
./gradlew testDebugUnitTest              # unit tests, both builds
```

The release APK is written to `app/build/outputs/apk/github/release/app-github-release.apk`.

There are two builds of Portal. The **GitHub** build (the one on the releases page) updates itself and installs extensions from the catalog, with the weather extension built in. The **Google Play** build does neither, because Google Play doesn't allow it: Play updates Portal (the app only asks Google Play whether a newer version is out, and shows an Update button that opens its page there), and extensions, the weather one included, come from Google Play ([Portal TV Weather](https://play.google.com/store/apps/details?id=net.getportaltv.weather)). Everything else is the same.

### Local configuration

Create or edit `local.properties` in the project root. It is git-ignored, so secrets stay out of version control.

```properties
# Google sign-in client (see "Google sign-in" below). Releases get Portal's from the repository secrets.
GOOGLE_TV_CLIENT_ID=...
GOOGLE_TV_CLIENT_SECRET=...

# Release signing. Without these the release build comes out unsigned and can't be installed.
RELEASE_STORE_FILE=/Users/you/.portal-signing/portal-release.jks
RELEASE_STORE_PASSWORD=...
RELEASE_KEY_ALIAS=portal
RELEASE_KEY_PASSWORD=...
```

Create a release key once, outside the project, and **back it up**. Losing it means you can never update an installed release in place:

```bash
keytool -genkeypair -keystore ~/.portal-signing/portal-release.jks -storetype PKCS12 \
  -alias portal -keyalg RSA -keysize 4096 -validity 10000
```

### Google sign-in

Linked profiles use an OAuth client of type "TVs and Limited Input devices", owned by Portal's Google account (Google Cloud Console, Google Auth Platform, Clients; published "In production" and asking only for `openid email profile`, so it needs no app review). Releases on GitHub and Google Play have it built in, from the repository secrets `GOOGLE_TV_CLIENT_ID` and `GOOGLE_TV_CLIENT_SECRET`, so Google profiles work with no setup on the TV.

Google assumes a TV app can't keep its client secret, so having it in a public APK is expected: Portal asks for nothing beyond the profile's name, email and picture and keeps no Google tokens, so a copied secret only lets someone run the same sign-in under Portal's name.

To build for yourself, put a client in `local.properties` as `GOOGLE_TV_CLIENT_ID` and `GOOGLE_TV_CLIENT_SECRET`. A build without one asks for a client ID and secret on the TV (Add profile, Google account) and keeps them encrypted. Without any client, Portal profiles still work.

## Versions, CI and releases

The version is automatic. `versionName` is `VERSION_MAJOR_MINOR` from `gradle.properties` (change it by hand for a bigger release) followed by the number of commits after the first, so the first commit is `1.0.0` and a later one is `1.0.42`. `versionCode` is the commit count plus `VERSION_CODE_OFFSET` (also in `gradle.properties`), which keeps it above builds made before the history was squashed. Every commit is therefore a newer build that installs over the last.

GitHub Actions (`.github/workflows`):

- **CI** runs the unit tests and lint on every pull request.
- **Release** runs only when the repository owner starts it by hand (Actions, Release, Run workflow, with `main` selected); merging to `main` never releases. It runs the tests and lint, builds and signs the release APK, and publishes it as a GitHub release tagged `v<version>`. The version comes from the commit count, so each run is the newest build so far.
- **Build for Google Play** builds the signed Google Play app bundles of Portal and the weather extension, by hand like Release, and keeps them as the run's artifacts to upload in the Play Console. It publishes nothing.
- **Website** publishes the `site/` folder to GitHub Pages when it changes on `main`.

The release workflow needs these repository secrets (Settings, Secrets and variables, Actions): `RELEASE_KEYSTORE_B64` (the keystore, base64), `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`, and `GOOGLE_TV_CLIENT_ID` and `GOOGLE_TV_CLIENT_SECRET` (Portal's Google sign-in client, see "Google sign-in"). Both release workflows stop if any is missing.

## Getting more videos

Settings, **Videos**, **Search/Manage Videos** searches for videos and downloads the ones you pick:

- **NASA** needs no key. It searches NASA's Image and Video Library, whose media is generally in the public domain (space, Earth from orbit, aurora and more). Some clips are interviews or news, so searches like "aurora" or "earth from space" work best.
- **Pixabay** is free but needs a free key that you paste in once (pixabay.com/api/docs). The key stays on your TV, stored encrypted, and Portal ships without one. Searches use Pixabay's safe search.
- Pexels is built in but switched off while it isn't issuing API keys.

When you pick a video you also choose what it is for: the **regular background**, **birthdays**, or one of your **holidays** (Halloween, Thanksgiving, Christmas and New Year's to begin with, plus any you add in Settings, Videos, Holidays). A holiday video plays on that holiday's days, and a birthday video plays on someone's birthday. With more than one for the same holiday or for birthdays, Portal rotates them by day. The Downloaded tab lets you change what a video is for, or delete it.

- Each download is a 1080p mp4 (4K is skipped), saved on the TV. The size is shown before you confirm, and anything over 400 MB is refused.
- Downloaded background videos appear in the video list and the screen saver, and the Downloaded tab shows the creator of each.
- Kid profiles can't search for or download videos. A parent can let a kid choose their own everyday video from the ones on the TV (Settings, Videos, with the parent PIN); a kid never sees the holiday or birthday settings.
- Pixabay asks that its videos are credited: the creator and service are shown with every download.

## Your own photos and videos

Settings, **Videos**, **My photos and videos**, **Add from your phone** shows a QR code. Scan it with a phone on the same Wi-Fi, choose photos and videos, and they go straight to the TV. No app, account or cloud service is involved.

- Show them on the home screen, the screen saver, or both. They play in a shuffled order: photos fade from one to the next (every 10 or 30 seconds, or 1 or 5 minutes) and videos play to the end. One can also be the background by itself. Portrait photos are shown whole, over a blurred copy.
- They stay on the TV, in the folder Android leaves out of backups. Photos are saved afresh at a size that suits a TV, without the place and time a phone writes into them. Videos are kept as they were sent.
- The page is served by the TV itself, at an address with a random code in it, and closes with the window on the TV or after ten minutes without use. Like the page for API keys it is plain HTTP, so on a network you share with strangers someone could watch what is sent.
- Every adult profile sees the same collection. A kid profile can use none of it until a parent chooses what they may have (My photos and videos, **For a kid**, with the parent PIN); the kid then picks from those for their own background, and can't add or delete any. What you add later isn't allowed until you say so. The screen saver is one setting for the whole TV, so it shows all of them whoever is using it.
- A video can be up to 1 GB, and Portal always leaves 500 MB free on the TV. Whether a video plays depends on the formats the TV can decode.

## Adding videos

Drop `.mp4` files into `app/src/main/assets/backgrounds/` and rebuild. Each one appears in Settings, Videos, and in the screen saver's list, named from its file name (`northern_lights.mp4` becomes "Northern Lights"). `default.mp4` is listed first.

- `birthday.mp4` is reserved for birthdays and never offered in the lists.
- `backgrounds/special/` holds the holiday videos that come with Portal, matched to the built-in holidays by the start of the file name: `halloween*`, `thanksgiving*`, `christmas*`, `new-years*` (also `new-year`, `new_year`). They aren't in the everyday video lists or the screen saver; they are offered when choosing a holiday's videos.
- `backgrounds/weather/` holds videos for the weather page, matched by the start of the file name: `clear*` (or `sunny*`), `partly*`, `cloud*` or `overcast*`, `fog*`, `rain*`, `snow*`, `storm*` (or `thunder*`). Add `night` to the name (`rain_night.mp4`) for an after-dark version. Without a matching file the page draws its own sky. They are never offered in the lists. Turn the weather background off in Settings, Weather.
- Prefer 1080p, and HEVC (H.265) for big files: it can be a fraction of the size of H.264 with no visible difference on a dimmed background. Android TV chips decode it in hardware.
- Videos are bundled into the app, so they add to its size, and each plays from a copy extracted on the TV.

## Project layout

```
app/src/main/java/com/portal/tv/
  ui/            home, settings, profile picker, weather, PIN picker
  search/        search panel, AI client, tools, web search, chat history
  kids/          the service that watches a kid's time and shows the reminders and countdown
  screensaver/   the screen saver view and system screen saver service
  background/    video playback and the daily/holiday picks
  mymedia/       the household's own photos and videos: receiving them from a phone, keeping and showing them
  repo/          profiles, kid schedules, apps, weather, usage
  settings/      per-profile settings, birthdays
  reminders/     reminders, the watcher service that shows them
  extensions/    finding, checking and allowing extensions, the host API they call, the catalog
  auth/          Google sign-in (device flow)
app/src/main/assets/backgrounds/   background videos
weather-core/                      the weather model, the source protocol and the pieces a weather source and a weather page share
weather-extension/                 the extension that ships inside Portal: Open-Meteo forecast, National Weather Service alerts and radar, and the weather page
sample-extension/                  a complete example extension; conformance-extension/ checks Portal refuses a badly behaved one
docs/                              EXTENSIONS.md (the contract), EXTENSIONS-QUICKSTART.md, EXTENSIONS-ARCHITECTURE.md, CATALOG.md
scripts/                           install.sh and install.ps1
app/src/test/                      unit tests
```

## Known limits

- Kid time limits count only apps opened from Portal. Opening an app by voice through the TV's assistant bypasses them, and Portal can't force-close an app that is already running; it sends the child back to Portal and asks the app to pause.
- Voice input needs a speech recognizer on the TV; the mic button only appears if one exists.
- Extensions are other people's apps. Portal checks who signed them, shows what they ask for and lets an adult allow each thing, but it can't audit what an extension does inside its own app. A catalog entry is a review by a person, not a guarantee.
- Portal can't see Google accounts or switch the TV's own Google TV profile; its profiles are separate from the TV's.

## License

Copyright 2026 Portal TV. PolyForm Noncommercial License 1.0.0; see [LICENSE](LICENSE) and [NOTICE](NOTICE). The background videos come from Pixabay and Pexels and keep their own licenses.
