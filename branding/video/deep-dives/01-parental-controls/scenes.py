"""Shots for "Parental controls: a deep dive". Built by ../build_dive.py 01-parental-controls.

Same format as the tour's SCENES (../../tour/build_tour.py): name: (caption headline, second line, shots), each
shot (take in raw/, start, end, mode). Times are seconds in the take.
"""
TITLE_LINE = 'Parental controls: a deep dive'
NAME = 'portal-parental-controls'
# About 6:05, longer than the tour: the music takes the tour's loop twice (6:48) and fades out over the end card.
MUSIC_LOOPS = 2
MUSIC_FADE = 4.0

SCENES = {
    '00_title': (None, None, 'title.png'),
    '01_intro': (None, None, [
        ('pc_sam', 86.0, 94.0, 'c'),           # Sam's home: only Sam's apps
        ('pc_countdown', 66.0, 74.0, 'c'),     # "1 minute left" in red
        ('pc_countdown', 126.0, 136.0, 'c'),   # the bedtime moon arrives
        ('pc_sam', 26.0, 38.0, 'c'),           # the parent PIN picker
    ]),
    '02_pin': ('The parent PIN', 'Settings, Family', [
        ('pc_family', 2.0, 12.0, 's'),         # Settings, down to Family
        ('pc_family', 36.0, 52.0, 'c'),        # Change PIN: the picker, digits hidden
    ]),
    '03_remember': ('Remember the PIN for a while', '1 minute to an hour, or ask every time', [
        ('pc_family', 64.0, 90.0, 'c'),        # the remember-PIN choices
    ]),
    '04_kid_profile': ('Kid profiles', 'Only the apps you allow', [
        ('pc_add_kid', 0.0, 8.0, 'c'),         # Add New, Portal profile
        ('pc_add_kid', 37.0, 46.0, 'c'),       # tick Kid profile
        ('pc_add_kid', 96.0, 103.0, 'c'),      # Apps for Riley: PBS KIDS
        ('pc_add_kid', 107.0, 115.0, 'c'),     # and Scenic Travel
        ('pc_add_kid', 142.0, 154.0, 'e'),     # hold select on Sam: Make adult profile, Manage apps
    ]),
    '05_kid_home': ("A kid's home screen", 'Their apps, a small Settings, a PIN to leave', [
        ('pc_sam', 86.0, 96.0, 'c'),           # Sam's home
        ('pc_sam', 120.0, 140.0, 'c'),         # Sam's small Settings
        ('pc_leave', 4.0, 24.0, 'c'),          # choosing Alex asks for the PIN
    ]),
    '06_kid_search': ('Search for kids', 'Off, apps only, or apps + AI', [
        ('pc_family', 94.0, 116.0, 'e'),       # Search for each profile; Sam's level asks for the PIN
    ]),
    '07_kid_backgrounds': ('Backgrounds for kids', 'Their own video, if you allow it', [
        ('pc_kid_videos', 0.0, 12.0, 'c'),     # Settings, Videos: kids who can choose their video
        ('pc_kid_videos', 96.0, 109.7, 'c'),   # Settings, Extensions: kids and animated backgrounds
    ]),
    '08_schedule': ('Daily limit, bedtime, wake-up', 'Settings, Family, Kids schedule', [
        ('pc_schedule', 8.0, 30.0, 'c'),       # PIN, Sam's schedule, the daily limits
        ('pc_schedule', 44.0, 60.0, 'c'),      # bedtime
        ('pc_schedule', 70.0, 82.0, 'c'),      # wake-up
    ]),
    '09_time_left': ('Time left, only now and then', 'At 2 h, 1 h, 30, 15 and 5 minutes', [
        ('pc_5min', 50.0, 66.0, 'c'),          # "5 minutes left" in yellow, then the corner badge
        ('pc_countdown', 64.0, 80.0, 'c'),     # "1 minute left" in red, counting down
        ('pc_countdown', 108.0, 118.0, 'c'),   # the last seconds
    ]),
    '10_lock': ('Time is up', 'A full-screen lock until tomorrow', [
        ('pc_countdown', 120.0, 140.0, 'c'),   # the countdown ends: Bedtime
    ]),
    '11_unlock': ('Parent unlock', 'More time, until morning, or switch profile', [
        ('pc_sam', 30.0, 48.0, 'c'),           # the PIN, then Unlock Sam
        ('pc_sam', 50.0, 60.0, 'c'),           # Add how much time?
        ('pc_sam', 80.0, 84.0, 'c'),           # Dismiss lock until morning
    ]),
    '12_profile_code': ('Lock your own profile', 'A profile code', [
        ('pc_code', 14.0, 44.0, 'c'),          # hold select on Alex, Set profile code
    ]),
    '13_hide_apps': ('Hide apps on any profile', 'Bring them back in Settings, Apps', [
        ('pc_hide', 2.0, 24.0, 'c'),           # Crunchyroll: Hide from home screen
        ('pc_hide', 60.0, 80.0, 'c'),          # Settings, Apps, Hidden apps
        ('pc_hide', 84.0, 90.6, 'e'),          # back on the home screen
    ]),
    '14_limits': ('Good to know', None, [
        ('pc_5min', 60.0, 76.0, 'c'),          # the time-left badge over an app
        ('pc_sam', 140.0, 156.0, 'c'),         # Sam's home
    ]),
    '15_outro': (None, None, 'end.png'),
}

CHAPTERS = {
    '01_intro': 'Introduction', '02_pin': 'The parent PIN', '03_remember': 'Remembering the PIN',
    '04_kid_profile': 'Adding a kid profile', '05_kid_home': "A kid's home screen", '06_kid_search': 'Search for kids',
    '07_kid_backgrounds': 'Backgrounds for kids', '08_schedule': 'Daily limit, bedtime and wake-up',
    '09_time_left': 'Time-left reminders', '10_lock': 'When time is up', '11_unlock': 'Parent unlock',
    '12_profile_code': 'A code for your own profile', '13_hide_apps': 'Hiding apps', '14_limits': 'Good to know',
    '15_outro': 'Get Portal',
}
