"""Synthesize the chime notes (C major, C4 to C6) as bell-like tones. No third-party audio.
Run: python3 tools/make_notes.py
"""
import array, math, os, wave

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res", "raw")
SR = 44100
STEPS = [0, 2, 4, 5, 7, 9, 11]  # major scale, in semitones
# (partial ratio, amplitude, decay per second): a soft glockenspiel
PARTIALS = [(1.0, 1.0, 2.6), (2.0, 0.28, 4.5), (3.01, 0.22, 6.0), (4.17, 0.10, 8.0), (5.43, 0.07, 11.0)]


def note(midi, dur=1.5):
    f = 440.0 * 2 ** ((midi - 69) / 12)
    n = int(SR * dur)
    out = array.array("h")
    for i in range(n):
        t = i / SR
        attack = min(1.0, t / 0.004)
        release = min(1.0, (dur - t) / 0.08)
        s = sum(a * math.exp(-t * d) * math.sin(2 * math.pi * f * r * t) for r, a, d in PARTIALS)
        s += 0.35 * math.exp(-t * 60) * math.sin(2 * math.pi * f * 8.9 * t)  # strike
        out.append(int(max(-1, min(1, s * 0.46 * attack * release)) * 32767))
    return out


os.makedirs(OUT, exist_ok=True)
for degree in range(15):
    midi = 60 + 12 * (degree // 7) + STEPS[degree % 7]
    with wave.open(os.path.join(OUT, "note%02d.wav" % degree), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(note(midi).tobytes())
print("15 notes written")
