# Deep dives: one long video per feature

A series of long YouTube videos, each a deep dive into one part of Portal. Made one at a time, the same
way as the tour (`../tour/`): narration first (turned into a voice and closed captions), then recording on
the emulator at 1080p without a window, then the cut, captions and music. Each video has its own folder
here with a `SCRIPT.md` (scenes, shots, on-screen captions, narration) and `narration/NN_name.txt` files.

**Building one:** `python3 build_dive.py 01-parental-controls` (or `--only 07` for one scene). It uses the tour's
`build_tour.py` and `make_captions.py` with the folder's `scenes.py` (the shots for each scene, chapter names, the
title line and any music settings), and writes `out/<name>.mp4`, `<name>.srt`, `chapters.txt` and `timing.txt`.

**Voice in one file:** ElevenLabs reads the whole script without long pauses between scenes. Split it into
`narration/NN_name.mp3` at the pause nearest each scene's end (the scene boundaries were found by lining up the
pauses with each sentence's expected place; the speaking rate then came out even across all scenes, 15–17
characters a second, which is the check that the cuts are right). Keep the full file as `narration/voice-full.mp3`. ElevenLabs delivers it at about -24 LUFS, 10 dB under the
tour's voice, and the music levels assume the tour's: bring it to about -14.5 LUFS first (two-pass `loudnorm`,
true peak -1 dB), then split. The finished video should measure about -15 LUFS.

Status: **planned**, **script** (narration written), **voice** (audio recorded), **recorded** (takes done),
**cut** (video built), **published**.

| # | Video | Covers | Folder | Status |
|---|---|---|---|---|
| 1 | Parental controls | Kid profiles, allowed apps, daily limits, bedtime, the lock, the parent PIN, hiding apps | `01-parental-controls/` | cut, approved (ready to upload) |
| 2 | Backgrounds | Live backgrounds, shaders, videos, downloading videos, holidays, Scenic Travel | `02-backgrounds/` | cut, approved (ready to upload) |
| 3 | Extensions | What extensions are, the catalog, permissions; highlight Scenic Travel | `03-extensions/` | script, recorded (waiting for the voice) |
| 4 | Screen saver | Shaders, videos; highlight Scenic Travel | | planned |
| 5 | Search and AI | Searching apps, voice, the AI service and what it can do | | planned |
| 6 | Apps | Arranging and managing apps | | planned |
| 7 | Weather | Alerts, the weather page, radar | | planned |
| 8 | Reminders and birthdays | Reminders, birthdays | | planned |

## Notes for every video

- Portal is not on Google Play yet: point to getportaltv.net, not Play, until it is live.
- Music: the tour used "Nimbus" by Eveningland; pick another track per video, or reuse it.
- Demo profiles: Alex (adult), Jordan, Sam (kid). Parent PIN for the demo is set on the emulator.
