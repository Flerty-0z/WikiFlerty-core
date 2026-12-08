import os
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
src = open(os.path.join(HERE, "make.py"), encoding="utf-8").read()
cut = src.index("\nfor i, f in enumerate((520, 570, 480)):")
scope = {"__name__": "props"}
TMP = tempfile.mkdtemp()
sys.argv = [sys.argv[0], TMP]
exec(compile(src[:cut], "make.py", "exec"), scope)
globals().update({k: v for k, v in scope.items() if not k.startswith("__")})
OUT_RAW = sys.argv[1] if len(sys.argv) > 1 and sys.argv[1] != TMP else os.path.join(HERE, "..", "..", "app", "src", "main", "res", "raw")


def pulsed(f, dur, rate, partials=FELT):
    n = int(SR * dur)
    x = np.arange(n) / SR
    ph = 2 * np.pi * np.cumsum(f * (1 + 0.04 * np.sin(2 * np.pi * 7 * x))) / SR
    s = sum(a * np.sin(m * ph) for m, a in partials)
    gate = (0.5 + 0.5 * np.sin(2 * np.pi * rate * x)) ** 3
    return smooth_end(s * gate * env(n, 0.01, dur / 3))


def arp(notes, step, partials=BELL, decay=0.12):
    return mix(*[(i * step, note(f, decay, partials), 0.9 - i * 0.08) for i, f in enumerate(notes)])


def clink(f, decay=0.09):
    return mix((0, note(f, decay, BELL), 1.0), (0.002, note(f * 1.51, decay * 0.7, PURE), 0.35))


