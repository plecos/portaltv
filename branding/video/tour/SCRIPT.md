# Portal: the full tour (YouTube)

About 5¾ minutes, 1920×1080, 30 fps. Recorded on the Android TV emulator (at 1080p, without a window, so motion records at 60 fps) with made-up profiles. Music: "Nimbus" by Eveningland (YouTube Audio Library, no attribution required), closed captions uploaded as an SRT.

## Files

| File | What it is |
|---|---|
| `SCRIPT.md` | This page: each scene's shots, on-screen caption and narration. |
| `narration/NN_name.txt` | Each scene's narration on its own, for the AI voice. One audio file per scene. |
| `make_captions.py` | Makes `portal-tour.srt` (closed captions), `chapters.txt` (YouTube chapters) and `timing.txt` (where each scene starts). |
| `portal-tour.srt`, `chapters.txt`, `timing.txt` | Made by `make_captions.py`. Timed by estimate until the narration audio exists. |
| `build_tour.py` | Cuts the video: each scene's shots from `raw/`, fitted to the scene's length, with its caption (rendered into `build/`), joined with cross-fades, and the narration laid in when it exists. Writes `out/portal-tour.mp4`; `--only 07` builds one scene. |
| `build_shorts.py` | The nine vertical Shorts (YouTube Shorts, TikTok, Reels), 1080×1920, from the same takes: hook line on top, footage in the middle, a caption per shot, music, and the end card (`../source/vbg.html`, `vstep.html`, `vend.html`). Writes `out/shorts/`; `python3 build_shorts.py 05` builds one. |
| `raw/`, `out/` | The emulator takes and the built video. Not in git (too big). |

## Workflow

1. **Narration.** Feed each `narration/NN_name.txt` to the AI voice and save the audio next to it with the same name (`narration/02_home.mp3`; `.wav` or `.m4a` also work). One file per scene, no added silence at the ends. The text is written for the voice: "getportaltv dot net" is spelled out, and the captions show it as `getportaltv.net`.
2. **Timing.** `python3 make_captions.py` again. It now uses the real audio lengths, so the SRT, chapters and scene start times match the voice.
3. **Recording.** Each scene is recorded on the emulator (`adb shell screenrecord`), a little longer than its narration.
4. **Edit.** `python3 build_tour.py`. It re-times every scene to the narration, lays the captions over and the voice in, and mixes the music under it (`music/`, `MUSIC` and `MUSIC_LOOP` there), giving `out/portal-tour.mp4`. To change a shot, edit its times in `SCENES` there.
5. **Music.** Chosen by Ken. The build loops the track to the video's length and ducks it under the voice; if the narration changes length, re-check where the music's fade-out lands against the end card.
6. **Upload.** Video, `portal-tour.srt` as the English captions (Subtitles → Upload file → With timing), and the chapter list in the description (the first chapter must be `0:00`).

If the voice changes a word, change the `.txt` too, so the captions say what is spoken.

## Demo setup on the emulator

Before recording:

