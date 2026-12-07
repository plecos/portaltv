# Branding

The files at the top are Portal's own art: profile pictures, covers, the social card and the onboarding backdrop. `play/` has the graphics for the Google Play listings of Portal and Portal TV Weather.

## play/

| File | Play Console field | Size |
|---|---|---|
| `portal/icon-512.png`, `weather/icon-512.png` | App icon | 512×512, 32-bit PNG |
| `portal/feature-1024x500.png`, `weather/feature-1024x500.png` | Feature graphic | 1024×500 |
| `portal/tv-banner-1280x720.png`, `weather/tv-banner-1280x720.png` | Android TV banner | 1280×720 |
| `portal/screenshots/*.png`, `weather/screenshots/*.png` | Android TV screenshots, in the order of their numbers | 1920×1080 |

The screenshots were taken on the Android TV emulator with made-up profiles (Alex, Jordan and Sam, a kid profile), London weather, and a stand-in AI server for the Ask AI answer. Keep real names, email addresses and photos out of new ones.

## source/

- `render_icon.py` draws Portal's launcher icon (`app/src/main/res/drawable/ic_launcher_*.xml`) at any size: `render_icon.py out.png 512` for the Play icon, `render_icon.py ring.png 1000 ring` for the ring alone on transparency (`ring.png`, used by the banner). Needs numpy and Pillow.
- `*.html` are the banners, feature graphics and the weather icon, laid out with the site's Inter font (`site/fonts`). `render.sh page.html out.png WIDTH HEIGHT` turns one into a PNG of exactly that size with headless Chrome, for example `source/render.sh portal-banner.html $PWD/play/portal/tv-banner-1280x720.png 1280 720`.
- `weather-art.svg` is Portal TV Weather's icon (`weather-extension/src/main/res/drawable/ic_weather.xml`) as SVG.

The feature graphics use the screenshots as their backgrounds, so take new screenshots before rendering them again.

`play/foreground-services.md` and `play/query-all-packages.md` have the text for Play's foreground service and QUERY_ALL_PACKAGES declarations, and `play/fgs-videos/` the video for each: emulator recordings cut and captioned by `play/fgs-videos/build.py` with the showcase video's code (below).

## video/

`portal-showcase.mp4` is a 60-second silent tour for YouTube and the Play listing's promo video: 1920×1080, 30 fps, captions on screen. Add music in YouTube Studio (its Audio Library is free to use).

It is made from screen recordings of the emulator (`adb shell screenrecord --size 1920x1080`), with the same demo setup as the screenshots. `source/build.py CLIPS_DIR OUT.mp4` trims each recording, lays its caption over it and joins the scenes with cross-fades; the times and captions are in its `SCENES` list. The title, end card and captions are pages in `source/` rendered into `build/` with `../source/render.sh`, for example `source/render.sh "../video/source/caption.html?t=Headline&s=Second+line" $PWD/video/build/cap_home.png 1920 1080`. The recordings themselves are not kept here.
