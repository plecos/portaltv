# Backgrounds: a deep dive (YouTube)

Video 2 of the deep-dive series (see `../SERIES.md`). About 4½ minutes, 1920×1080, 30 fps, recorded like video 1
(emulator at 1080p, no window). Each scene's narration is in `narration/NN_name.txt`, all of it in `narration-full.txt`.

Facts checked against the code (`ui/SettingsFragment.kt`, `ui/ShaderStyles.kt`, `ui/ShaderPalettes.kt`, `ui/HolidaysFragment.kt`,
`background/Holidays.kt`, `ui/VideoBrowserFragment.kt`, `settings/VideoSound.kt`), README and the catalog's Scenic Travel entry.

## 01_intro

**On screen:** no caption

**Shots:** Home with a video, the shader, then Scenic Travel (bg_types2, d_home_shader); Settings, Background.

> The background is the first thing you see when you turn on the TV, and in Portal it's yours to choose. A calm video, an animated shader that never repeats, or a scene drawn by an extension. In this video we'll go through all of it. Picking a video, or a new one every day, brightness, speed and sound, the shaders, downloading free videos, holidays, and backgrounds from extensions like Scenic Travel.

## 02_types

**On screen:** Four kinds of background / Off, shader, video or extension

**Shots:** bg_types: Settings, Background, Type; Off on the home screen; Shader. bg_types2: Scenic Travel, back to Video.

> Open Settings, then Background. There are four kinds to choose from. Off is a plain, dark background. Shader is an animated pattern that Portal draws itself. Video plays a video behind your apps. And Extension shows a background drawn by an extension you've installed and allowed. Whatever you choose is saved for your profile, so everyone in the house can have their own.

## 03_video

**On screen:** Video backgrounds / One video, or a new one each day

**Shots:** bg_pick: Settings, Videos: A new video each day, the current video, Browse all videos, choose Aurora 2, the home screen with it.

> Let's start with video. Under Settings, Videos, the middle tile shows the video playing now. Select it to browse every video on the TV, each with a preview, and pick the one you want. Or choose A new video each day, and Portal picks a different one each day, so the home screen never gets stale.

## 04_look

**On screen:** Brightness, speed and sound / Settings, Background

**Shots:** bg_look: Speed 0.5x to 2x, Brightness 25% to 100%, Sound Off/Low/Normal; 100% on the home screen.

> Back under Background, three settings change how it looks. Brightness sets how much the video is dimmed behind your apps, from twenty five percent up to full. Lower keeps the text easy to read. Speed slows the video down, all the way to half speed, which makes almost anything calmer, or speeds it up to double. And Sound sets the video's own sound: off, low or normal.

## 05_shader

**On screen:** Animated shaders / 11 styles in 16 colors

**Shots:** d_backgrounds (from the tour): Choose shader, styles, colors, color cycling; d_home_shader.

> Shaders are animated patterns drawn live on the TV, so they never loop and never need a download. Choose Shader, then Choose shader, and you get eleven styles, from aurora and nebula to lava, ripples and bokeh, in sixteen colors. They all play at once, in the color you pick, so you see exactly what you'll get. Turn on color cycling and the colors drift slowly from one to the next. The speed setting works here too.

## 06_download

**On screen:** Download free videos / From NASA and Pixabay

**Shots:** bg_dl: Pixabay key dialog; NASA tab, search "aurora", results; a video with its size and credit. bg_dl2: Download, progress, Downloaded.

> Portal comes with a handful of videos, and you can download as many more as you like, free. In Settings, Videos, choose Search slash Manage Videos. NASA needs nothing at all: search for aurora, earth or moon. Pixabay needs a free key, which you add once and which stays on the TV, stored encrypted. Each video downloads in ten eighty p, and you see its size before you confirm. Every download credits its creator.

## 07_purpose

**On screen:** What is it for? / Every day, birthdays or a holiday

**Shots:** bg_dl / bg_dl2: What is it for? (Regular background, Birthdays, holidays); the Downloaded tab: Change what it's for, Delete.

> When you pick a video, Portal asks what it's for. The everyday background, birthdays, or one of your holidays. Everyday videos join the list you choose from, and the screen saver. Birthday videos play on the birthdays you've added. Holiday videos wait for their days. Changed your mind? The Downloaded tab lets you change what a video is for, or delete it.

## 08_holidays

**On screen:** Holidays / As many videos as you like, a different one each day

