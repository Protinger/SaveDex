"""SaveDex background music, written for SaveDex and rendered from scratch with numpy.

"Escaparate" is a friendly house tune in D major: four-on-the-floor kick, off-beat hats, bouncy bass and electric
piano, with a soft, breathy synth humming the melody low in the mix. Nothing rings: no bells, no mallets.

Everything is written on a circle: notes, echoes and reverb that run past the last bar land on the first one, so the
loop has no seam. No samples, recordings or existing melodies are used.
"""

from __future__ import annotations

import numpy as np

SR = 48_000
_NAMES = {"C": 0, "D": 2, "E": 4, "F": 5, "G": 7, "A": 9, "B": 11}


def hz(name: str) -> float:
    """Frequency of a note such as F#4."""
    semitone = _NAMES[name[0]] + (1 if "#" in name else 0)
    return 440.0 * 2.0 ** ((semitone + 12 * (int(name[-1]) + 1) - 69) / 12.0)


def _time(seconds: float) -> np.ndarray:
    return np.arange(int(seconds * SR)) / SR


def _shape(length: int, attack: float, release: float) -> np.ndarray:
    """Raised-cosine edges, so no note starts or stops with a click."""
    env = np.ones(length)
    a, r = min(length, max(1, int(attack * SR))), min(length, max(1, int(release * SR)))
    env[:a] *= 0.5 - 0.5 * np.cos(np.pi * np.arange(a) / a)
    env[-r:] *= 0.5 + 0.5 * np.cos(np.pi * np.arange(1, r + 1) / r)
    return env


# ---- Instruments: each returns one mono note ----


def kick(level: float = 1.0) -> np.ndarray:
    t = _time(0.34)
    phase = 2 * np.pi * (47 * t + (118 - 47) * 0.028 * (1 - np.exp(-t / 0.028)))
    body = np.sin(phase) * np.exp(-t / 0.115)
    knock = np.sin(2 * np.pi * 190 * t) * np.exp(-t / 0.012) * 0.22
    return level * (body + knock) * _shape(len(t), 0.0015, 0.06)


def _noise(seconds: float, low: float, high: float, seed: int) -> np.ndarray:
    """Noise limited to a band, with soft edges to the band."""
    size = int(seconds * SR)
    spectrum = np.fft.rfft(np.random.default_rng(seed).standard_normal(size))
    f = np.fft.rfftfreq(size, 1 / SR)
    spectrum *= 1 / (1 + (low / np.maximum(f, 1)) ** 6) / (1 + (f / high) ** 6)
    out = np.fft.irfft(spectrum, size)
    return out / np.max(np.abs(out))


def hat(open_: bool, level: float, seed: int) -> np.ndarray:
    seconds = 0.20 if open_ else 0.055
    n = _noise(seconds, 6500, 12500, seed)
    return level * n * np.exp(-_time(seconds) / (0.055 if open_ else 0.014)) * _shape(len(n), 0.001, 0.01)


def shaker(level: float, seed: int) -> np.ndarray:
    n = _noise(0.07, 4200, 9500, seed)
    return level * n * _shape(len(n), 0.018, 0.045)


def snap(level: float, seed: int) -> np.ndarray:
    """Finger snap with a little clap behind it."""
    t = _time(0.16)
    air = _noise(0.16, 1300, 5200, seed)
    env = np.exp(-t / 0.028) + 0.5 * np.exp(-np.abs(t - 0.011) / 0.004)
    tone = np.sin(2 * np.pi * 1750 * t) * np.exp(-t / 0.009)
    return level * (0.75 * air * env + 0.35 * tone) * _shape(len(t), 0.001, 0.03)


def bass(freq: float, seconds: float, level: float) -> np.ndarray:
    t = _time(seconds)
    w = 2 * np.pi * freq * t
    bright = np.exp(-t / 0.09)
    # The second and third harmonics are what a console speaker can actually play.
    tone = np.sin(w) + (0.42 + 0.25 * bright) * np.sin(2 * w) + (0.12 + 0.22 * bright) * np.sin(3 * w)
    return level * np.tanh(1.1 * tone) * np.exp(-t / 0.55) * _shape(len(t), 0.004, 0.045)


