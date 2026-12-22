"""Generate every Datload sound from the same few notes.

Nothing is recorded or borrowed: each sound is computed here, on one instrument (a soft bar, between a marimba
and a bell), around the note D of "Datload".
- added: the note falls from A to D, like a file that comes down and lands,
- finished: the same notes go up again, D then A, and end on a bright F sharp,
- popup: two light notes, barely louder than a breath,
- notice: two bells that call,
- error: two dull knocks, a tritone apart.

Run from the repository root:
    python -I scripts/branding/generate_sounds.py
"""

from __future__ import annotations

import wave
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[2]
OUTPUT = ROOT / "shared/resources/src/commonMain/resources/com/svdatcore/datload/resources/sounds"

RATE = 44_100
# some sound cards swallow the first milliseconds when they wake up
LEAD_IN = 0.015
FADE_OUT = 0.06

G_SHARP_4, D4, E5 = 415.30, 293.66, 659.26
D5, A5, B5 = 587.33, 880.00, 987.77
D6, E6, F_SHARP_6 = 1174.66, 1318.51, 1479.98

# ratio to the note, level, and how fast it dies compared to the note: a marimba bar with a little metal in it
BAR_PARTIALS = ((1.0, 1.0, 1.0), (2.0, 0.16, 1.6), (3.98, 0.22, 3.2), (9.1, 0.06, 7.0))


def times(duration: float) -> np.ndarray:
    return np.arange(int(duration * RATE)) / RATE


def bar(note: float, ring: float, attack: float = 0.003, brightness: float = 1.0) -> np.ndarray:
    """A struck bar. [ring] is the time it takes to fall by 60 dB."""
    t = times(ring)
    sound = np.zeros_like(t)
    for ratio, level, speed in BAR_PARTIALS:
        color = 1.0 if ratio == 1.0 else brightness
        # two strings slightly apart give some warmth
        pair = np.sin(2 * np.pi * note * ratio * t) + 0.5 * np.sin(2 * np.pi * note * ratio * 1.0025 * t)
        sound += color * level * pair * np.exp(-6.9 * speed * t / ring)
    return sound * np.minimum(t / attack, 1.0)


def fall(start: float, end: float, duration: float) -> np.ndarray:
    """The file that comes down: a pure tone that slides from one note to the other."""
    t = times(duration)
    note = end + (start - end) * np.exp(-5.0 * t / duration)
    phase = 2 * np.pi * np.cumsum(note) / RATE
    return np.sin(phase) * np.sin(np.pi * t / duration) ** 0.7


def landing(note: float, duration: float = 0.16) -> np.ndarray:
    """The weight of what lands, felt more than heard."""
    t = times(duration)
    phase = 2 * np.pi * np.cumsum(note * (1 + 0.8 * np.exp(-t / 0.012))) / RATE
    return np.sin(phase) * np.exp(-6.9 * t / duration) * np.minimum(t / 0.002, 1.0)


def mix(duration: float, *parts: tuple[float, float, np.ndarray]) -> np.ndarray:
    """Each part is its start in seconds, its level, and its sound."""
    track = np.zeros(int(duration * RATE))
    for start, level, sound in parts:
        first = int(start * RATE)
        end = min(first + len(sound), len(track))
        track[first:end] += level * sound[: end - first]
    return track


def with_room(dry: np.ndarray, amount: float) -> np.ndarray:
    """A small room, always the same one, so that all the sounds seem to come from the same place."""
    t = times(0.35)
    noise = np.random.default_rng(seed=4).standard_normal(len(t))
    softened = np.convolve(noise, np.hanning(24) / np.hanning(24).sum(), mode="same")
    echo = softened * np.exp(-6.9 * t / 0.35) * np.minimum(t / 0.012, 1.0)
    echo /= np.sqrt(np.sum(echo**2))
    size = len(dry) + len(echo) - 1
    wet = np.fft.irfft(np.fft.rfft(dry, size) * np.fft.rfft(echo, size), size)[: len(dry)]
    return dry + amount * wet


def finish(track: np.ndarray, peak_db: float) -> np.ndarray:
    fade = int(FADE_OUT * RATE)
    faded = track * np.concatenate([np.ones(len(track) - fade), np.cos(np.linspace(0, np.pi / 2, fade)) ** 2])
    level = 10 ** (peak_db / 20) / np.max(np.abs(faded))
    return np.concatenate([np.zeros(int(LEAD_IN * RATE)), faded * level])


def popup() -> np.ndarray:
    return finish(with_room(mix(
        0.42,
        (0.000, 0.7, bar(E5, 0.30, attack=0.014, brightness=0.35)),
        (0.060, 1.0, bar(A5, 0.36, attack=0.014, brightness=0.35)),
    ), 0.16), peak_db=-15)


def added() -> np.ndarray:
    return finish(with_room(mix(
        0.55,
        (0.000, 0.55, fall(A5, D5, 0.10)),
        (0.085, 1.0, bar(D5, 0.45, brightness=0.8)),
        (0.085, 0.7, landing(D4)),
    ), 0.14), peak_db=-11)


def finished() -> np.ndarray:
    return finish(with_room(mix(
        1.35,
        (0.000, 0.9, bar(D5, 0.60)),
        (0.000, 0.6, landing(D4)),
        (0.115, 0.9, bar(A5, 0.85)),
        (0.230, 0.35, bar(E6, 0.16)),
        (0.285, 0.85, bar(F_SHARP_6, 1.05, brightness=0.6)),
        (0.285, 0.35, bar(D5, 1.05, brightness=0.4)),
    ), 0.20), peak_db=-9)


def notice() -> np.ndarray:
    return finish(with_room(mix(
        0.95,
        (0.000, 0.85, bar(D6, 0.55, brightness=0.8)),
        (0.170, 1.0, bar(B5, 0.75, brightness=0.8)),
    ), 0.18), peak_db=-11)


def error() -> np.ndarray:
    return finish(with_room(mix(
        0.65,
        (0.000, 0.9, bar(D5, 0.20, brightness=0.3)),
        (0.000, 0.5, landing(D4)),
        (0.140, 1.0, bar(G_SHARP_4, 0.42, brightness=0.3)),
        (0.140, 0.8, landing(G_SHARP_4 / 2, 0.22)),
    ), 0.12), peak_db=-9)


def save(name: str, sound: np.ndarray) -> None:
    path = OUTPUT / f"{name}.wav"
    with wave.open(str(path), "wb") as file:
        file.setnchannels(1)
        file.setsampwidth(2)
        file.setframerate(RATE)
        file.writeframes((sound * 32767).round().astype("<i2").tobytes())
    print(f"{path.relative_to(ROOT)}: {len(sound) / RATE:.2f} s, {path.stat().st_size // 1024} KB")


def main() -> None:
    OUTPUT.mkdir(parents=True, exist_ok=True)
    for sound in (popup, added, finished, notice, error):
        save(sound.__name__, sound())


if __name__ == "__main__":
    main()
