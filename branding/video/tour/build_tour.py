"""Builds the tour video from the raw emulator takes, the on-screen captions and the title and end cards.

    python3 build_tour.py               # renders the captions, then writes out/portal-tour.mp4
    python3 build_tour.py --only 07     # just one scene, to out/scene-07.mp4, for checking a cut

Scene lengths come from make_captions.schedule(): estimated from the narration text until the audio
files exist in narration/, then the real lengths, so running this again after recording the voice
re-times every scene. Each scene is a list of shots from the takes in raw/. A shot's mode says how it
gives or takes time when the scene's length differs from the footage:
    's' keeps its start and moves its end, 'e' keeps its end, 'c' trims or grows both ends,
    'f' is fixed and never changes.
If narration audio exists it is laid in at each scene's start. The music (MUSIC) runs under it: it is
lengthened by playing a stretch again (MUSIC_LOOP) and its level follows the voice, full over the title,
ducked under the words, lifting a little in the pauses between scenes and coming back up for the end card.
Needs ffmpeg, and Google Chrome for rendering the captions (../../source/render.sh).
"""
import os
import subprocess
import sys
import tempfile
import urllib.parse

import make_captions

HERE = os.path.dirname(os.path.abspath(__file__))
RAW = os.path.join(HERE, 'raw')
CAPS = os.path.join(HERE, 'build')
OUT = os.path.join(HERE, 'out')
CARDS = os.path.join(HERE, '..', 'build')          # title.png and end.png from the showcase
RENDER = os.path.join(HERE, '..', '..', 'source', 'render.sh')
FADE = 0.5      # cross-fade between scenes
LEAD = 0.6      # picture starts this long before the scene's narration
CAP_IN, CAP_FOR = 0.8, 7.0   # caption appears this far into a scene and stays this long
TAIL = 6.0      # end card stays this long after the last words: the music swells, then fades out on its own
FPS = 30
NAME = 'portal-tour'   # the output file's name; ../deep-dives/build_dive.py points this and the folders at a deep dive
MUSIC = os.path.join(HERE, 'music', 'eveningland-nimbus.mp3')   # "Nimbus" by Eveningland, YouTube Audio Library
# Plays the track to MUSIC_LOOP[1], then cross-fades over MUSIC_LOOP[2] seconds back to MUSIC_LOOP[0]. The jump is
# 63.75 s (the track is 96 BPM) between two stretches that sound alike, found by comparing the audio. It makes the
# 4:40 track 5:44, so its own fade-out (the last 4 s) comes just after the last words. Re-check both with the
# end card if the narration changes length.
MUSIC_LOOP = (205.0, 268.75, 2.0)
MUSIC_LOOPS = 1      # how many times to take that jump; a longer video takes it more than once
MUSIC_FADE = 1.0     # fade-out at the very end; longer when the video ends before the track's own ending
MUSIC_DB = {'full': -3.0, 'voice': -22.0, 'pause': -16.0, 'end': -5.0}   # gain on the track (it is mastered at -12 LUFS)

