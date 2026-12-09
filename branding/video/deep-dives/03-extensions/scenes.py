"""Shots for "Extensions: a deep dive". Built by ../build_dive.py 03-extensions.

Same format as the tour's SCENES (../../tour/build_tour.py): name: (caption headline, second line, shots), each
shot (take in raw/, start, end, mode). Times are seconds in the take. bg_types and bg_types2
are links to video 2's takes.
"""
TITLE_LINE = 'Extensions: a deep dive'
NAME = 'portal-extensions'
MUSIC_LOOPS = 1
MUSIC_FADE = 4.0

SCENES = {
    '00_title': (None, None, 'title.png'),
    '01_intro': (None, None, [
        ('ex_home', 0.0, 6.0, 's'),            # the home screen with an extension's button and text
        ('bg_types2', 50.0, 56.0, 'c'),        # Scenic Travel as the background
        ('ex_cat', 4.0, 10.0, 'c'),            # the catalog
        ('ex_perm', 0.0, 6.0, 's'),            # Settings, Extensions
    ]),
    '02_what': ('What is an extension?', 'An app that tells Portal what it offers', [
        ('ex_perm', 4.5, 11.0, 's'),           # an extension's page: it would put on your home screen
        ('ex_perm', 13.0, 19.0, 'c'),          # what it can ask to do
        ('ex_home', 12.0, 19.0, 'c'),          # a button and text, with the extension badge
        ('ex_home', 84.0, 90.0, 'c'),          # a tile's screen
    ]),
    '03_catalog': ('The catalog', 'Browse extensions', [
        ('ex_cat', 4.0, 9.0, 'c'),             # the grid
        ('ex_cat', 20.0, 25.0, 'c'),           # search
        ('ex_cat', 60.0, 67.0, 'c'),           # Portal TV Weather's card
        ('ex_cat', 76.0, 83.0, 'c'),           # Scenic Travel's card
    ]),
    '04_install': ('Installing', 'Checked against the catalog', [
        ('ex_install', 28.0, 33.0, 'c'),       # the card: signer, version, size, source
        ('ex_install', 46.0, 51.0, 'c'),       # the parent PIN
        ('ex_install', 62.0, 67.0, 'c'),       # Android asks you to confirm
        ('ex_install', 82.0, 87.0, 'c'),       # installed, nothing allowed yet
        ('ex_cat', 78.0, 83.0, 'c'),           # Scenic Travel: from Google Play
    ]),
    '05_allow': ('You decide what it can do', 'One thing at a time', [
        ('ex_perm', 0.0, 5.0, 's'),            # the list with the solid shield
        ('ex_perm', 13.0, 19.0, 'c'),          # the checkboxes
        ('ex_perm', 20.0, 27.0, 'c'),          # switching them on
        ('ex_perm', 60.0, 66.0, 'c'),          # Allow Smart Home?
    ]),
    '06_home': ('On the home screen', 'Tiles, buttons and text', [
        ('ex_home', 8.0, 14.0, 'c'),           # the line under the clock and its button
        ('ex_home', 16.0, 23.0, 'c'),          # the top bar
        ('ex_home', 48.0, 54.0, 'c'),          # the tiles among the apps
        ('ex_home', 84.0, 90.0, 'c'),          # a tile opened
    ]),
    '07_scenic': ('Scenic Travel', 'The real sky, in pixel art', [
        ('bg_types2', 48.0, 54.0, 'c'),        # Scenic Travel on the home screen
        ('ex_scenic', 6.0, 11.0, 'c'),         # its page: Verified, allowed
        ('ex_scenic', 21.0, 28.0, 'c'),        # its settings, with the live preview
        ('ex_scenic', 32.0, 39.0, 'c'),
        ('ex_scenic', 44.0, 51.0, 'c'),
        ('bg_types', 126.0, 132.0, 'c'),       # a village
    ]),
    '08_weather': ('Even the weather', 'Portal TV Weather is an extension', [
        ('ex_scenic', 0.0, 4.0, 's'),          # the Extensions list
        ('ex_weather', 12.0, 18.0, 'c'),       # Settings, Weather
        ('ex_weather', 20.0, 26.0, 'c'),       # source and page
        ('ex_weather', 30.0, 36.0, 'c'),       # the other source
    ]),
    '09_trust': ('Staying in control', 'Signed, checked, and yours to switch off', [
        ('ex_perm', 5.0, 10.0, 's'),           # Not verified: it isn't in the catalog
        ('ex_perm', 60.0, 66.0, 'c'),          # the stronger warning before you allow
        ('ex_cat', 76.0, 82.0, 'c'),           # a listed extension's card
        ('ex_install', 82.0, 87.0, 'c'),       # nothing is allowed until you allow it
    ]),
    '10_kids': ('Extensions and kids', 'A parent decides', [
        ('ex_kids', 0.0, 4.0, 's'),            # who's watching
        ('ex_kids', 20.0, 26.0, 'c'),          # Sam's menu: Manage apps
        ('ex_kids', 36.0, 44.0, 'c'),          # Apps for Sam: extension tiles marked
        ('ex_cat', 0.0, 4.0, 's'),             # Settings, Extensions: Kids and animated backgrounds
    ]),
    '11_write': ('Make your own', 'No SDK, any Android app', [
        ('ex_scenic', 24.0, 30.0, 'c'),        # an extension's own settings page
        ('ex_perm', 5.0, 10.0, 's'),           # an example extension and what it asks for
    ]),
    '12_outro': (None, None, 'end.png'),
}

CHAPTERS = {
    '01_intro': 'Introduction', '02_what': 'What is an extension?', '03_catalog': 'The catalog',
    '04_install': 'Installing', '05_allow': 'Choosing what it can do', '06_home': 'On the home screen',
    '07_scenic': 'Scenic Travel', '08_weather': 'Even the weather', '09_trust': 'Staying in control',
    '10_kids': 'Extensions and kids', '11_write': 'Make your own', '12_outro': 'Get Portal',
}
