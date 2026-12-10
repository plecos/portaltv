"""Builds the vertical Shorts (YouTube Shorts, TikTok, Instagram Reels) from the tour's raw takes.

    python3 build_shorts.py            # all of them, to out/shorts/NN-name.mp4
    python3 build_shorts.py 05 08      # only these

Each Short is 1080x1920, 30 fps: the hook line at the top for the whole Short, the TV footage full width
in the middle (1080x608, optionally zoomed into part of the screen), a caption under it that changes with
each shot, then the end card. No voice: a stretch of the tour's music runs under it. The text stays clear
of the bottom fifth and the right edge, where the apps draw their own buttons.
"""
import os
import subprocess
import sys
import tempfile
import urllib.parse

from build_tour import FPS, MUSIC, RAW, run

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, 'out', 'shorts')
CAPS = os.path.join(HERE, 'build', 'shorts')
RENDER = os.path.join(HERE, '..', '..', 'source', 'render.sh')
PAGES = '../video/source'            # vbg.html, vstep.html, vend.html, relative to render.sh
W, H, VY, VH = 1080, 1920, 656, 608  # frame, and where the footage sits
END = 3.5                            # end card
XF = 0.4                             # cross-fade into the end card
CAP_FADE = 0.2
MUSIC_GAIN_DB = -2.0                 # the track is mastered at -12 LUFS; this lands near -14

# name: (hook, music start in the track, shots). A shot is (take, start, end, caption, zoom); a caption of None
# keeps the previous one up. A shot may run past the end of its take: the last frame holds. zoom is None for the whole TV screen, or (x, y, width) of the part to show, in the
# take's 1920x1080 pixels (the height follows at 16:9).
AI_PANEL = (240, 150, 1440)          # the Ask AI panel
SHORTS = {
    '01-portal': ('A calmer home screen for your Android TV', 77.5, [
        ('a_intro', 0.2, 9.0, "Replaces your TV's stock launcher", None),
        ('b_home', 12.0, 20.0, 'Time, weather and your apps', None),
        ('d_home_shader', 2.0, 8.0, 'Live backgrounds', None),
        ('p_saver2', 21.0, 27.0, 'No ads. No tracking. No account.', None),
    ]),
    '02-backgrounds': ("Your TV's home screen, but it's space", 87.5, [
        ('b_home', 0.5, 4.5, 'Free NASA videos as your background', None),
        ('e_videos', 28.0, 33.0, "Search NASA's library", None),
        ('e_videos', 50.0, 55.0, 'Or find something calmer', None),
        ('d_backgrounds', 29.0, 37.0, 'Or animated shaders', (240, 0, 1440)),
        ('d_backgrounds', 56.0, 62.0, 'In any color', (240, 0, 1440)),
        ('d_home_shader', 6.0, 12.0, 'Right on your home screen', None),
    ]),
    '03-holidays': ('My TV decorates itself for birthdays', 202.5, [
        ('e_videos', 74.0, 84.0, 'Pick what each video is for', None),
        ('e_videos', 112.0, 118.0, 'Holidays are built in', None),
        ('e_videos', 134.0, 144.0, 'Or add your own', None),
        ('r_birthday', 9.0, 15.0, 'Plus family birthdays', None),
    ]),
    '04-profiles': ('Everyone gets their own TV home screen', 100.0, [
        ('j_profiles', 3.0, 9.0, "Who's watching?", None),
        ('j_profiles', 16.0, 30.0, 'Their own apps, background and settings', None),
        ('j_profiles', 86.0, 100.0, 'Add someone in seconds', None),
    ]),
    '05-ask-ai': ('I asked my TV for a movie and it opened Plex', 210.0, [
        ('k_search', 0.5, 9.0, 'Type and your apps appear', AI_PANEL),
        ('k_search', 13.0, 23.0, 'Or ask AI for a movie', AI_PANEL),
        ('k_search', 34.0, 41.0, 'It can set reminders', AI_PANEL),
        ('k_search', 61.0, 69.0, 'and open apps for you', AI_PANEL),
        ('k_search', 69.0, 73.0, None, None),   # Plex opens, full screen; the take ends here, so the last frame holds
    ]),
    '06-reminders': ("Reminders that pop up over whatever you're watching", 115.0, [
        ('h_reminder_card', 44.0, 50.0, 'Due now, right over your show', None),
        ('f_reminders', 1.0, 7.0, 'Add a reminder on the TV', None),
        ('f_reminders', 18.0, 23.0, 'Name it', None),
        ('f_reminders', 113.0, 119.0, 'Snooze or dismiss', None),
        ('h_reminder_card', 52.0, 58.0, None, None),
    ]),
    '07-weather': ('Live weather radar on your TV', 220.0, [
        ('g_weather', 0.5, 6.5, 'The full forecast, one click away', None),
        ('g_weather', 23.0, 27.0, 'Hourly', None),
        ('g_weather', 40.0, 44.0, '7 days', None),
        ('i_radar', 13.0, 20.0, 'Live radar', None),
        ('i_radar', 47.0, 55.0, 'Satellite, street and terrain maps', None),
        ('g_weather', 86.0, 92.0, 'Even the moon', None),
    ]),
    '08-kids': ('Screen time limits that actually work on Android TV', 230.0, [
        ('m_kids', 6.0, 16.0, 'Kids only see the apps you allow', None),
        ('l_kids_parent', 33.0, 42.0, 'Set a daily limit and bedtime', None),
        ('q_kids_lock', 2.0, 7.0, 'A countdown warns them first', None),
        ('q_kids_lock', 99.0, 104.0, 'Then the TV locks', None),
        ('q_kids_lock', 117.0, 124.0, "Only a parent's PIN unlocks it", None),
    ]),
    '09-screen-saver': ('The screen saver my TV should have had', 80.0, [
        ('p_saver', 14.0, 21.0, 'Your videos', None),
        ('p_saver2', 3.0, 15.0, 'With the time and weather', None),
        ('p_saver2', 17.0, 30.0, 'Moving, so nothing burns in', None),
    ]),
}