SOUNDS = {
    "library_3": (mix((0, sweep(0.38, 300, 900, 260), 0.5), (0.04, tock(260, 0.03), 0.6), (0.3, tock(330, 0.02), 0.3)), mix((0, tock(220, 0.05), 1.0), (0.05, clink(1760, 0.06), 0.25))),
    "library_4": (mix((0, tock(1500, 0.012, 0.002), 0.8), (0.28, tock(1150, 0.012, 0.002), 0.8)), mix((0, tock(240, 0.04), 0.7), (0.06, note(659, 0.25, BELL), 0.7), (0.3, note(523, 0.3, BELL), 0.5))),
    "library_5": (rustle(0.32, 1200, 5200), mix((0, rustle(0.16, 900, 3000), 0.8), (0.05, tock(200, 0.035), 0.7))),
    "library_6": (mix((0, tock(2200, 0.01, 0.002), 0.7), (0.05, clink(2600, 0.04), 0.3)), mix((0, tock(260, 0.04), 0.9), (0.08, tock(1800, 0.01, 0.002), 0.6), (0.1, tone(120, 120, 0.15, 0.02, PURE), 0.15))),
    "zen_3": (arp([1568, 1976, 2349], 0.06, BELL, 0.08), mix((0, tock(420, 0.03), 1.0), (0.04, clink(2093, 0.1), 0.35))),
    "zen_4": (mix((0, rustle(0.25, 1500, 5000), 0.6), (0.05, tone(392, 392, 0.2, 0.004, ((1, 1.0), (2, 0.4), (3, 0.2)), 0.01), 0.7)), mix((0, tock(380, 0.035), 0.9), (0.03, tone(523, 523, 0.18, 0.004, ((1, 1.0), (2, 0.4), (3, 0.2)), 0.01), 0.45))),
    "zen_5": (arp([2637, 3136, 2794], 0.09, BELL, 0.18), mix((0, clink(2349, 0.25), 0.8), (0.12, clink(2793, 0.3), 0.5))),
    "zen_6": (sweep(0.4, 1800, 3800, 1600), mix((0, tock(180, 0.03, 0.003, 0.9), 1.0), (0.02, rustle(0.12, 2000, 5000), 0.3))),
    "comic_3": (mix((0, sweep(0.5, 400, 2600, 900), 0.8), (0.0, tone(200, 600, 0.12, 0.01, PURE, 0.4), 0.3)), mix((0, tock(160, 0.06, 0.004, 0.8), 1.0), (0.02, sweep(0.25, 2400, 600, 900), 0.45))),
    "comic_4": (mix((0, rustle(0.14, 600, 2600), 1.0), (0.12, rustle(0.1, 700, 2800), 0.7)), mix((0, rustle(0.18, 500, 2200), 0.9), (0.08, tock(300, 0.03), 0.5))),
    "comic_5": (tone(260, 820, 0.12, 0.005, FELT, 0.18), mix((0, tock(120, 0.08, 0.004, 0.7), 1.0), (0, sweep(0.22, 1600, 300, 800), 0.6))),
    "comic_6": (mix((0, tone(880, 880, 0.05, 0.004, PURE), 0.8), (0.1, tone(1320, 1320, 0.05, 0.004, PURE), 0.8)), mix((0, tone(1320, 660, 0.09, 0.004, PURE, 0.12), 0.8), (0.04, tock(300, 0.03), 0.5))),
    "news_3": (mix((0, tock(1900, 0.01, 0.002), 0.9), (0.09, tock(1700, 0.01, 0.002), 0.8), (0.17, tock(2000, 0.01, 0.002), 0.9)), mix((0, tock(1500, 0.012, 0.002), 0.6), (0.05, note(2637, 0.35, BELL), 0.6))),
    "news_4": (mix((0, sweep(0.35, 800, 3000, 1500), 0.6), (0.3, tone(440, 440, 0.06, 0.004, PURE), 0.3)), mix((0, tock(1400, 0.015, 0.002), 0.8), (0.05, tone(523, 523, 0.12, 0.01, FELT), 0.4))),
    "news_5": (tock(1800, 0.01, 0.002), mix(*[(k * 0.035, note(2349 if k % 2 == 0 else 2489, 0.03, BELL), 0.6) for k in range(10)])),
    "news_6": (mix((0, hiss(1500, 5000, 0.02, 0.002), 0.9), (0.06, hiss(1200, 4500, 0.025, 0.002), 0.7)), mix((0, clink(3136, 0.05), 0.6), (0.01, tock(400, 0.025), 0.6))),
    "sea_4": (tone(300, 700, 0.18, 0.02, PURE, 0.3), mix((0, tone(500, 260, 0.08, 0.01, PURE, 0.08), 0.9), (0.05, hiss(400, 1500, 0.06), 0.3))),
    "sea_5": (clink(2489, 0.08), mix((0, tock(500, 0.03), 0.8), (0.04, sweep(0.3, 300, 900, 300), 0.4))),
    "sea_6": (mix(*[(k * 0.05, tone(700 + k * 180, 1100 + k * 200, 0.03, 0.005, PURE, 0.04), 0.6) for k in range(3)]), tone(260, 160, 0.1, 0.01, PURE, 0.1)),
    "sea_7": (tone(400, 260, 0.09, 0.01, FELT, 0.1), mix((0, tone(900, 300, 0.03, 0.002, PURE, 0.03), 0.9), (0.02, tock(300, 0.02), 0.4))),
    "clay_3": (tone(700, 1050, 0.12, 0.02, FELT, 0.2), mix((0, tone(180, 140, 0.05, 0.01, PURE), 0.9), (0.03, hiss(300, 900, 0.04), 0.3))),
    "clay_4": (arp([1047, 1319, 1568, 2093], 0.06, BELL, 0.1), arp([2093, 1568, 1319], 0.07, BELL, 0.1)),
    "clay_5": (mix((0, tone(300, 200, 0.06, 0.01, PURE), 0.8), (0.02, hiss(300, 1200, 0.05), 0.4)), mix((0, tone(220, 160, 0.06, 0.01, PURE), 0.9), (0.1, note(2093, 0.12, BELL), 0.4))),
    "clay_6": (pulsed(140, 0.35, 22), tone(220, 560, 0.1, 0.005, FELT, 0.12)),
    "frost_4": (mix(*[(k * 0.045, clink(2600 + (k % 3) * 300, 0.05), 0.6) for k in range(7)]), mix((0, tock(500, 0.025), 0.9), (0.12, tock(460, 0.025), 0.8))),
    "frost_5": (mix((0, hiss(3000, 8000, 0.1), 0.5), (0.03, arp([2637, 3136, 3520], 0.05, BELL, 0.08), 0.6)), clink(1976, 0.12)),
    "frost_6": (mix((0, hiss(1200, 4500, 0.03, 0.002), 0.9), (0.05, hiss(1000, 4000, 0.03, 0.002), 0.6)), mix((0, tock(360, 0.03), 0.9), (0.05, note(2349, 0.15, BELL), 0.4))),
    "frost_7": (mix((0, tone(700, 760, 0.06, 0.01, PURE), 0.4), (0.02, tock(1200, 0.02), 0.6)), mix((0, clink(1568, 0.1), 0.7), (0.06, hiss(200, 900, 0.12), 0.3))),
}

out = os.path.abspath(OUT_RAW)
for key, (pick, place) in SOUNDS.items():
    for kind, sig in (("pick", pick), ("place", place)):
        name = f"prop_{key}_{kind}"
        save(name, sig, -27, 4200)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", os.path.join(TMP, name + ".wav"), "-c:a", "libvorbis", "-q:a", "4", "-ac", "1", os.path.join(out, name + ".ogg")], check=True)
print(len(SOUNDS) * 2, "sounds")