# name: (caption headline, second line, shots). Times are seconds in the take.
SCENES = {
    '00_title': (None, None, 'title.png'),
    '01_intro': (None, None, [
        ('b_home', 0.0, 21.0, 's'),
    ]),
    '02_home': ('Your home screen', 'Time, weather and your apps', [
        ('a_intro', 0.2, 9.0, 'f'),           # the ring draws itself and reveals the home screen
        ('b_home', 20.0, 45.0, 'e'),           # focus on Plex, open it (icon flies), back home
    ]),
    '03_apps': ('Arrange it your way', 'Tiles, icons or a list. Hide or move any app', [
        ('c_apps', 32.0, 40.0, 'c'),           # Apps settings: switch to List
        ('c_apps', 56.0, 72.0, 'c'),           # the list layout
        ('c_apps', 104.0, 120.0, 'e'),         # app menu on Fubo: Hide from home screen
    ]),
    '04_backgrounds': ('Live backgrounds', 'Videos or animated shaders', [
        ('d_backgrounds', 26.0, 48.0, 'c'),    # shader picker opens, step through styles
        ('d_backgrounds', 52.0, 76.0, 'c'),    # colors
        ('d_backgrounds', 98.0, 110.0, 'c'),   # color cycling on, Done
        ('d_home_shader', 0.0, 20.0, 'c'),     # the shader on the home screen
    ]),
    '05_videos': ('Free videos from NASA and Pixabay', 'Plus holidays and birthdays', [
        ('e_videos', 28.0, 34.0, 'c'),         # NASA results
        ('e_videos', 50.0, 58.0, 'c'),         # aurora results
        ('e_videos', 74.0, 88.0, 'c'),         # what is it for: background, birthdays, holidays
        ('e_videos', 112.0, 122.0, 'c'),       # the Holidays list
        ('e_videos', 134.0, 147.0, 'c'),       # add Valentine's Day
        ('e_videos', 155.0, 161.0, 'c'),       # the list with Feb 14
        ('r_birthday', 9.0, 16.0, 'c'),        # Family: Jordan's birthday
    ]),
    '06_profiles': ('A profile for everyone', 'Their own apps, background and settings', [
        ('j_profiles', 3.0, 10.0, 'c'),        # Who's watching?
        ('j_profiles', 16.0, 34.0, 'c'),       # choose Jordan: ring, Jordan's home screen
        ('j_profiles', 80.0, 102.0, 'c'),      # Add profile: Google account, QR code
    ]),
    '07_search': ('Search, speak, or ask AI', 'Your own AI: OpenAI, Claude, Gemini or your own server', [
        ('k_search', 0.5, 12.0, 'c'),          # open search, type "pl": apps filter
        ('k_search', 13.0, 27.0, 's'),         # ask a question, the answer
        ('k_search', 34.0, 43.0, 's'),         # "remind me to water the plants": confirm
        ('k_search', 53.0, 60.0, 'c'),         # reminder set
        ('k_search', 61.0, 70.9, 'e'),       # "open Plex for me": Plex opens
    ]),
    '08_reminders': ('Reminders', "On top of whatever's playing", [
        ('f_reminders', 1.0, 9.0, 'c'),        # Add reminder
        ('f_reminders', 18.0, 24.0, 'c'),      # its title
        ('f_reminders', 93.0, 101.0, 'c'),     # tone
        ('f_reminders', 113.0, 126.0, 'c'),    # snooze button
        ('h_reminder_card', 44.0, 60.0, 'c'),  # the card arrives over Plex
    ]),
    '09_weather': ('The full forecast', 'Hourly, 7 days, air quality and the moon', [
        ('g_weather', 0.5, 9.0, 's'),          # home, open the weather
        ('g_weather', 22.0, 30.0, 'c'),        # next 12 hours
        ('g_weather', 39.0, 48.0, 'c'),        # 7 days
        ('g_weather', 57.0, 66.0, 'c'),        # details
        ('g_weather', 84.0, 93.0, 'e'),        # the moon
    ]),
    '10_radar': ('Live radar and weather alerts', 'National Weather Service alerts in the US', [
        ('i_radar', 12.0, 27.0, 'c'),          # full screen, the radar loops
        ('i_radar', 27.0, 37.0, 'c'),          # zoom
        ('i_radar', 45.0, 75.0, 'c'),          # map styles
        ('i_radar', 86.0, 108.0, 'c'),         # move with the arrows
        ('i_radar', 114.0, 130.0, 'c'),        # the pin, back to dark
        ('g_weather', 0.5, 9.0, 'c'),          # the alert badge and banner
    ]),
    '11_kids': ('Kid profiles', 'Allowed apps, time limits and bedtime', [
        ('m_kids', 4.0, 22.0, 'c'),            # choose Sam: fewer apps
        ('m_kids', 44.0, 56.0, 'c'),           # a small settings menu
        ('l_kids_parent', 32.0, 47.0, 'c'),    # the parent sets the schedule
        ('q_kids_lock', 2.0, 8.0, 'c'),        # 5 minutes left
        ('q_kids_lock', 25.0, 35.0, 'c'),      # 1 minute left, red countdown
        ('q_kids_lock', 99.0, 108.0, 'c'),     # bedtime lock
        ('q_kids_lock', 117.0, 126.0, 'c'),    # the PIN picker
        ('q_kids_lock', 130.0, 142.0, 'c'),    # Unlock Sam options
    ]),
    '12_saver': ('Screen saver', 'Your videos, with the time and weather', [
        ('p_saver', 14.0, 22.0, 'c'),          # Screen Saver settings
        ('p_saver', 44.0, 58.0, 'c'),          # clock and type options
        ('p_saver2', 3.0, 35.0, 'c'),          # the screen saver
    ]),
    '13_extensions': ('Extensions', 'Add-ons you allow, one permission at a time', [
        ('o_extensions', 9.0, 16.0, 'c'),      # Extensions in Settings
        ('o_extensions', 27.0, 34.0, 'c'),     # Browse extensions
        ('o_extensions', 38.0, 56.0, 'c'),     # a card's details: what it asks for
        ('o_extensions', 94.0, 112.0, 'c'),    # the permission page
    ]),
    '14_setup': ('Set up in minutes', 'Portal sets up the TV for you', [
        ('s_setup', 1.0, 8.0, 'c'),            # Welcome
        ('s_setup', 80.0, 97.0, 'c'),          # voice search and Android's prompt
        ('s_setup2', 100.0, 110.0, 'f'),        # Finish: through the ring to the home screen
    ]),
    '15_outro': (None, None, 'end.png'),
}


