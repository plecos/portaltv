# Extensions: a deep dive (YouTube)

Video 3 of the deep-dive series (see `../SERIES.md`). About 4 minutes, 1920×1080, 30 fps, recorded like videos 1 and 2
(emulator at 1080p, no window). Each scene's narration is in `narration/NN_name.txt`, all of it in `narration-full.txt`.

Facts checked against the code (`extensions/ExtensionManifest.kt` for what each capability is called, `ui/ExtensionsPage.kt`,
`ui/CatalogPages.kt`, `ui/ProfilePickerFragment.kt`), the README's Extensions section, `sample-extension/` and the live catalog
(serial 8: Scenic Travel and Portal TV Weather).

## 01_intro

**On screen:** no caption

**Shots:** Home with Scenic Travel; Settings, Extensions; the catalog; the sample extension's tiles and top-bar button.

> Portal does a lot on its own, but extensions let other people add to it. A tile among your apps, a button in the top bar, a background, even the weather. In this video we'll look at what an extension is, how to find and install one from the catalog, how you decide what it's allowed to do, and Scenic Travel, the best example so far.

## 02_what

**On screen:** What is an extension? / An app that tells Portal what it offers

**Shots:** Settings, Extensions list; the sample extension's details with everything it asks for.

> An extension is an ordinary Android app that tells Portal what it offers. Portal never runs its code. It reads a short list of what the extension can add, and draws everything itself. An extension can add tiles among your apps, buttons and text in the top bar or under the clock, a settings page, a home screen background, reminders and cards, or be where your weather comes from.

## 03_catalog

**On screen:** The catalog / Browse extensions

**Shots:** Browse extensions grid; search; Portal TV Weather's card (author, licence, version, size, source, what it asks for).

> To find one, open Settings, Extensions, and choose Browse extensions. This is the catalog, a list of extensions people have submitted, signed by Portal. Search it by name or tag, and select a card for the details: who made it, its licence, its version and size, a link to its source, and what it asks to do, in plain words.

## 04_install

**On screen:** Installing / Checked against the catalog

**Shots:** Install, the parent PIN, Downloading…, Android's confirmation; Scenic Travel's card: From Google Play, price.

> Select Install, and enter the parent PIN. Portal downloads the file and checks its size, checksum, signer and what it asks for against the catalog, so an extension can't be reviewed for one thing and ship another. Then Android asks you to confirm. Some extensions, like Scenic Travel, come from Google Play instead, with their price shown. Portal never handles money.

## 05_allow

**On screen:** You decide what it can do / One thing at a time

**Shots:** The Extensions list with shields; an extension's page: Nothing is turned on yet, switches, Save, PIN.

> A new extension starts with nothing allowed. In Settings, Extensions, a solid amber shield means nothing it asks for is on yet, and a half shield means only some of it is. Open it, turn on only what you're happy with, one thing at a time, and save with the parent PIN. If an update asks for something new, it stays off until you allow it.

## 06_home

**On screen:** On the home screen / Tiles, buttons and text

**Shots:** The home screen with the sample extension: Lights and Cameras tiles, the top-bar button and text, the line under the clock; a tile opened.

> Here's the sample extension, which uses almost everything. Its tiles sit among your apps, and you can move them, hide them or find them by search like any app. Its button and text in the top bar, and its line under the clock, each carry a small extension badge, so you always know what isn't Portal's own. An extension can't change Portal's buttons, the weather, alerts or a kid's time left.

## 07_scenic

**On screen:** Scenic Travel / The real sky, in pixel art