def electric_piano(freq: float, seconds: float, level: float, bite: float = 1.0) -> np.ndarray:
    t = _time(seconds)
    w = 2 * np.pi * freq
    index = bite * (0.6 + 1.6 * np.exp(-t / 0.26)) * min(1.0, 460 / freq)
    body = np.sin(w * t + index * np.sin(w * t))
    tine = np.sin(w * t + 0.55 * np.exp(-t / 0.045) * np.sin(7 * w * t)) * np.exp(-t / 0.30)
    return level * (0.8 * body + 0.32 * tine) * np.exp(-t / 1.1) * _shape(len(t), 0.004, 0.09)


def pad(freq: float, seconds: float, level: float) -> np.ndarray:
    t = _time(seconds)
    out = np.zeros(len(t))
    for detune, weight in ((-0.0024, 1.0), (0.0, 0.8), (0.0027, 1.0)):
        f = freq * (1 + detune)
        for k in range(1, 9):
            out += weight * np.sin(2 * np.pi * f * k * t + k * detune * 900) / k * np.exp(-k * f / 2600)
    return level * out * 0.33 * _shape(len(t), 0.35, 0.5)


def hum(freq: float, seconds: float, level: float) -> np.ndarray:
    """Round, breathy lead: slow to start, hardly any overtones, a little vibrato once it settles."""
    t = _time(seconds)
    vibrato = 0.0035 * np.minimum(1, np.maximum(0, t - 0.18) / 0.25) * np.sin(2 * np.pi * 5.1 * t)
    w = 2 * np.pi * np.cumsum(freq * (1 + vibrato)) / SR
    out = np.sin(w) + 0.22 * np.sin(2 * w) + 0.10 * np.sin(3 * w)
    return level * out * (0.72 + 0.28 * np.exp(-t / 0.35)) * _shape(len(t), 0.032, 0.14)


def muted(freq: float, seconds: float, level: float) -> np.ndarray:
    """Palm-muted string: a dull little pluck for the moving parts."""
    t = _time(seconds)
    out = np.zeros(len(t))
    for k in range(1, 6):
        out += np.sin(2 * np.pi * freq * k * t) / k ** 1.5 * np.exp(-t * (7 + 9 * k))
    return level * out * _shape(len(t), 0.004, 0.05)


# ---- The circular mixer ----


class Loop:
    """Stereo buses of exactly [bars] bars."""

    def __init__(self, bpm: float, bars: int, swing: float) -> None:
        self.beat = 60.0 / bpm
        self.size = int(round(bars * 4 * self.beat * SR))
        self.swing = swing
        self.buses: dict[str, np.ndarray] = {}

    def at(self, bar: float, beat: float) -> int:
        """Sample of a position; the off sixteenths come a touch late."""
        sixteenth = round(beat * 4)
        late = self.swing * 0.25 if abs(beat * 4 - sixteenth) < 1e-6 and sixteenth % 2 else 0.0
        return int(round((bar * 4 + beat + late) * self.beat * SR))

    def add(self, bus: str, start: int, note: np.ndarray, pan: float = 0.0) -> None:
        mix = self.buses.setdefault(bus, np.zeros((2, self.size)))
        where = (start + np.arange(len(note))) % self.size
        angle = (pan + 1) * np.pi / 4
        mix[0][where] += note * np.cos(angle)
        mix[1][where] += note * np.sin(angle)

    def duck(self, bus: str, kicks: list[int], depth: float, seconds: float) -> None:
        """The pumping of house music: everything breathes with the kick."""
        gain = np.ones(self.size)
        t = np.arange(int(seconds * SR)) / (seconds * SR)
        dip = 1 - depth * (0.5 + 0.5 * np.cos(np.pi * t)) * np.minimum(1, np.arange(len(t)) / (0.004 * SR))
        for start in kicks:
            gain[(start + np.arange(len(t))) % self.size] *= dip
        self.buses[bus] *= gain


def _echo(x: np.ndarray, delay: int, feedback: float, repeats: int = 5) -> np.ndarray:
    """Ping-pong echo around the loop, each repeat a little darker."""
    out = np.zeros_like(x)
    f = np.fft.rfftfreq(x.shape[1], 1 / SR)
    spectrum = np.fft.rfft(x)
    for i in range(1, repeats + 1):
        dark = feedback ** i / (1 + (f / (5200 / i ** 0.5)) ** 2)
        step = np.fft.irfft(spectrum * dark, x.shape[1])
        out += np.roll(step if i % 2 else step[::-1], i * delay, axis=1)
    return out