- **Apps:** Ken installs a set of popular apps so the home screen looks lived in. Use each a little so Frequently Used fills.
- **Remove the test extensions:** the emulator has `net.getportaltv.rogue` (the conformance extension, built to misbehave) and `net.getportaltv.sample`. Rogue must not appear. Sample can stay for the extensions scene if it looks presentable, otherwise remove it too.
- **Profiles:** Alex and Jordan (adults) and Sam (a kid), the same made-up people as the Play screenshots. No real names, email addresses, faces or keys on screen.
- **Weather:** a US city, so alerts and the NWS radar show. Ideally one with rain on the radar on recording day, and an active alert if there is one (we can't make one up).
- **AI:** a working AI service on Alex's profile for the search scene, with a real answer. The API key must never be on screen: enter it before recording, or record the phone-entry QR page without the key.
- **Reminders:** one on Alex's profile due during the recording, with a snooze button.
- **Kids:** Sam with a short time limit so the countdown and lock can be recorded, and a parent PIN set.
- **Videos:** a holiday and a birthday set up; a few downloaded NASA videos.
- **Notifications and the status bar:** nothing personal showing.

## Scenes

Each scene: what's on screen, the on-screen caption (headline / second line), and the narration (the same as its `.txt`).

### 0. Title card (3.5 s)

Ring and "Portal", "A quieter home screen for your TV" (`../source/title.html`). No narration.

### 1. Introduction (`01_intro`)

**Shots:** the intro ring drawing itself and growing to reveal the home screen; a slow look at the home screen.
**Caption:** none (the narration introduces it).

> This is Portal, a home screen for Android TV and Google TV. It replaces your TV's stock launcher with something calmer: a live background, the time and weather, and your apps, with no ads and no tracking. Let's take a tour of everything it can do.

### 2. The home screen (`02_home`)

**Shots:** home screen with the video background; focus moves across the top bar (profile, search, settings); down through Frequently Used and All Apps; open an app (icon flies to the middle), then Home back to Portal.
**Caption:** Your home screen / Time, weather and your apps

> When Portal starts, a ring draws itself, then grows to reveal the home screen, with its background already playing. Along the top are the time and today's weather, and buttons for profiles, search and settings. Your apps sit below, grouped into Frequently Used and All Apps. Open one, and its icon flies to the middle of the screen as the home screen dims.

### 3. Arranging your apps (`03_apps`)

**Shots:** Settings → app layout: tiles, then icons, then list, back to tiles; hold select on an app to show the menu (Hide, Move, App info, Uninstall); move an app.
**Caption:** Arrange it your way / Tiles, icons or a list. Hide or move any app

> Each profile can show its apps as tiles, icons, or a simple list. Hold select on any app, or press the menu button, to hide it, move it, open its app info, or uninstall it, so your home screen shows only what you actually use.

### 4. Backgrounds (`04_backgrounds`)

**Shots:** Settings → Background: switch to Shader, step through a few styles and colors, color cycling on; back to Video and pick one; Random.
**Caption:** Live backgrounds / Videos or animated shaders

> The background can be a video, an animated color shader, or nothing at all. There are eleven shader styles in sixteen colors, with an optional mode that slowly cycles through them, and a speed setting for both shaders and video. Pick a favorite video, or choose Random for a different one each day.

### 5. More videos, holidays and birthdays (`05_videos`)

**Shots:** Settings → Videos → Search/Manage Videos: search NASA for "aurora", pick one, choose what it's for; the Holidays list, adding Valentine's Day; birthdays.
**Caption:** Free videos from NASA and Pixabay / Plus holidays and birthdays

> Want more? Search and Manage Videos finds clips in NASA's public library, or on Pixabay with a free key, and downloads them to the TV. When you pick one, you choose what it's for: every day, birthdays, or a holiday. Portal plays holiday videos on the days around Halloween, Thanksgiving, Christmas and New Year's, and you can add your own holidays, like Valentine's Day or Easter. Add someone's birthday, and their video plays that day.

### 6. Profiles (`06_profiles`)

**Shots:** profile picker (stars flowing out of the ring) with Alex, Jordan and Sam; choose Jordan, whose home screen looks different (other background, layout); Add profile → Google account, showing the QR code page (no account signed in).
**Caption:** A profile for everyone / Their own apps, background and settings

> Everyone in the house can have their own profile, with their own apps, history, background, weather units and search settings. A profile can be a simple Portal profile, or linked to a Google account by scanning a QR code with your phone.

### 7. Search and AI (`07_search`)

**Shots:** search: type a few letters, apps filter; the mic button; Ask AI: a question and its answer; "open YouTube" (or another installed app) opening it; Settings → Search showing the service presets and the "Enter on your phone" QR page (no key visible); an AI reminder change with its confirmation.
**Caption:** Search, speak, or ask AI / Your own AI: OpenAI, Claude, Gemini or your own server

> Search finds your apps as you type, or you can speak to it. Go further, and ask an AI. Bring your own key for OpenAI, Claude, Google Gemini or OpenRouter, or point Portal at your own server, like Ollama or LM Studio, on your home network. To add a key, scan a code and paste it on your phone, instead of typing it with the remote. The AI can open apps for you, search the web if you set that up, and look after your reminders. It always shows you what it's about to change, and waits for you to confirm. Its replies can even be read aloud in the TV's own voice.

### 8. Reminders (`08_reminders`)

**Shots:** Settings → Reminders: add one (title, time, repeat, tone, snooze); then inside another app, the reminder card arriving across the top; Snooze.
**Caption:** Reminders / On top of whatever's playing

> Set reminders in Settings, or just ask the AI. Give one a title, a time, and a repeat if you like. When it's due, a card with the profile's name and picture appears across the top of the screen, over whatever app is open, with a tone you choose. It can go away by itself, wait for you to dismiss it, or offer a snooze.

### 9. Weather (`09_weather`)

**Shots:** select the time and weather on the home screen; the weather page: current, hourly, 7 days, the details row, the moon card; the animated sky.
**Caption:** The full forecast / Hourly, 7 days, air quality and the moon

> Select the time and weather for the full forecast: current conditions, the next twelve hours and seven days, sunrise and sunset, UV, wind, air quality, and the phase of the moon. The page sits on an animated sky that matches the weather outside, with sun, stars, clouds, rain, snow, fog or lightning.

### 10. Radar and alerts (`10_radar`)

**Shots:** the radar card looping; zoom in, switch map styles, move with the arrows; full screen; the pin button. An alert badge on the home screen and an alert card, if there's an active one; otherwise only the radar.
**Caption:** Live radar and weather alerts / National Weather Service alerts in the US

> The radar card loops recent rain and snow over a map. Zoom in to street level, switch between dark, light, satellite, street or topographic maps, and move around with the arrow keys. Move the map to your house and press the pin to make that spot your forecast location. In the US, National Weather Service alerts show as a badge on the home screen, and a severe warning, like a tornado warning, appears as a red banner with a tone, even over other apps.

If no severe warning can be recorded, keep the narration (it's true) and show the radar and the Weather settings' alert switches instead.

### 11. Kid profiles and parental controls (`11_kids`)

**Shots:** switch to Sam: fewer apps, small Settings; Manage apps (parent side) choosing allowed apps; time limit and bedtime settings; the time left over an app (green, yellow, red countdown); the lock screen; the PIN picker; "Unlock Sam" options (Add more time, Dismiss lock until morning, Switch profile).
**Caption:** Kid profiles / Allowed apps, time limits and bedtime

> Kid profiles see only the apps a parent allows, and a small settings menu. Parents can set a daily time limit and a bedtime. As time runs low, the time left appears over apps now and then: green, then yellow, then a red countdown for the last minute. When time is up, the screen locks. A parent can enter their PIN to add more time, lift a bedtime lock until morning, or switch profiles. The PIN picker is made for the remote, and never shows which digits you press.

### 12. Screen saver (`12_saver`)

**Shots:** the screen saver with a video and the bouncing time and weather; the shader type; the corner position; Settings → Screen Saver (night dimming, Also over other apps).
**Caption:** Screen saver / Your videos, with the time and weather

> When the TV sits idle, Portal's screen saver fades through your videos, or a slow shader, while the time and weather drift around the screen like an old DVD logo, or rest in a corner. It can dim or go dark at night, and it can start over other apps too, like a paused movie.

### 13. Extensions (`13_extensions`)

**Shots:** Settings → Extensions → Browse extensions: the grid; a card's details (what it asks for, in plain words); the permission page with switches and the shield icons; Portal TV Weather in the list.
**Caption:** Extensions / Add-ons you allow, one permission at a time

> Portal can be extended. Extensions are apps from other developers that can add tiles, buttons, a settings page, a background, or reminders. Browse them in a signed catalog, read in plain words what each one asks to do, and install. Nothing is allowed until an adult turns on each permission, one at a time. Even Portal's weather is an extension, so another source can replace it.

### 14. Getting started (`14_setup`)

**Shots:** the first-run setup's pages (recorded last: it needs Portal's data cleared, which removes the demo profiles), creating a profile, and the jump to light speed through the ring into the home screen.
**Caption:** Set up in minutes / Portal sets up the TV for you

> Getting started is quick. Portal's first-run setup can configure the TV for you: it makes Portal the home screen, sets up the screen saver and alerts, then asks you to create your first profile. And then, you're through the portal.

### 15. Get Portal (`15_outro`)

**Shots:** the end card (`../source/end.html`: "Free on Google Play", "No ads. No tracking. No account.", getportaltv.net), held about 6 s.
**Caption:** none (the end card says it).

> Portal is free on Google Play, with no ads, no tracking, and no account required. Learn more at getportaltv dot net. Thanks for watching.

## YouTube description (draft)

> Portal is a free home screen for Android TV and Google TV: a live video background, the time and weather, your apps, profiles for everyone, kid time limits, reminders, a screen saver, and a search box that can ask your own AI. No ads, no tracking, no account.
>
> Get it on Google Play, or learn more at https://getportaltv.net
>
> Shown on the Android TV emulator with made-up profiles.
>
> Chapters: (paste `chapters.txt`)
