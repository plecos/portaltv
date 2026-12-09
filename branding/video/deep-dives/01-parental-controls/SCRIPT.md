# Parental controls: a deep dive (YouTube)

Video 1 of the deep-dive series (see `../SERIES.md`). About 7 minutes, 1920×1080, 30 fps, recorded the same way as the tour
(emulator at 1080p, no window). Narration below; each scene's text is also in `narration/NN_name.txt`, and all of it in
`narration-full.txt` for recording in one go.

**Recording the voice in one file:** leave a clear pause, about two seconds, between scenes (the blank lines in
`narration-full.txt`). That makes splitting it into scenes reliable.

Facts checked against the code (`ui/KidsScheduleDialogs.kt`, `ui/ProfilePickerFragment.kt`, `ui/SettingsFragment.kt`, README).

## 01_intro

**On screen:** no caption

**Shots:** Title card, then Sam's kid home screen; the bedtime moon; the PIN picker (quick montage).

> If kids use your TV, Portal can give each of them a home screen of their own: only the apps you choose, a daily time limit, and a bedtime that puts the apps away for the night. In this video we'll set all of it up, step by step. The parent PIN, kid profiles and the apps they're allowed, what a kid can and can't change, time limits and bedtime, what happens when time runs out, and how to hide apps on any profile.

## 02_pin

**On screen:** The parent PIN / Settings, Family

**Shots:** Alex: Settings, Family. Set PIN flow on the picker (on a fresh demo PIN, or Change PIN). Show the picker hiding the digits.

> Everything starts with the parent PIN. Open Settings, then Family, and set a four digit PIN. You enter it with the remote on a picker that doesn't show which numbers you press, so a child watching the screen can't learn it. Portal only ever asks for this PIN in its own settings and profile screens. If anything else asks for it, don't enter it.

## 03_remember

**On screen:** Remember the PIN for a while / 1 minute to an hour, or ask every time

**Shots:** Settings, Family: the remember-PIN row and its choices (1, 5, 10, 15, 30, 60 minutes).

> Setting things up can mean entering the PIN a lot, so on your own profile Portal can remember it for a while. Ten minutes is the default, and you can choose anywhere from one minute to an hour, or turn it off so it asks every time. It's forgotten when you switch profiles or Portal restarts. A kid's profile never remembers it, and changing or removing the PIN always asks.

## 04_kid_profile

**On screen:** Kid profiles / Only the apps you allow

**Shots:** Profile picker: Add profile, name, avatar, tick Kid profile (only allowed apps), the Manage apps list. Then hold select on Sam: the menu (Manage apps, Make adult profile). Delete the test profile afterwards.

> Now let's add a kid. In the profile picker, choose Add profile, give it a name and an avatar, and tick Kid profile. Portal then asks which apps this child may use. Only the apps you tick appear on their home screen. Everything else is simply not there. You can change the list at any time: hold select on their profile in the picker, enter the PIN, and choose Manage apps. The same menu turns an existing profile into a kid profile, or back again.

## 05_kid_home

**On screen:** A kid's home screen / Their apps, a small Settings, a PIN to leave

**Shots:** Switch to Sam: Sam's home screen, Sam's small Settings (background, layout, weather units), then the profile button asking for the PIN.

> Here's what a kid sees. Their own home screen with their own background, and only their apps. Their settings are small on purpose: they can change their background, how their apps are laid out, and the weather units, and that's it. They can't add reminders, install extensions, or download videos. And to leave their profile, for yours or anyone else's, Portal asks for the parent PIN.

## 06_kid_search

**On screen:** Search for kids / Off, apps only, or apps + AI

**Shots:** Alex: Settings, Family, Search for each profile; select Sam's level, the PIN prompt (cancel). In take pc_family.

> Search on a kid's profile starts switched off. On your own profile, under Settings, Family, you choose search for each profile: off, apps only, or apps plus AI. Changing it needs the PIN. If you do turn on AI for a kid, Portal tells the AI it's talking to a child and to keep its answers age appropriate. Kids never get web search, and the AI only ever sees the apps they're allowed.

## 07_kid_backgrounds

**On screen:** Backgrounds for kids / Their own video, if you allow it

**Shots:** Alex: Settings, Videos, the per-kid video row (Off/On); Settings, Extensions, Kids and animated backgrounds.

> Backgrounds work the same way. A kid can't search for or download videos, but you can let them pick their own everyday video from the ones already on the TV. That's under Settings, Videos, with the PIN. Holiday and birthday videos still play for them, and they never see those settings. Animated backgrounds from extensions, like Scenic Travel, are off for kids until you allow one for them.

## 08_schedule

**On screen:** Daily limit, bedtime, wake-up / Settings, Family, Kids schedule

**Shots:** Alex: Settings, Family, Kids schedule, Sam, PIN, the schedule dialog: Daily limit choices, Bedtime choices, Wake-up choices. Restore Sam's real values.

> Now the schedule. On your profile, open Settings, Family, and choose a kid under Kids schedule. You'll need the PIN. There are three things to set. A daily limit: thirty minutes, one hour, an hour and a half, two hours or three hours, or no limit at all. A bedtime, anywhere from six in the evening to half past eleven. And a wake-up time, between five and ten in the morning, when their apps come back.

## 09_time_left

**On screen:** Time left, only now and then / At 2 h, 1 h, 30, 15 and 5 minutes

