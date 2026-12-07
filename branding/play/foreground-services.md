# Foreground service declarations (Google Play)

Play Console → App content → Foreground service permissions. Portal declares `FOREGROUND_SERVICE_SPECIAL_USE` for three
services. For each one, Play asks what the task is, why it has to run in the foreground, and for a video of it in use. The
videos are in `fgs-videos/`; upload each to YouTube as **Unlisted** and paste its link. They were recorded on the Android TV
emulator with the demo profiles (Alex, and Sam as the kid profile), with Scenic Travel as the other app; `fgs-videos/build.py`
cuts and captions them from the recordings.

Portal is a home screen (launcher) for Android TV. Each service runs only while the person is in **another app** that they
opened from Portal, because that is when Portal's own screen isn't showing and the job still has to be done. None of them
runs while Portal is on screen, and none uses location, the microphone or the camera.

## Kid profile time limit (`.kids.KidsMonitorService`)

**Task:** Keeps a parent's daily time limit and bedtime for a kid profile while the kid is watching another app.

**Description to paste:**

> Portal is a TV home screen with kid profiles. A parent can give a kid a daily time limit and a bedtime. When the kid opens an
> app (for example a video app) from Portal, this service runs while that app is on screen. It shows the time left in a small label
> over the app now and then, counts down the last minute, and when the time is up covers the screen and returns the TV to
> Portal. It starts only when a kid profile opens an app and stops as soon as Portal is back on screen. It has to be a
> foreground service because it must keep time and act on schedule while another app is in front; a job scheduled by the
> system could run late and let the kid keep watching past the limit their parent set. The user can see it as an ongoing
> notification, and the parent turns it off by removing the time limit and bedtime.

**Video (`fgs-videos/kids-time-limit.mp4`, 55 s):** Sam's kid profile, with two minutes left today, opens Scenic Travel from
Portal. The time left shows over the app, then the last minute is counted down over it, and at zero the app is covered by
Portal's "Time's up" screen.

## Severe weather alerts (`.alerts.SevereAlertService`)

**Task:** Tells people about life-threatening weather while they are watching another app.

**Description to paste:**

> Portal shows the weather on the TV's home screen. When the US National Weather Service issues a warning for the person's
> area rated Severe or Extreme (a tornado, flash flood or severe thunderstorm warning, for example), people are usually
> watching another app, not the home screen. This service checks the National Weather Service every two minutes and, when a
> new severe warning is issued, shows a red banner across the top of whatever app is open, with a short tone, for 30
> seconds. The banner doesn't take the remote, so the app keeps working. Each warning is shown once. It has to be a foreground
> service because the warning must reach the person within minutes, while another app is in front, which deferred background
> work can't promise. It runs only while "Severe alerts over apps" is on in Portal's Weather settings and Portal has the
> "Display over other apps" permission; turning the setting off stops it. Only the location the person chose for the weather
> is used, and nothing is kept.

**Video (`fgs-videos/severe-alerts.mp4`, 52 s):** a real warning: the weather is set to Sanford, Florida, which was under a
Severe flood warning from the National Weather Service, then Scenic Travel is opened from Portal, and at the next check the red
banner appears over it for 30 seconds while the app keeps playing.

## Reminders (`.reminders.ReminderService`)

**Task:** Shows reminders the person set, on time, over the app they are watching.

**Description to paste:**

> Portal lets people set reminders on their TV ("take the bins out at 7", "the game starts at 8:30"), with a time, a repeat
> and a snooze. A reminder is only useful if it appears at its time, and on a TV people are almost always watching another
> app. This service keeps time for the reminders the person has set and, when one is due, shows a card across the top of the
> open app, with the tone they chose, which they can dismiss or snooze. It runs only while there is at least one reminder set,
> and stops when there are none. It has to be a foreground service because the card must appear at the minute the person
> asked for while another app is in front; exact alarms and deferred work don't let Portal draw the reminder over that app.

**Video (`fgs-videos/reminders.mp4`, 47 s):** a reminder ("The game starts", 10:40 AM, with a snooze button) is set in Portal,
Scenic Travel is opened, and at 10:40 the reminder card appears over it and is dismissed with the remote.