**Shots:** bg_hol: the Holidays list, Christmas, Videos for Christmas, Change date (a weekday of a month), Add a holiday, Make your own, Mother's Day added then removed.

> Holidays are under Settings, Videos, Holidays. Halloween, Thanksgiving, Christmas and New Year's are there to begin with, and you can add more, like Valentine's Day, Easter or Mother's Day, or make your own: a fixed date, or something like the last Monday of a month. Give a holiday as many videos as you like, and a different one plays each day. By default its videos start the day before, and you can start them up to a week early, or remove a holiday you don't celebrate.

## 09_extension

**On screen:** Backgrounds from extensions / Scenic Travel

**Shots:** bg_types2: Scenic Travel on the home screen. bg_ext: Settings, Extensions, Scenic Travel details (Draw the background), Browse extensions, its catalog card.

> Extensions can draw a background too. The best example is Scenic Travel, an animated pixel art journey, through towns and countryside, that follows the real sky, sun, moon and weather where you live. Install it from Settings, Extensions, Browse extensions, allow it to draw the background, then choose it under Background. There's a free version, and a full one with more places and styles. Brightness works here as well.

## 10_kids

**On screen:** Backgrounds for kids / A parent decides

**Shots:** pc_kid_videos (video 1): Kids who can choose their video; Kids and animated backgrounds. pc_sam: Sam's small Settings, Background.

> Kids get backgrounds too, with a parent in charge. A kid can change their own background type, but they can't search for or download videos. With the parent PIN, you can let a kid pick their own everyday video from the ones already on the TV, and allow an extension's background for them. Holidays and birthdays still play on their profile.

## 11_outro

**On screen:** no caption

**Shots:** End card: getportaltv.net.

> That's backgrounds in Portal: videos, shaders, holidays and extensions, all your own choice, on every profile. Portal is free, with no ads, no tracking and no account. Learn more at getportaltv dot net. Thanks for watching.

## Takes (raw/, recorded 2026-12-08 at 1080p, headless)

| Take | Length | What it shows |
|---|---|---|
| `bg_types` | 173 s | Shader home (0–8); Settings, Background, Type: Off chosen (~18–24); home with Off (~26–46); Shader chosen (~104–112); shader home (~114–170) |
| `bg_types2` | 130 s | Video home (0–20); Settings, Scenic Travel chosen (~40–46); Scenic Travel on the home screen, a pixel city street in rain (~46–96); back to Video |
| `bg_look` | 78 s | Settings, Background: Speed chips (4–16), Brightness (16–24), Sound Off/Low/Normal (28–50), 100% chosen (~58); brighter home (60–78) |
| `bg_pick` | 69 s | Settings, Videos: Random, current video, Browse all (0–8); Choose a video (10–50); Aurora 2 chosen; home with it (58–68) |
| `bg_dl` | 174 s | Search/Manage Videos: Pixabay with no key, Add key dialog (24–46); NASA tab, typing aurora, results; a reminder banner covers the top 94–120; The Aurora Named STEVE, 80 MB, What is it for? (~140–175) |
| `bg_dl2` | 143 s | NASA results; How Can I See the Northern Lights?: What is it for? with holidays (~20–68); downloading (70); Downloaded (72–86); Downloaded tab; Change what it's for; Delete |
| `bg_hol` | 174 s | Holidays list (0–16); Christmas (18–26; its video is removed by mistake at ~28, then added back through Videos for Christmas 58–96); Change date, a weekday of a month; Add a holiday; Make your own; Mother's Day added, then Remove |
| `bg_hol2` | 78 s | Holidays list; Add a holiday (14); Make your own (18–24); Mother's Day added (36–46), then Remove holiday and its dialog (64–76) |
| `bg_ext` | 103 s | Settings, Extensions (0–20); Scenic Travel details, Draw the background (22–60); Browse extensions (66–80); Scenic Travel's card: free to try, paid upgrade, from Google Play (82–103) |
| `d_backgrounds`, `d_home_shader` | | From the tour (1080p): the shader chooser (styles 26–48, colors 52–76, cycling 98–110) and a shader on the home screen |
| `pc_kid_videos`, `pc_sam` | | From video 1: kids' video and extension background settings; Sam's small Settings (120–140) |

No Pixabay key on the emulator, so Pixabay shows only its key step. The downloaded NASA videos were deleted, the
Christmas video put back, Mother's Day removed, and Alex's background is Video, Space 2, brightness 75% again.