def render(page, query, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    url = f'{PAGES}/{page}' + (f'?{urllib.parse.urlencode(query)}' if query else '')
    subprocess.run([RENDER, url, path, str(W), str(H)], check=True)
    return path


def build(name, tmp):
    hook, music_at, shots = SHORTS[name]
    bg = render('vbg.html', {'h': hook}, os.path.join(CAPS, f'{name}-bg.png'))
    end = os.path.join(CAPS, 'end.png')
    if not os.path.exists(end):
        render('vend.html', None, end)
    main = sum(b - a for _, a, b, _, _ in shots)
    total = main + END - XF

    inputs = ['-loop', '1', '-t', f'{main:.3f}', '-i', bg]
    graph = []
    for k, (take, a, b, _, zoom) in enumerate(shots):
        inputs += ['-ss', f'{a:.3f}', '-t', f'{b - a:.3f}', '-i', os.path.join(RAW, take + '.mp4')]
        d = b - a   # screenrecord only writes changed frames: start the 30 fps grid at 0 and pad the end
        crop = ''
        if zoom:
            x, y, w = zoom
            crop = f'scale=1920:1080,crop={w}:{round(w * 9 / 16)}:{x}:{y},'
        graph.append(f'[{k + 1}:v]fps={FPS}:start_time=0,tpad=stop_mode=clone:stop_duration={d:.3f},'
                     f'trim=duration={d:.3f},setpts=PTS-STARTPTS,{crop}scale={W}:{VH}:flags=lanczos,setsar=1[p{k}]')
    n = len(shots)
    graph.append(''.join(f'[p{k}]' for k in range(n)) + f'concat=n={n}:v=1[tv]')
    graph.append(f'[0:v]fps={FPS},format=yuv420p[bg];[bg][tv]overlay=0:{VY}[v0]')

    # One caption per run of shots that share it, fading in at its first shot and out at the end of its last.
    runs, t = [], 0.0
    for _, a, b, cap, _ in shots:
        if cap is None and runs:
            runs[-1][2] = t + b - a
        elif cap:
            runs.append([cap, t, t + b - a])
        t += b - a
    last = '[v0]'
    for k, (cap, s, e) in enumerate(runs):
        png = render('vstep.html', {'t': cap}, os.path.join(CAPS, f'{name}-cap{k}.png'))
        i = inputs.count('-i')
        inputs += ['-loop', '1', '-t', f'{main:.3f}', '-i', png]
        fade_out = f',fade=out:st={e - CAP_FADE:.3f}:d={CAP_FADE}:alpha=1' if e < main - 0.05 else ''
        graph.append(f'[{i}:v]format=rgba,fade=in:st={s:.3f}:d={CAP_FADE}:alpha=1{fade_out}[c{k}];'
                     f'{last}[c{k}]overlay=format=auto[v{k + 1}]')
        last = f'[v{k + 1}]'

    i = inputs.count('-i')
    inputs += ['-loop', '1', '-t', f'{END:.3f}', '-i', end]
    graph.append(f'[{i}:v]fps={FPS},format=yuv420p[end];'
                 f'{last}format=yuv420p[main];[main][end]xfade=transition=fade:duration={XF}:offset={main - XF:.3f},'
                 f'fade=out:st={total - 0.5:.3f}:d=0.5,format=yuv420p[out]')

    i = inputs.count('-i')
    inputs += ['-ss', f'{music_at:.3f}', '-t', f'{total + 0.5:.3f}', '-i', MUSIC]
    graph.append(f'[{i}:a]aresample=48000,volume={MUSIC_GAIN_DB}dB,afade=in:d=0.3,'
                 f'afade=out:st={total - 2.0:.3f}:d=2.0,alimiter=limit=0.84:level=0,atrim=0:{total:.3f}[aout]')

    path = os.path.join(OUT, f'{name}.mp4')
    run(inputs + ['-filter_complex', ';'.join(graph), '-map', '[out]', '-map', '[aout]',
                  '-c:v', 'libx264', '-preset', 'slow', '-crf', '18', '-profile:v', 'high', '-pix_fmt', 'yuv420p',
                  '-r', str(FPS), '-c:a', 'aac', '-b:a', '192k', '-movflags', '+faststart', path])
    print(f'{path}: {total:.1f} s')


def main():
    os.makedirs(OUT, exist_ok=True)
    wanted = sys.argv[1:]
    with tempfile.TemporaryDirectory() as tmp:
        for name in SHORTS:
            if not wanted or any(name.startswith(w) for w in wanted):
                build(name, tmp)


if __name__ == '__main__':
    main()