def _reverb(x: np.ndarray, seconds: float, seed: int) -> np.ndarray:
    """Small bright room: decaying noise, convolved around the loop."""
    size = x.shape[1]
    f = np.fft.rfftfreq(size, 1 / SR)
    t = _time(seconds * 1.4)
    out = np.empty_like(x)
    tone = 1 / (1 + (260 / np.maximum(f, 1)) ** 4) / (1 + (f / 7500) ** 2)
    for channel in range(2):
        tail = np.random.default_rng(seed + channel).standard_normal(len(t)) * np.exp(-6.9 * t / seconds)
        tail *= np.minimum(1, t / 0.012)
        ir = np.zeros(size)
        ir[: len(t)] = tail / np.sqrt(np.sum(tail ** 2))
        out[channel] = np.fft.irfft(np.fft.rfft(x[channel]) * np.fft.rfft(np.roll(ir, int(0.014 * SR))) * tone, size)
    return out


def _master(loop: Loop, levels: dict[str, float], sends: dict[str, float], room: float, echo_beats: float) -> np.ndarray:
    dry = sum(loop.buses[name] * level for name, level in levels.items())
    wet = sum(loop.buses[name] * levels[name] * amount for name, amount in sends.items())
    echoes = _echo(wet, int(round(echo_beats * loop.beat * SR)), 0.38)
    mix = dry + 0.42 * echoes + 0.62 * _reverb(wet + 0.4 * echoes, room, 77)
    # A little presence for small speakers, nothing below 32 Hz, and a roll-off so the hats do not hiss.
    f = np.fft.rfftfreq(loop.size, 1 / SR)
    presence = 1 + 0.55 * (f / 1600) ** 2 / (1 + (f / 1600) ** 2)
    curve = presence / (1 + (32 / np.maximum(f, 0.1)) ** 4) / (1 + (f / 15_000) ** 6)
    mix = np.fft.irfft(np.fft.rfft(mix) * curve, loop.size)
    mix /= np.max(np.abs(mix))
    return np.tanh(1.15 * mix) / np.tanh(1.15)


# ---- The tune ----

CHORDS = {
    "D": ("D2", ["F#3", "A3", "C#4", "E4"]),
    "Bm": ("B1", ["F#3", "A3", "C#4", "D4"]),
    "Em": ("E2", ["G3", "B3", "D4", "F#4"]),
    "Asus": ("A1", ["G3", "B3", "D4", "E4"]),
    "A": ("A1", ["G3", "B3", "C#4", "E4"]),
    "F#m": ("F#2", ["E3", "A3", "C#4", "E4"]),
    "G": ("G1", ["F#3", "B3", "D4", "A4"]),
    "B7": ("B1", ["A3", "C#4", "D#4", "F#4"]),
    "D7": ("D2", ["F#3", "A3", "C4", "E4"]),
}

VERSE = ["D", "Bm", "Em", "Asus", "D", "F#m", "G", "A"]
LIFT = ["G", "A", "F#m", "B7", "Em", "Asus", "D", "D7"]
BREAK = ["G", "A", "F#m", "Bm", "Em", "F#m", "G", "Asus"]

