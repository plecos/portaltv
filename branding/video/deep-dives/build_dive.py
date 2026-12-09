"""Builds one deep-dive video with the tour's tools (../tour/build_tour.py and make_captions.py).

    python3 build_dive.py 01-parental-controls            # captions, chapters, then out/<NAME>.mp4
    python3 build_dive.py 01-parental-controls --only 07  # one scene, to out/scene-07.mp4

The folder holds scenes.py (SCENES, CHAPTERS, NAME, TITLE_LINE, and optionally MUSIC_LOOP, MUSIC_LOOPS, MUSIC_FADE, TAIL), raw/ (the takes) and
narration/ (NN_name.txt and, once recorded, NN_name.mp3). The title and end cards are rendered into build/ with
the deep dive's title and without Google Play, which Portal isn't on yet.
"""
import importlib.util
import os
import subprocess
import sys
import urllib.parse

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..', 'tour'))
import build_tour  # noqa: E402
import make_captions  # noqa: E402

END_LINE = 'Free for Android TV and Google TV'


def main():
    folder = os.path.join(HERE, sys.argv[1].rstrip('/'))
    spec = importlib.util.spec_from_file_location('scenes', os.path.join(folder, 'scenes.py'))
    cfg = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(cfg)

    build = os.path.join(folder, 'build')
    os.makedirs(build, exist_ok=True)
    render = build_tour.RENDER
    for page, out, query in (('title', 'title.png', {'s': cfg.TITLE_LINE}), ('end', 'end.png', {'free': END_LINE})):
        subprocess.run([render, f'../video/source/{page}.html?{urllib.parse.urlencode(query)}',
                        os.path.join(build, out), '1920', '1080'], check=True)

    make_captions.HERE = folder
    make_captions.NARRATION = os.path.join(folder, 'narration')
    make_captions.CHAPTERS = cfg.CHAPTERS
    make_captions.NAME = cfg.NAME
    build_tour.RAW = os.path.join(folder, 'raw')
    build_tour.CAPS = build
    build_tour.CARDS = build
    build_tour.OUT = os.path.join(folder, 'out')
    build_tour.SCENES = cfg.SCENES
    build_tour.NAME = cfg.NAME
    for setting in ('MUSIC_LOOP', 'MUSIC_LOOPS', 'MUSIC_FADE', 'TAIL'):
        if hasattr(cfg, setting):
            setattr(build_tour, setting, getattr(cfg, setting))

    if '--only' not in sys.argv:
        make_captions.main()
    sys.argv = [sys.argv[0]] + sys.argv[2:]
    build_tour.main()


if __name__ == '__main__':
    main()