def run(args):
    subprocess.run(['ffmpeg', '-nostdin', '-v', 'error', '-y'] + args, check=True, stdin=subprocess.DEVNULL)


def duration(take):
    out = subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0',
                          os.path.join(RAW, take + '.mp4')], capture_output=True, text=True, check=True)
    return float(out.stdout)


def fit(shots, length):
    """Stretches or trims the shots, by their modes, to fill length seconds; returns (take, a, b) and any shortfall."""
    fixed = sum(b - a for _, a, b, m in shots if m == 'f')
    free = sum(b - a for _, a, b, m in shots if m != 'f')
    r = max(0.05, (length - fixed) / free) if free else 1
    out = []
    for take, a, b, mode in shots:
        if mode != 'f':
            d, end = (b - a) * r, duration(take)
            if mode == 's':
                a, b = a, a + d
            elif mode == 'e':
                a, b = b - d, b
            else:
                mid = (a + b) / 2
                a, b = mid - d / 2, mid + d / 2
            if a < 0:
                a, b = 0, b - a
            if b > end:
                a, b = max(0, a - (b - end)), end
        out.append((take, a, b))
    return out, max(0.0, length - sum(b - a for _, a, b in out))


def caption_png(name, title, sub):
    path = os.path.join(CAPS, f'cap_{name}.png')
    q = urllib.parse.urlencode({'t': title, 's': sub or ''})
    subprocess.run([RENDER, f'../video/source/caption.html?{q}', path, '1920', '1080'], check=True)
    return path