# (bar, beat, note, length in beats, strength)
VERSE_TUNE = [
    (0, 0, "F#5", .5, .9), (0, .75, "A5", .5, .8), (0, 1.5, "B5", .75, 1), (0, 2.5, "A5", .5, .8), (0, 3.25, "F#5", .5, .75),
    (1, 0, "F#5", .75, .85), (1, 1, "D5", .5, .75), (1, 1.75, "C#5", .5, .75), (1, 2.5, "B4", 1, .8),
    (2, 0, "G5", .5, .9), (2, .75, "B5", .5, .8), (2, 1.5, "D6", .75, 1), (2, 2.5, "B5", .5, .8), (2, 3.25, "G5", .5, .75),
    (3, 0, "A5", .75, .9), (3, 1, "F#5", .5, .75), (3, 1.75, "E5", 1.2, .85), (3, 3.25, "D5", .25, .6), (3, 3.5, "E5", .5, .75),
    (4, 0, "F#5", .5, .9), (4, .75, "A5", .5, .8), (4, 1.5, "B5", .75, 1), (4, 2.5, "A5", .5, .8), (4, 3.25, "D6", .6, .9),
    (5, 0, "C#6", .75, .95), (5, 1, "A5", .5, .8), (5, 1.75, "F#5", .5, .75), (5, 2.5, "E5", 1, .8),
    (6, 0, "D5", .5, .75), (6, .75, "F#5", .5, .8), (6, 1.5, "G5", .75, .9), (6, 2.5, "A5", .5, .8), (6, 3.25, "B5", .5, .85),
    (7, 0, "A5", 1, .95), (7, 1.5, "E5", .5, .75), (7, 2, "C#5", .5, .75), (7, 2.5, "E5", 1.2, .8),
]
LIFT_TUNE = [
    (0, 0, "B5", 1.5, 1), (0, 1.75, "A5", .5, .8), (0, 2.5, "F#5", 1.2, .85),
    (1, 0, "E5", .5, .8), (1, .75, "A5", .5, .8), (1, 1.5, "C#6", 1.5, 1), (1, 3.25, "B5", .5, .8),
    (2, 0, "A5", 1.5, .95), (2, 1.75, "F#5", .5, .8), (2, 2.5, "C#5", 1.2, .8),
    (3, 0, "F#5", .5, .8), (3, .75, "A5", .5, .8), (3, 1.5, "B5", 1.5, 1), (3, 3.25, "A5", .5, .8),
    (4, 0, "G5", 1.5, .95), (4, 1.75, "F#5", .5, .8), (4, 2.5, "D5", 1.2, .8),
    (5, 0, "E5", .5, .8), (5, .75, "G5", .5, .8), (5, 1.5, "A5", 1.5, .95), (5, 3.25, "B5", .5, .85),
    (6, 0, "A5", .5, .9), (6, .75, "F#5", .5, .8), (6, 1.5, "D5", .75, .85), (6, 2.5, "E5", .5, .8), (6, 3.25, "F#5", .5, .85),
    (7, 0, "E5", 1.5, .9), (7, 2, "D5", .5, .75), (7, 2.75, "A4", .5, .7), (7, 3.25, "C5", .5, .75),
]
BREAK_TUNE = [
    (0, 0, "D6", 2.5, .8), (1, 0, "C#6", 1.5, .75), (1, 2, "E6", 1.5, .7), (2, 0, "A5", 2.5, .75),
    (3, 0, "F#5", 1.5, .7), (3, 2, "D6", 1.5, .7), (4, 0, "B5", 2.5, .8), (5, 0, "A5", 1.5, .75), (5, 2, "C#6", 1.5, .75),
    (6, 0, "D6", 1.5, .85), (6, 2, "B5", 1.5, .8), (7, 0, "A5", 1, .8), (7, 1.5, "B5", .5, .75), (7, 2, "D6", .5, .8),
    (7, 2.5, "E6", 1.2, .85),
]
STABS = [(0, .55, .9), (.75, .4, .7), (1.5, .8, .85), (2.75, .4, .7), (3.5, .45, .75)]
BASS_LINE = [(0, "root", .6, 1), (.75, "root", .3, .7), (1.5, "fifth", .45, .8), (2.5, "root", .4, .9), (3, "octave", .3, .75),
             (3.5, "fifth", .35, .75)]


def _bass_note(chord: str, which: str) -> float:
    root = hz(CHORDS[chord][0])
    while root < 48:
        root *= 2
    return root * {"root": 1.0, "fifth": 1.5, "octave": 2.0}[which]


