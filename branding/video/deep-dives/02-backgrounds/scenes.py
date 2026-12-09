"""Shots for "Backgrounds: a deep dive". Built by ../build_dive.py 02-backgrounds.

Same format as the tour's SCENES (../../tour/build_tour.py): name: (caption headline, second line, shots), each
shot (take in raw/, start, end, mode). Times are seconds in the take.
"""
TITLE_LINE = 'Backgrounds: a deep dive'
NAME = 'portal-backgrounds'
MUSIC_LOOPS = 1
MUSIC_FADE = 4.0

SCENES = {
    '00_title': (None, None, 'title.png'),
    '01_intro': (None, None, [
        ('bg_types2', 2.0, 8.0, 'c'),          # a video (Space 2) behind the apps
        ('bg_types', 72.0, 78.0, 'c'),         # a shader
        ('bg_types', 126.0, 132.0, 'c'),       # Scenic Travel: a village
        ('bg_types2', 52.0, 58.0, 'c'),        # Scenic Travel: a city street
    ]),
    '02_types': ('Four kinds of background', 'Off, shader, video or extension', [
        ('bg_types', 8.0, 12.0, 's'),          # Settings, Background, Type
        ('bg_types', 19.0, 25.0, 'c'),         # Off chosen, the plain home screen
        ('bg_types', 65.0, 71.0, 'c'),         # Shader chosen, the shader home screen
        ('bg_types2', 41.0, 47.0, 'c'),        # Scenic Travel chosen, its home screen
    ]),
    '03_video': ('Video backgrounds', 'One video, or a new one each day', [
        ('bg_pick', 0.0, 5.0, 's'),            # Settings, Videos: A new video each day, the current video
        ('bg_pick', 10.0, 16.0, 'c'),          # Choose a video
        ('bg_pick', 46.0, 52.0, 'c'),          # Aurora 2
        ('bg_pick', 70.0, 75.0, 'c'),          # the home screen with Aurora 2
    ]),
    '04_look': ('Brightness, speed and sound', 'Settings, Background', [
        ('bg_look', 21.0, 29.0, 'c'),          # Brightness 100% down to 25%
        ('bg_look', 8.0, 14.0, 'c'),           # Speed 0.5x to 2x
        ('bg_look', 34.0, 42.0, 'c'),          # Sound off, low, normal
        ('bg_look', 62.0, 66.0, 'c'),          # the brighter home screen
    ]),
    '05_shader': ('Animated shaders', '11 styles in 16 colors', [
        ('d_backgrounds', 28.0, 38.0, 'c'),    # the styles, all moving
        ('d_backgrounds', 56.0, 64.0, 'c'),    # the colors
        ('d_backgrounds', 100.0, 106.0, 'c'),  # color cycling
        ('d_home_shader', 2.0, 6.0, 'c'),      # the shader on the home screen
    ]),
    '06_download': ('Download free videos', 'From NASA and Pixabay', [
        ('bg_dl', 54.0, 62.0, 'c'),            # the NASA tab
        ('bg_dl', 76.0, 86.0, 'c'),            # search aurora, the results
        ('bg_dl', 26.0, 32.0, 'c'),            # Pixabay key: stays on this TV, stored encrypted
        ('bg_dl', 131.0, 139.0, 'c'),          # The Aurora Named STEVE: 80 MB, its creators
    ]),
    '07_purpose': ('What is it for?', 'Every day, birthdays or a holiday', [
        ('bg_dl2', 23.0, 33.0, 'c'),           # What is it for? Regular, Birthdays, holidays
        ('bg_dl2', 104.0, 113.0, 'c'),         # Downloaded tab, the video's menu, Change what it's for
        ('bg_dl2', 134.0, 139.0, 'c'),         # Delete
    ]),
    '08_holidays': ('Holidays', 'As many videos as you like, a different one each day', [
        ('bg_hol', 0.0, 6.0, 's'),             # the Holidays list
        ('bg_hol2', 14.0, 22.0, 'c'),          # Add a holiday, Make your own
        ('bg_hol', 146.0, 151.0, 'c'),         # a weekday of a month
        ('bg_hol', 86.0, 92.0, 'c'),           # Videos for Christmas
        ('bg_hol2', 64.0, 72.0, 'c'),          # Remove Mother's Day
    ]),
    '09_extension': ('Backgrounds from extensions', 'Scenic Travel', [
        ('bg_types', 126.0, 131.0, 'c'),       # Scenic Travel on the home screen
        ('bg_ext', 64.0, 69.0, 'c'),           # Browse extensions
        ('bg_ext', 41.0, 47.0, 'c'),           # allow it to draw the background
        ('bg_types', 116.0, 121.0, 'c'),       # choose it under Background
        ('bg_ext', 84.0, 89.0, 'c'),           # its catalog card: free to try, paid upgrade
    ]),
    '10_kids': ('Backgrounds for kids', 'A parent decides', [
        ('pc_sam', 112.0, 118.0, 'c'),         # Sam's home, with a shader
        ('pc_sam', 131.6, 137.45, 'e'),        # Sam's small Settings, ending on Background: Off, Shader or Video
        ('pc_kid_videos', 3.0, 9.0, 'c'),      # kids who can choose their video
        ('pc_kid_videos', 99.0, 105.0, 'c'),   # kids and animated backgrounds
    ]),
    '11_outro': (None, None, 'end.png'),
}

CHAPTERS = {
    '01_intro': 'Introduction', '02_types': 'Four kinds of background', '03_video': 'Video backgrounds',
    '04_look': 'Brightness, speed and sound', '05_shader': 'Animated shaders', '06_download': 'Downloading free videos',
    '07_purpose': "What a video is for", '08_holidays': 'Holidays', '09_extension': 'Scenic Travel and extensions',
    '10_kids': 'Backgrounds for kids', '11_outro': 'Get Portal',
}
