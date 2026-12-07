"""Builds the three foreground-service videos for the Play Console from emulator recordings.

    python3 build.py CLIPS_DIR

Also the app list video for the QUERY_ALL_PACKAGES declaration (app-list.mp4).

CLIPS_DIR holds the screen recordings (fgs_kids.mp4, fgs_alert.mp4, fgs_rem.mp4, fgs_rem2.mp4, fgs_apps.mp4, fgs_ext.mp4, made with
`adb shell screenrecord --size 1920x1080`); they are not kept here. The captions are PNGs in build/, rendered from
../../video/source/caption.html (see render_captions below). Scenes are trimmed, captioned and joined with the
showcase video's own code (../../video/source/build.py). Needs ffmpeg and Google Chrome.
"""
import os
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..', '..', 'video', 'source'))
import build as showcase  # noqa: E402

showcase.BUILD = os.path.join(HERE, 'build')

# Caption file -> (headline, second line).
CAPTIONS = {
    'kids_open': ("Sam's kid profile opens an app", 'Portal shows the time left over it'),
    'kids_last': ('The last minute is counted down', 'over the app, while it plays'),
    'kids_up': ("When time is up, the app is covered", 'and the TV goes back to Portal'),
    'alert_city': ('The weather is set to Sanford, Florida', 'under a Severe flood warning from the National Weather Service'),
    'alert_app': ('Then another app is opened', 'Portal checks for new severe warnings every two minutes'),
    'alert_banner': ('A new severe warning shows over the app', 'with a tone, for 30 seconds; the app keeps the remote'),
    'rem_set': ('A reminder is set in Portal', '“The game starts”, today at 10:40 AM'),
    'rem_app': ('Then another app is opened', None),
    'rem_card': ('At 10:40 the reminder shows over the app', 'and is dismissed with the remote'),
    'apps_home': ("Portal is the TV's home screen", 'It lists the apps installed on the TV and opens them'),
    'apps_search': ('Search finds installed apps by name', None),
    'apps_manage': ('Apps can be hidden, moved or uninstalled', 'Here Play Store is hidden from the home screen'),
    'apps_ext': ('Extensions are found among the installed apps', 'The list of apps never leaves the TV'),
}

# Video -> scenes: (kind, recording, start, end, caption, caption appears at). Times are the recording's seconds.
VIDEOS = {
    'kids-time-limit.mp4': [
        ('clip', 'fgs_kids.mp4', 1.0, 20.0, 'kids_open.png', 0.5),
        ('clip', 'fgs_kids.mp4', 33.0, 46.0, 'kids_last.png', 0.5),
        ('clip', 'fgs_kids.mp4', 84.0, 108.0, 'kids_up.png', 1.0),
    ],
    'severe-alerts.mp4': [
        ('clip', 'fgs_alert.mp4', 43.0, 58.0, 'alert_city.png', 0.5),
        ('clip', 'fgs_alert.mp4', 112.0, 119.0, 'alert_app.png', 0.3),
        ('clip', 'fgs_alert.mp4', 119.0, 150.0, 'alert_banner.png', 1.0),
    ],
    'reminders.mp4': [
        ('clip', 'fgs_rem.mp4', 31.0, 40.0, 'rem_set.png', 0.5),
        ('clip', 'fgs_rem2.mp4', 1.0, 13.5, None, 0),
        ('clip', 'fgs_rem2.mp4', 15.5, 25.0, 'rem_app.png', 0.5),
        ('clip', 'fgs_rem2.mp4', 160.0, 177.9, 'rem_card.png', 1.0),
    ],
    # For the QUERY_ALL_PACKAGES declaration, not a foreground service. fgs_ext_pad.mp4 is fgs_ext.mp4 with its last
    # frame held for 6 s (ffmpeg tpad=stop_mode=clone:stop_duration=6), since screenrecord stops when the screen does.
    'app-list.mp4': [
        ('clip', 'fgs_apps.mp4', 0.5, 15.5, 'apps_home.png', 0.5),
        ('clip', 'fgs_apps.mp4', 17.0, 30.5, 'apps_search.png', 0.5),
        ('clip', 'fgs_apps.mp4', 33.0, 45.0, 'apps_manage.png', 0.5),
        ('clip', 'fgs_ext_pad.mp4', 13.3, 20.6, 'apps_ext.png', 0.8),
    ],
}


def render_captions():
    from urllib.parse import urlencode
    os.makedirs(showcase.BUILD, exist_ok=True)
    render = os.path.join(HERE, '..', '..', 'source', 'render.sh')
    for name, (t, s) in CAPTIONS.items():
        query = urlencode({'t': t, **({'s': s} if s else {})})
        out = os.path.join(showcase.BUILD, name + '.png')
        subprocess.run([render, f'../video/source/caption.html?{query}', out, '1920', '1080'], check=True)


def build(scenes, clips, final):
    fade = showcase.FADE
    with tempfile.TemporaryDirectory() as tmp:
        parts = [showcase.scene(i, *s, clips, tmp) for i, s in enumerate(scenes)]
        inputs, graph, last, offset = [], [], '[0:v]', 0.0
        for path, _ in parts:
            inputs += ['-i', path]
        for i in range(1, len(parts)):
            offset += parts[i - 1][1] - fade
            graph.append(f'{last}[{i}:v]xfade=transition=fade:duration={fade}:offset={offset:.3f}[x{i}]')
            last = f'[x{i}]'
        total = sum(p[1] for p in parts) - fade * (len(parts) - 1)
        graph.append(f'{last}fade=in:st=0:d=0.4,fade=out:st={total - 0.6:.3f}:d=0.6,format=yuv420p[out]')
        showcase.run(inputs + ['-filter_complex', ';'.join(graph), '-map', '[out]',
                               '-c:v', 'libx264', '-preset', 'slow', '-crf', '20', '-profile:v', 'high',
                               '-pix_fmt', 'yuv420p', '-r', str(showcase.FPS), '-movflags', '+faststart', final])
        print(f'{final}: {total:.1f} s')


def main():
    clips = sys.argv[1]
    render_captions()
    for name, scenes in VIDEOS.items():
        build(scenes, clips, os.path.join(HERE, name))


if __name__ == '__main__':
    main()
