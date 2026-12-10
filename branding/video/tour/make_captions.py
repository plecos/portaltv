"""Makes the tour's closed captions (SRT) and YouTube chapter list from the narration.

    python3 make_captions.py            # writes portal-tour.srt and chapters.txt here

narration/NN_name.txt holds each scene's narration, in order. If an audio file with the same name
(NN_name.mp3, .wav or .m4a) sits next to it, its real length is used; otherwise the length is
estimated at WPM words a minute. The video follows the same plan: TITLE seconds of title card,
then each scene's narration, with GAP seconds of picture between scenes.
"""
import glob
import os
import re
import subprocess

HERE = os.path.dirname(os.path.abspath(__file__))
NARRATION = os.path.join(HERE, 'narration')
TITLE = 3.5     # title card before the first words
GAP = 1.2       # picture with no narration between scenes
WPM = 150
MAX_CUE = 84    # two lines of 42 characters
LINE = 42
NAME = 'portal-tour'   # the SRT's name

# Words that are written for the voice but should read differently in the captions.
CAPTION_TEXT = {'getportaltv dot net': 'getportaltv.net'}

CHAPTERS = {
    '01_intro': 'Introduction', '02_home': 'The home screen', '03_apps': 'Arranging your apps',
    '04_backgrounds': 'Backgrounds', '05_videos': 'More videos, holidays and birthdays',
    '06_profiles': 'Profiles', '07_search': 'Search and AI', '08_reminders': 'Reminders',
    '09_weather': 'Weather', '10_radar': 'Radar and alerts', '11_kids': 'Kid profiles and parental controls',
    '12_saver': 'Screen saver', '13_extensions': 'Extensions', '14_setup': 'Getting started',
    '15_outro': 'Get Portal',
}


def audio_length(base):
    for ext in ('mp3', 'wav', 'm4a'):
        path = f'{base}.{ext}'
        if os.path.exists(path):
            out = subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration',
                                  '-of', 'csv=p=0', path], capture_output=True, text=True, check=True)
            return float(out.stdout), path
    return None, None


def cues(text):
    """Splits narration into caption-sized pieces at sentence and then clause boundaries."""
    out = []
    for sentence in re.split(r'(?<=[.!?])\s+', text.strip()):
        while len(sentence) > MAX_CUE:
            cut = max(sentence.rfind(p, 0, MAX_CUE) for p in (', ', ': ', '; '))
            cut = cut + 1 if cut > 20 else sentence.rfind(' ', 0, MAX_CUE)
            out.append(sentence[:cut].strip())
            sentence = sentence[cut:].strip()
        out.append(sentence)
    return out


def two_lines(cue):
    if len(cue) <= LINE:
        return cue
    mid = len(cue) // 2
    left, right = cue.rfind(' ', 0, mid + 1), cue.find(' ', mid)
    cut = left if right < 0 or (left >= 0 and mid - left <= right - mid) else right
    return cue[:cut] + '\n' + cue[cut + 1:]


def stamp(t, sep=','):
    ms = round(t * 1000)
    h, ms = divmod(ms, 3600000)
    m, ms = divmod(ms, 60000)
    s, ms = divmod(ms, 1000)
    return f'{h:02}:{m:02}:{s:02}{sep}{ms:03}'


def schedule():
    """Each scene's narration in order: (name, caption text, start, length, audio path or None)."""
    t, out = TITLE, []
    for path in sorted(glob.glob(os.path.join(NARRATION, '*.txt'))):
        name = os.path.basename(path)[:-4]
        text = open(path).read().strip()
        for spoken, shown in CAPTION_TEXT.items():
            text = text.replace(spoken, shown)
        length, audio = audio_length(path[:-4])
        if length is None:
            length = len(text.split()) / WPM * 60
        out.append((name, text, t, length, audio))
        t += length + GAP
    return out


def main():
    n, srt, chapters, plan = 1, [], ['0:00 ' + CHAPTERS['01_intro']], []
    for name, text, t, length, audio in schedule():
        real = audio is not None
        if name != '01_intro':
            m, s = divmod(int(t), 60)
            chapters.append(f'{m}:{s:02} {CHAPTERS.get(name, name)}')
        plan.append(f'{name:16} starts {t:7.2f} s  narration {length:6.2f} s  ({"audio" if real else "estimate"})')
        pieces = cues(text)
        chars = sum(len(p) for p in pieces)
        start = t
        for p in pieces:
            end = start + length * len(p) / chars
            srt.append(f'{n}\n{stamp(start)} --> {stamp(end - 0.05)}\n{two_lines(p)}\n')
            n, start = n + 1, end
        t += length + GAP
    open(os.path.join(HERE, f'{NAME}.srt'), 'w').write('\n'.join(srt))
    open(os.path.join(HERE, 'chapters.txt'), 'w').write('\n'.join(chapters) + '\n')
    open(os.path.join(HERE, 'timing.txt'), 'w').write('\n'.join(plan) + f'\nnarration ends at {t - GAP:.2f} s\n')
    print('\n'.join(plan))
    print(f'narration ends at {t - GAP:.1f} s; {n - 1} captions')


if __name__ == '__main__':
    main()