**Shots:** Sam watching PBS KIDS (or another allowed app): the green/yellow time-left badge, then the red last-minute countdown. Needs a short limit set for the take.

> Kids don't get nagged all day. Portal stays quiet until two hours or less are left, then shows the time remaining over whatever they're watching, just for a moment: at two hours, one hour, thirty minutes, fifteen, and five. It's green while there's plenty of time and yellow from thirty minutes down. In the last minute it turns red and counts down second by second, so the end is never a surprise.

## 10_lock

**On screen:** Time is up / A full-screen lock until tomorrow

**Shots:** Sam: the daily-limit lock screen; the bedtime moon lock with 'Apps are off until 7:00 AM'.

> When time is up, or bedtime arrives, Portal brings them back to a full screen lock. The app they were watching is asked to pause, and nothing opens until the next day, or until wake-up time. At bedtime they get a sleepy moon, and the screen says when their apps come back.

## 11_unlock

**On screen:** Parent unlock / More time, until morning, or switch profile

**Shots:** Lock screen button, PIN picker, the Unlock Sam options, Add how much time? list.

> Sometimes you'll want to bend the rules. Select the button on the lock screen and enter the PIN, and you get three choices. Add more time, in fifteen minute steps, up to four hours. At bedtime, dismiss the lock until morning, for a late movie night. Or switch to another profile, which keeps the kid's lock in place for when they come back.

## 12_profile_code

**On screen:** Lock your own profile / A profile code

**Shots:** Profile picker: hold select on Alex, Set profile code (cancel before saving, or set and remove).

> One more lock worth knowing about. A kid can't leave their profile without the PIN, but what if they pick up the remote while your profile is open? In the profile picker, hold select on your own profile and choose Set profile code. Then Portal asks for that code whenever your profile is opened.

## 13_hide_apps

**On screen:** Hide apps on any profile / Bring them back in Settings, Apps

**Shots:** Alex home: hold select on an app, Hide from home screen; Settings, Apps, Hidden apps, unhide it.

> Finally, hiding apps. This works on any profile, not just kids. On the home screen, hold select on an app and choose Hide from home screen. It's gone from that profile's home screen, and from what the AI can see. To bring it back, open Settings, Apps, Hidden apps. Hiding is for tidying up, though, not for locking things away. For a child, a kid profile with only the apps you allow is the real control.

## 14_limits

**On screen:** Good to know

**Shots:** Calm footage: Sam's home screen, the time-left badge over an app.

> A few honest limits. Time limits count apps opened from Portal. An app opened by voice through the TV's own assistant doesn't go through Portal, so it isn't counted. And Portal can't force an app to close: it brings the child back home and asks the app to pause. To show the time left over other apps, Portal needs permission to display over other apps, which setup asks for.

## 15_outro

**On screen:** no caption

**Shots:** End card: getportaltv.net (no Google Play until it's live).

> That's parental controls in Portal: kid profiles with only the apps you choose, a daily limit, a bedtime, and a PIN that only you know. Portal is free, with no ads, no tracking and no account. Learn more at getportaltv dot net. Thanks for watching.

## Takes (raw/, recorded 2026-12-08 at 1080p, headless)

| Take | Length | What it shows | For scenes |
|---|---|---|---|
| `pc_family` | 116 s | Alex: Settings, Family; Change PIN picker (digits picked, cancelled); remember-PIN choices 1 min to 1 hour; Kids schedule row; Timer over apps; Search for each profile, Sam's level asks for the PIN | 02, 03, 06 |
| `pc_schedule` | 82 s | Sam's schedule with the PIN: Daily limit choices, Bedtime choices, Wake-up choices (nothing changed) | 08 |
| `pc_add_kid` | 170 s | Add New, Portal profile, name Riley, tick Kid profile, avatar, Apps for Riley (PBS KIDS, Scenic Travel), Save; hold select on Sam: the menu, Manage apps | 04 |
| `pc_sam` | 170 s | Choose Sam: the bedtime moon lock, Parent unlock, PIN, Unlock Sam options, Add how much time? list, Dismiss lock until morning; Sam's home; Sam's small Settings; the profile picker | 01, 05, 10, 11 |
| `pc_leave` | 35 s | From Sam's picker, choose Alex: Enter parent PIN | 05 |
| `pc_kid_videos` | 110 s | Settings, Videos: Kids who can choose their video; Settings, Extensions: Kids and animated backgrounds | 07 |
| `pc_code` | 44 s | Hold select on Alex: Set profile code picker (cancelled) | 12 |
| `pc_hide` | 91 s | Menu on Crunchyroll, Hide from home screen; Settings, Apps, Hidden apps, show it again | 13 |
| `pc_5min` | 76 s | Sam in PBS KIDS: the yellow "5 minutes left" banner, then the corner badge | 09 |
| `pc_countdown` | 162 s | Sam in PBS KIDS: "1 minute left" in red, the second-by-second countdown, then the Bedtime lock at 8:00 PM | 09, 10, 14 |

The countdown takes were made by changing the emulator's time zone so Sam's real 8:00 PM bedtime was minutes away
(`adb shell service call alarm 3 s16 Asia/Kolkata`), then set back to America/Los_Angeles with automatic time zone on.
Riley was deleted afterwards; Crunchyroll is visible again.
