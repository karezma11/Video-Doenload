# Keeps yt-dlp loaded, because starting Python and loading yt-dlp takes a phone seconds.
#
# Runs with the folder of yt-dlp as its argument, and a list of the arguments that requests are
# expected to have, to get ready for those. Says {"pid": ...} once it is ready. Then every
# line it reads is a request, {"args": [...], "url": "..."}, and gets one line as its answer,
# {"ok": ..., "out": "...", "err": "..."}, with what yt-dlp printed. SIGINT stops a request.
# It ends when the app does, since nobody holds the other end of its input then.
import json
import os
import signal
import sys

answers = sys.stdout
working = False


class Printed:
    """Collects what yt-dlp prints for one request."""

    encoding = 'utf-8'

    def __init__(self):
        self.parts = []

    def write(self, text):
        self.parts.append(text)
        return len(text)

    def flush(self):
        pass

    def isatty(self):
        return False

    def take(self):
        text = ''.join(self.parts)
        self.parts.clear()
        return text


def say(message):
    answers.write(json.dumps(message) + '\n')
    answers.flush()


def interrupt(*_):
    # A request can end just before its signal arrives. The next one shouldn't suffer.
    if working:
        raise KeyboardInterrupt


signal.signal(signal.SIGINT, interrupt)
out = sys.stdout = Printed()
err = sys.stderr = Printed()
sys.path.insert(0, sys.argv[1])

import yt_dlp
import yt_dlp.extractor.youtube  # noqa: F401 - otherwise the first request would wait for it

loaded = {}


def leave_out_captions():
    """Two thirds of the work on a YouTube video is listing its captions, which few requests ask for."""
    from yt_dlp.extractor.youtube import YoutubeIE
    original = YoutubeIE._extract_player_responses

    def responses(self, *args, **kwargs):
        found = original(self, *args, **kwargs)
        if not self.get_param('writesubtitles'):
            for response in found[0]:
                response.pop('captions', None)
        return found

    YoutubeIE._extract_player_responses = responses


try:
    leave_out_captions()
except (ImportError, AttributeError):
    pass  # A newer yt-dlp does this elsewhere. It is only slower.


def load(args):
    return yt_dlp.YoutubeDL(yt_dlp.parse_options(args).ydl_opts)


def get_ready(expected):
    """Does ahead of time what would make the first request slower than the ones after it."""
    try:
        for args in expected:
            # A cut-off link. yt-dlp goes through all its sites before it notices, but doesn't connect.
            load(args).download(['https://www.youtube.com/watch?v=short'])
    except BaseException:
        pass  # As it should be.
    try:
        for args in expected:
            loaded[tuple(args)] = load(args)
    except BaseException:
        pass  # The request itself will tell what is wrong.
    out.take()
    err.take()


def answer(args, url):
    """Does what the command line would do. The same arguments use the same downloader again."""
    key = tuple(args)
    # Taken out until it is done well, because it remembers failures.
    downloader = loaded.pop(key, None) or load(args)
    if downloader.download([url]) != 0:
        return False
    loaded[key] = downloader
    return True


get_ready(json.loads(sys.argv[2]))
say({'pid': os.getpid()})
for line in sys.stdin.buffer:
    request = json.loads(line)
    ok = False
    try:
        working = True
        ok = answer(request['args'], request['url'])
    except BaseException as e:
        if 'ERROR' not in ''.join(err.parts):
            err.write(f'ERROR: {type(e).__name__}: {e}')
    finally:
        working = False
    say({'ok': ok, 'out': out.take(), 'err': err.take()})