def scene(i, name, length, tmp):
    title, sub, shots = SCENES[name]
    out = os.path.join(tmp, f's{i:02}.mp4')
    norm = f'fps={FPS},scale=1920:1080:flags=lanczos,setsar=1,format=yuv420p'
    if isinstance(shots, str):   # a card
        inputs, graph = ['-loop', '1', '-t', f'{length:.3f}', '-i', os.path.join(CARDS, shots)], f'[0:v]{norm}[v]'
    else:
        parts, short = fit(shots, length)
        inputs, chain = [], ''
        for k, (take, a, b) in enumerate(parts):
            inputs += ['-ss', f'{a:.3f}', '-t', f'{b - a:.3f}', '-i', os.path.join(RAW, take + '.mp4')]
            d = b - a   # screenrecord only writes changed frames: start the 30 fps grid at 0 and pad the end
            chain += (f'[{k}:v]fps={FPS}:start_time=0,tpad=stop_mode=clone:stop_duration={d:.3f},'
                      f'trim=duration={d:.3f},setpts=PTS-STARTPTS,{norm}[p{k}];')
        graph = chain + ''.join(f'[p{k}]' for k in range(len(parts))) + f'concat=n={len(parts)}:v=1'
        graph += f',tpad=stop_mode=clone:stop_duration={short + 0.1:.3f}[v]' if short > 0.05 else '[v]'
        if short > 0.5:
            print(f'  {name}: footage {short:.1f} s short, holding the last frame')
    if title:
        cap = caption_png(name, title, sub)
        k = inputs.count('-i')
        stay = min(CAP_FOR, length - CAP_IN - FADE - 0.6)
        inputs += ['-loop', '1', '-t', f'{length:.3f}', '-i', cap]
        graph += (f';[{k}:v]format=rgba,fade=in:st={CAP_IN}:d=0.4:alpha=1,'
                  f'fade=out:st={CAP_IN + stay:.3f}:d=0.5:alpha=1[c];[v][c]overlay=0:0:shortest=1,format=yuv420p[o]')
        label = '[o]'
    else:
        label = '[v]'
    run(inputs + ['-filter_complex', graph, '-map', label, '-t', f'{length:.3f}',
                  '-c:v', 'libx264', '-preset', 'medium', '-crf', '14', '-r', str(FPS), out])
    return out


def music_bed(index, spans, end):
    """The filter for input `index` (MUSIC): looped to length, its level following the voice `spans`."""
    back, jump, xf = MUSIC_LOOP
    db = MUSIC_DB
    # (time, dB) points joined by straight lines: full until just before the first words, down under the
    # voice, up a little in each pause between scenes, and up for the end card after the last words.
    points = [(0.0, db['full']), (spans[0][0] - 1.0, db['full']), (spans[0][0] - 0.1, db['voice'])]
    for (_, e), (s, _) in zip(spans, spans[1:]):
        if s - e > 0.9:
            points += [(e + 0.05, db['voice']), (e + 0.4, db['pause']), (s - 0.45, db['pause']), (s - 0.05, db['voice'])]
    last = spans[-1][1]
    points += [(last + 0.2, db['voice']), (last + 1.7, db['end']), (end + 1.0, db['end'])]
    gain = '+'.join(f'between(t,{a:.3f},{b:.3f})*({ga}+({gb - ga})*(t-{a:.3f})/{b - a:.3f})'
                    for (a, ga), (b, gb) in zip(points, points[1:]) if b > a)
    # The track up to the jump, then the looped stretch again MUSIC_LOOPS - 1 times, then on to the track's end,
    # each piece cross-faded into the next.
    n = MUSIC_LOOPS + 1
    trims = [f'atrim=0:{jump + xf / 2}'] + [f'atrim={back - xf / 2}:{jump + xf / 2}'] * (n - 2) + [f'atrim={back - xf / 2}']
    graph = f'[{index}:a]aresample=48000,asplit={n}' + ''.join(f'[m{k}]' for k in range(n)) + ';'
    graph += ''.join(f'[m{k}]{t},asetpts=PTS-STARTPTS[p{k}];' for k, t in enumerate(trims))
    last = '[p0]'
    for k in range(1, n):
        graph += f'{last}[p{k}]acrossfade=d={xf}:c1=qsin:c2=qsin[x{k}];'
        last = f'[x{k}]'
    return (graph + f"{last}volume='pow(10,({gain})/20)':eval=frame,"
            f'afade=in:d=0.5,afade=out:st={end - MUSIC_FADE:.3f}:d={MUSIC_FADE},atrim=0:{end:.3f}[music]')