def shop_song() -> np.ndarray:
    """32 bars at 118 BPM, about 65 seconds."""
    loop = Loop(118, 32, swing=0.16)
    beat = loop.beat
    form = VERSE + VERSE + LIFT + BREAK
    kicks = []

    for bar, chord in enumerate(form):
        part = bar // 8
        quiet = part == 3 and bar % 8 < 4
        _, notes = CHORDS[chord]

        for i, name in enumerate(notes):
            loop.add("pad", loop.at(bar, 0), pad(hz(name), 4 * beat + .4, .85 if quiet else (.5 if part >= 2 else .36)), -.6 + .4 * i)
        if quiet:
            for i, name in enumerate(notes):
                loop.add("keys", loop.at(bar, 0) + i * 700, electric_piano(hz(name), 3.4 * beat, 1.15, .8), -.3 + .2 * i)
        else:
            for b, length, strength in STABS:
                for i, name in enumerate(notes):
                    note = electric_piano(hz(name), length * beat + .12, strength, .8 + .3 * strength)
                    loop.add("keys", loop.at(bar, b), note, -.3 + .2 * i)

        if quiet:
            loop.add("bass", loop.at(bar, 0), bass(_bass_note(chord, "root"), 3.2 * beat, .95))
        else:
            for b, which, length, strength in BASS_LINE:
                loop.add("bass", loop.at(bar, b), bass(_bass_note(chord, which), length * beat, strength))

        # Muted strings keep the lift and the break moving.
        if part >= 2 and not quiet:
            ladder = [hz(name) for name in notes]
            order = [0, 2, 1, 3, 2, 1, 3, 2]
            for step in range(16):
                soft = .40 if step % 4 else .58
                loop.add("plucks", loop.at(bar, step / 4), muted(ladder[order[step % 8]], .32, soft), .45 if step % 2 else -.45)

        for b in range(4):
            if not quiet:
                kicks.append(loop.at(bar, b))
                loop.add("kick", kicks[-1], kick(1.0 if part < 3 else .8))
                loop.add("hats", loop.at(bar, b + .5), hat(True, .55 if part else .38, 10 + b), .12)
            if b % 2 and (part in (1, 2) or bar % 8 >= 4):
                loop.add("snap", loop.at(bar, b), snap(.8, 30 + bar % 3), -.08)
            for q in range(4):
                accent = 1.0 if q == 2 else .55
                loop.add("shaker", loop.at(bar, b + q / 4), shaker(accent * (.55 if quiet else .8), 50 + q), .35 if q % 2 else -.3)
            if part in (1, 2):
                loop.add("hats", loop.at(bar, b + .75), hat(False, .32, 20 + b), -.25)

    # The first eight bars are only the groove; then the tune is hummed, an octave below where it is written.
    for first, tune, strong in ((8, VERSE_TUNE, .85), (16, LIFT_TUNE, 1.0), (24, BREAK_TUNE, .9)):
        for index, (bar, b, name, length, strength) in enumerate(tune):
            pan = -.10 + .20 * (index % 2)
            loop.add("lead", loop.at(first + bar, b), hum(hz(name) / 2, max(.34, length * beat + .10), strength * strong), pan)

    for bus, depth in (("pad", .55), ("keys", .28), ("bass", .40)):
        loop.duck(bus, kicks, depth, 0.62 * beat)
    return _master(
        loop,
        {"kick": .52, "bass": .27, "keys": .17, "pad": .15, "lead": .13, "plucks": .13, "hats": .34,
         "shaker": .19, "snap": .36},
        {"keys": .35, "pad": .3, "lead": .5, "plucks": .3, "snap": .35, "hats": .1},
        room=1.3, echo_beats=.75,
    )


# ---- Effects ----


def finish_effect(left: np.ndarray, right: np.ndarray, room: float) -> tuple[np.ndarray, np.ndarray]:
    """Puts a dry effect in the same small room as the music, so it stops dead no more. The attack is untouched."""
    dry = np.stack([left, right])
    extra = int(room * SR)
    size = dry.shape[1] + extra
    f = np.fft.rfftfreq(2 * size, 1 / SR)
    t = np.arange(extra) / SR
    out = np.zeros((2, size))
    out[:, : dry.shape[1]] = dry
    for channel in range(2):
        tail = np.random.default_rng(900 + channel).standard_normal(extra) * np.exp(-5.5 * t / room)
        tail *= np.minimum(1, t / 0.006)
        tail /= np.sqrt(np.sum(tail ** 2))
        dark = 1 / (1 + (300 / np.maximum(f, 1)) ** 4) / (1 + (f / 4800) ** 2)
        wet = np.fft.irfft(np.fft.rfft(dry[channel], 2 * size) * np.fft.rfft(tail, 2 * size) * dark, 2 * size)[:size]
        out[channel] += 0.30 * wet
    out *= _shape(size, 1 / SR, min(0.05, room / 2))
    return out[0], out[1]
