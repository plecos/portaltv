"""Builds Portal's showcase video from the emulator recordings, the caption overlays and the title and end cards.

    python3 build.py CLIPS_DIR OUT.mp4

CLIPS_DIR holds the screen recordings (a_intro.mp4 and the rest, made with `adb shell screenrecord`).
The cards and captions are PNGs in ../build, rendered from the pages here with ../../source/render.sh.
Needs ffmpeg. Each scene is trimmed, set to 30 fps, given its caption, then the scenes are joined with
short cross-fades.
"""
import os
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
BUILD = os.path.join(HERE, '..', 'build')
FADE = 0.5   # cross-fade between scenes, seconds
FPS = 30

# (kind, source, start, end or length, caption, caption appears at). Times are in the recording's seconds.
SCENES = [
    ('card', 'title.png', 0, 3.5, None, 0),
    ('clip', 'a_intro.mp4', 1.70, 6.9, None, 0),
    ('clip', 'b_home.mp4', 0.8, 7.6, 'cap_home.png', 0.3),
    ('clip', 'c_profiles.mp4', 0.7, 12.0, 'cap_profiles.png', 0.6),
    ('clip', 'd_search.mp4', 0.8, 13.0, 'cap_search.png', 1.6),
    ('clip', 'e_weather.mp4', 1.0, 12.0, 'cap_weather.png', 1.2),
    ('clip', 'f_saver2.mp4', 2.2, 10.5, 'cap_saver.png', 0.6),
    ('card', 'end.png', 0, 5.5, None, 0),
]


def run(args):
    subprocess.run(['ffmpeg', '-v', 'error', '-y'] + args, check=True)


def scene(i, kind, src, a, b, cap, cap_at, clips, tmp):
    out = os.path.join(tmp, f's{i}.mp4')
    length = b - a
    norm = f'fps={FPS},scale=1920:1080:flags=lanczos,setsar=1'
    if kind == 'card':
        inputs = ['-loop', '1', '-t', str(length), '-i', os.path.join(BUILD, src)]
    else:
        inputs = ['-ss', str(a), '-to', str(b), '-i', os.path.join(clips, src)]
    if cap:
        # The caption fades in a moment after the scene starts and out before it ends.
        out_at = length - FADE - 0.5
        graph = (f'[0:v]{norm},format=yuv420p[v];'
                 f'[1:v]format=rgba,fade=in:st={cap_at}:d=0.4:alpha=1,fade=out:st={out_at}:d=0.4:alpha=1[c];'
                 f'[v][c]overlay=0:0:shortest=1,format=yuv420p[o]')
        inputs += ['-loop', '1', '-t', str(length), '-i', os.path.join(BUILD, cap)]
    else:
        graph = f'[0:v]{norm},format=yuv420p[o]'
    run(inputs + ['-filter_complex', graph, '-map', '[o]', '-t', str(length),
                  '-c:v', 'libx264', '-preset', 'medium', '-crf', '14', '-r', str(FPS), out])
    return out, length


def main():
    clips, final = sys.argv[1], sys.argv[2]
    with tempfile.TemporaryDirectory() as tmp:
        parts = [scene(i, *s, clips, tmp) for i, s in enumerate(SCENES)]
        inputs, graph, last, offset = [], [], '[0:v]', 0.0
        for path, _ in parts:
            inputs += ['-i', path]
        for i in range(1, len(parts)):
            offset += parts[i - 1][1] - FADE
            label = f'[x{i}]'
            graph.append(f'{last}[{i}:v]xfade=transition=fade:duration={FADE}:offset={offset:.3f}{label}')
            last = label
        total = sum(p[1] for p in parts) - FADE * (len(parts) - 1)
        # Fade in from black at the start and out to black at the end.
        graph.append(f'{last}fade=in:st=0:d=0.6,fade=out:st={total - 0.8:.3f}:d=0.8,format=yuv420p[out]')
        run(inputs + ['-filter_complex', ';'.join(graph), '-map', '[out]',
                      '-c:v', 'libx264', '-preset', 'slow', '-crf', '17', '-profile:v', 'high',
                      '-pix_fmt', 'yuv420p', '-r', str(FPS), '-movflags', '+faststart', final])
        print(f'{final}: {total:.1f} s')


if __name__ == '__main__':
    main()