**Shots:** Scenic Travel on the home screen (video 2's takes); its details in Settings, Extensions (ex_scenic); Open Scenic Travel settings with its live preview: Weather, Time of day, Scrolling, Place, Season, Constellations.

> Scenic Travel is the best example so far. It draws an animated pixel art journey, through towns and countryside, as your home screen background. Allow it to read the weather, and the sky follows the real sun, moon and weather where you live. Its own settings page, opened from Settings, Extensions, lets you follow the real weather and time of day, choose whether the journey moves on and whether the place changes as you go, follow the seasons, and turn on constellations. It's free to try, with a paid upgrade on Google Play for more places and styles.

## 08_weather

**On screen:** Even the weather / Portal TV Weather is an extension

**Shots:** Settings, Weather: source and page choice; Portal TV Weather in the Extensions list; the weather page.

> Even Portal's own weather is an extension. Portal TV Weather comes with Portal and is listed in the catalog like any other. Another extension can offer to be the weather source, or the weather page, and Settings, Weather lets you choose between them. Portal checks every value a source sends back, and draws it itself, so the source never sees your profiles.

## 09_trust

**On screen:** Staying in control / Signed, checked, and yours to switch off

**Shots:** The sample extension's page: "It isn't in the catalog" warning and the Allow? dialog; Uninstall this extension.

> Portal reads the catalog only if it carries a valid signature, and it's a review by a person, not an audit. If the catalog withdraws an extension, Portal switches it off, forgets what it was allowed, and offers to uninstall it. An extension that isn't in the catalog says so, with a stronger warning before you allow anything. And when you uninstall one, everything it was allowed is forgotten.

## 10_kids

**On screen:** Extensions and kids / A parent decides

**Shots:** Sam's home (no extension items); Manage apps for Sam with an extension tile marked "extension (can open other apps)"; Kids and animated backgrounds.

> Kid profiles never see Extensions in Settings, and get no extension buttons or text. With the parent PIN, you can allow an extension's tile for a kid in Manage apps, marked so you know it can open other apps, and choose whether kids may pick an extension's animated background.

## 11_write

**On screen:** Make your own / No SDK, any Android app

**Shots:** The sample extension's settings page and tile screens; the GitHub docs (EXTENSIONS-QUICKSTART.md).

> Want to make one? You need no SDK and no library. Any Android app, in any language, can be an extension. The guides and a complete sample are on GitHub, and you can submit yours to the catalog.

## 12_outro

**On screen:** no caption

**Shots:** End card: getportaltv.net.

> That's extensions in Portal: other people's ideas on your home screen, with you deciding what each one may do. Portal is free, with no ads, no tracking and no account. Learn more at getportaltv dot net. Thanks for watching.

## Takes (raw/, recorded 2026-12-08 at 1080p, headless)

| Take | Length | What it shows |
|---|---|---|
| `ex_perm` | 76 s | Settings, Extensions: the Smart Home extension "Needs your permission" with its solid shield, its page (Not verified: it isn't in the catalog), the permission checkboxes toggled one by one, Save, and the Allow Smart Home? dialog (the parent PIN dialog follows, not filmed) |
| `ex_home` | 100 s | The home screen with Smart Home allowed: "Home: day" and a Lights button in the top bar, "Garage door closed" and a Cameras button under the clock, each with the extension badge; the Lights and Cameras tiles among the apps; the Lights screen opened (Fubo opened by mistake at about 55 s) |
| `ex_cat` | 96 s | Settings, Extensions, Browse extensions; the grid (Portal TV Weather, Scenic Travel, both Installed); search for "scenic" with the keyboard up; the Portal TV Weather card (what it asks to do); the Scenic Travel card (Free to try, From Google Play, what it asks) |
| `ex_scenic` | 93 s | Scenic Travel's page in Settings, Extensions (Verified, Allowed: settings page, background, weather); Open Scenic Travel settings: Weather, Time of day, Scrolling, Place, Season, Constellations, with a live preview |
| `ex_install` | 99 s | Browse extensions, the Portal TV Weather card (asks, signer, version 2.1.200, 8.0 MB, source), Install, the parent PIN, Android's "Do you want to install this app?", "Portal TV Weather is installed. Nothing is allowed yet", Review, Select all, Save (no Allow dialog: it is in the catalog) |
| `ex_weather` | 39 s | Settings, Weather, scrolling to Weather source and Weather page: Portal TV Weather or Smart Home |
| `ex_kids` | 76 s | Hold OK on Sam, Manage apps: "Cameras · extension (can open other apps)" and Lights among Sam's choices |
| `bg_types`, `bg_types2`, `bg_ext`, `pc_kid_videos` | | From video 2 (copy or link them into raw/): Scenic Travel on the home screen, Browse extensions, Kids and animated backgrounds |

Portal TV Weather was uninstalled from the emulator (with the user's OK) and reinstalled from the catalog to film `ex_install`;
it is now the catalog's version, 2.1.200, allowed again. The Smart Home demo extension is `sample-extension/` built with
another package name and label for the recording only (its own package name is one Portal reserves for itself); it stays
installed and allowed on the emulator.