def main():
    os.makedirs(CAPS, exist_ok=True)
    os.makedirs(OUT, exist_ok=True)
    plan = make_captions.schedule()
    # Where each scene's picture starts on the final timeline: the title at 0, each scene LEAD before its
    # words, the end card holding TAIL after the last words. A scene runs FADE longer than its slot,
    # because the cross-fade into the next one overlaps it.
    starts = [0.0] + [t - LEAD for _, _, t, _, _ in plan]
    end = plan[-1][2] + plan[-1][3] + TAIL
    names = ['00_title'] + [p[0] for p in plan]
    lengths = [starts[k + 1] - starts[k] + FADE for k in range(len(starts) - 1)] + [end - starts[-1]]
    only = sys.argv[sys.argv.index('--only') + 1] if '--only' in sys.argv else None
    with tempfile.TemporaryDirectory() as tmp:
        parts = []
        for i, (name, length) in enumerate(zip(names, lengths)):
            if only and not name.startswith(only):
                continue
            print(f'{name:16} {starts[i]:7.2f} s  {length:5.1f} s')
            parts.append((scene(i, name, length, tmp), length))
        if only:
            final = os.path.join(OUT, f'scene-{only}.mp4')
            os.replace(parts[0][0], final)
            print(final)
            return
        inputs, graph, last, offset = [], [], '[0:v]', 0.0
        for path, _ in parts:
            inputs += ['-i', path]
        for i in range(1, len(parts)):
            offset += parts[i - 1][1] - FADE
            graph.append(f'{last}[{i}:v]xfade=transition=fade:duration={FADE}:offset={offset:.3f}[x{i}]')
            last = f'[x{i}]'
        graph.append(f'{last}fade=in:st=0:d=0.6,fade=out:st={end - 1.0:.3f}:d=1.0,format=yuv420p[out]')
        maps = ['-map', '[out]']
        voice = [(t, a) for _, _, t, _, a in plan if a]
        music = os.path.exists(MUSIC)
        if voice:
            # The sound is mixed in its own run, into a WAV: with it in the same graph as the crossfades,
            # ffmpeg 9 sometimes stalls for good partway through (one core busy, nothing written).
            ainputs = []
            for t, a in voice:
                ainputs += ['-i', a]
            mix = ''.join(f'[{k}:a]adelay={int(t * 1000)}:all=1[a{k}];' for k, (t, _) in enumerate(voice))
            labels = ''.join(f'[a{k}]' for k in range(len(voice)))
            if music:
                ainputs += ['-i', MUSIC]
                spans = [(t, t + length) for _, _, t, length, a in plan if a]
                mix += music_bed(len(voice), spans, end) + ';'
                labels += '[music]'
            count = len(voice) + (1 if music else 0)
            sound = os.path.join(tmp, 'sound.wav')
            run(ainputs + ['-filter_complex', mix + labels + f'amix=inputs={count}:normalize=0,'
                           f'alimiter=limit=0.84:level=0,apad,atrim=0:{end:.3f}[aout]', '-map', '[aout]', sound])
            inputs += ['-i', sound]
            maps += ['-map', f'{len(parts)}:a', '-c:a', 'aac', '-b:a', '192k']
        final = os.path.join(OUT, f'{NAME}.mp4')
        run(inputs + ['-filter_complex', ';'.join(graph)] + maps +
            ['-c:v', 'libx264', '-preset', 'slow', '-crf', '18', '-profile:v', 'high', '-pix_fmt', 'yuv420p',
             '-r', str(FPS), '-movflags', '+faststart', final])
        print(f'{final}: {end:.1f} s, {"with" if voice else "no"} narration, {"with" if voice and music else "no"} music')


if __name__ == '__main__':
    main()
