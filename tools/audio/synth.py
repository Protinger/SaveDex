#!/usr/bin/env python3
"""Procedural audio synthesizer for SaveDex.

Generates 13 UI/feedback SFX and 2 seamless background music loops at 48 kHz
(the music is in music.py), encodes them to Ogg Vorbis (libvorbis)
via ffmpeg into app/src/main/res/raw/, and prints verified loudness, peak,
clipping, latency, loop-boundary, and size measurements.

All compositions and sound designs are original and released under GPLv3
alongside the rest of SaveDex.
"""

from __future__ import annotations

import array
import math
import os
import random
import re
import struct
import subprocess
import sys
import tempfile
import time
import wave
from pathlib import Path
from typing import Callable, Dict, List, Optional, Sequence, Tuple

import numpy as np

import music

SAMPLE_RATE = 48000
TWO_PI = 2.0 * math.pi
SEED = 20261219

REPO_ROOT = Path(__file__).resolve().parents[2]
RAW_DIR = REPO_ROOT / "app" / "src" / "main" / "res" / "raw"

MUSIC_TARGET_LUFS = -18.0
SFX_PEAK_DBFS = -6.0

# How long the room rings after each effect; the ones played in bursts stay short.
ROOM_SECONDS = {"sfx_focus": 0.05, "sfx_tap": 0.09, "sfx_success": 0.45, "sfx_sparkle": 0.45, "sfx_boot": 0.6}


def midi_to_hz(midi: float) -> float:
    return 440.0 * (2.0 ** ((midi - 69.0) / 12.0))


def db_to_lin(db: float) -> float:
    return 10.0 ** (db / 20.0)


def lin_to_db(lin: float) -> float:
    if lin <= 1e-12:
        return -120.0
    return 20.0 * math.log10(lin)


def clamp(v: float, lo: float = -1.0, hi: float = 1.0) -> float:
    if v < lo:
        return lo
    if v > hi:
        return hi
    return v


def soft_clip(x: float, knee: float = 0.72) -> float:
    ax = abs(x)
    if ax <= knee:
        return x
    excess = (ax - knee) / (1.0 - knee)
    shaped = knee + (1.0 - knee) * math.tanh(excess)
    return shaped if x >= 0.0 else -shaped


NOTE_OFFSETS = {
    "C": 0, "C#": 1, "Db": 1, "D": 2, "D#": 3, "Eb": 3,
    "E": 4, "F": 5, "F#": 6, "Gb": 6, "G": 7, "G#": 8,
    "Ab": 8, "A": 9, "A#": 10, "Bb": 10, "B": 11,
}


def n(name: str) -> int:
    m = re.fullmatch(r"([A-G][#b]?)(-?\d)", name)
    if not m:
        raise ValueError(f"Invalid note name: {name}")
    pitch, octave = m.group(1), int(m.group(2))
    return (octave + 1) * 12 + NOTE_OFFSETS[pitch]


# ---------------------------------------------------------------------------
# Circular stereo buffer helpers
# ---------------------------------------------------------------------------


class StereoBuffer:
    """Stereo float64 buffer supporting circular wrap-around writes."""

    __slots__ = ("length", "left", "right")

    def __init__(self, length: int) -> None:
        self.length = length
        self.left = array.array("d", [0.0]) * length
        self.right = array.array("d", [0.0]) * length

    def add_mono_wrapped(
        self, start: int, samples: Sequence[float], gain: float = 1.0, pan: float = 0.0
    ) -> None:
        """Mix mono samples at `start` wrapping modulo buffer length.

        pan in [-1.0 (left), +1.0 (right)] uses equal-power panning.
        """
        angle = (clamp(pan, -1.0, 1.0) + 1.0) * (math.pi * 0.25)
        gl = gain * math.cos(angle)
        gr = gain * math.sin(angle)
        length = self.length
        left = self.left
        right = self.right
        idx = start % length
        ns = len(samples)
        if idx + ns <= length:
            for k in range(ns):
                s = samples[k]
                left[idx + k] += s * gl
                right[idx + k] += s * gr
        else:
            first = length - idx
            for k in range(first):
                s = samples[k]
                left[idx + k] += s * gl
                right[idx + k] += s * gr
            rem = ns - first
            k = first
            while rem > 0:
                chunk = rem if rem < length else length
                for j in range(chunk):
                    s = samples[k + j]
                    left[j] += s * gl
                    right[j] += s * gr
                k += chunk
                rem -= chunk

    def add_stereo_wrapped(
        self,
        start: int,
        src_l: Sequence[float],
        src_r: Sequence[float],
        gain: float = 1.0,
    ) -> None:
        length = self.length
        left = self.left
        right = self.right
        ns = len(src_l)
        idx = start % length
        for k in range(ns):
            p = (idx + k) % length
            left[p] += src_l[k] * gain
            right[p] += src_r[k] * gain

    def apply_dc_blocker(self, cutoff_hz: float = 28.0) -> None:
        r = math.exp(-TWO_PI * cutoff_hz / SAMPLE_RATE)
        # Warm up on tail so loop boundary has zero step
        warm = min(self.length, int(0.5 * SAMPLE_RATE))
        for ch in (self.left, self.right):
            x_prev = 0.0
            y_prev = 0.0
            start = self.length - warm
            for i in range(start, self.length):
                x = ch[i]
                y = x - x_prev + r * y_prev
                x_prev = x
                y_prev = y
            for i in range(self.length):
                x = ch[i]
                y = x - x_prev + r * y_prev
                x_prev = x
                y_prev = y
                ch[i] = y

    def apply_fade_in_out(self, fade_in_s: float, fade_out_s: float) -> None:
        fi = min(self.length // 2, max(0, int(fade_in_s * SAMPLE_RATE)))
        fo = min(self.length // 2, max(0, int(fade_out_s * SAMPLE_RATE)))
        left = self.left
        right = self.right
        if fi > 0:
            for i in range(fi):
                g = 0.5 - 0.5 * math.cos(math.pi * i / fi)
                left[i] *= g
                right[i] *= g
        if fo > 0:
            start = self.length - fo
            for i in range(fo):
                g = 0.5 + 0.5 * math.cos(math.pi * i / fo)
                left[start + i] *= g
                right[start + i] *= g

    def peak(self) -> float:
        p = 0.0
        for v in self.left:
            av = abs(v)
            if av > p:
                p = av
        for v in self.right:
            av = abs(v)
            if av > p:
                p = av
        return p

    def scale(self, gain: float) -> None:
        left = self.left
        right = self.right
        for i in range(self.length):
            left[i] *= gain
            right[i] *= gain

    def soft_limit(self, knee: float = 0.72) -> None:
        left = self.left
        right = self.right
        for i in range(self.length):
            left[i] = soft_clip(left[i], knee)
            right[i] = soft_clip(right[i], knee)

    def trim_leading_silence(self, threshold_db: float = -60.0, lead_ms: float = 0.5) -> None:
        thresh = db_to_lin(threshold_db)
        first = 0
        for i in range(self.length):
            if abs(self.left[i]) >= thresh or abs(self.right[i]) >= thresh:
                first = i
                break
        lead = int(lead_ms * 0.001 * SAMPLE_RATE)
        cut = max(0, first - lead)
        if cut > 0:
            self.left = self.left[cut:]
            self.right = self.right[cut:]
            self.length = len(self.left)

    def write_wav(self, path: Path, stereo: bool = True) -> None:
        path.parent.mkdir(parents=True, exist_ok=True)
        with wave.open(str(path), "wb") as wf:
            wf.setnchannels(2 if stereo else 1)
            wf.setsampwidth(2)
            wf.setframerate(SAMPLE_RATE)
            left = self.left
            right = self.right
            length = self.length
            if stereo:
                pcm = array.array("h", [0]) * (length * 2)
                for i in range(length):
                    lv = int(round(clamp(left[i]) * 32767.0))
                    rv = int(round(clamp(right[i]) * 32767.0))
                    pcm[i * 2] = lv
                    pcm[i * 2 + 1] = rv
            else:
                pcm = array.array("h", [0]) * length
                for i in range(length):
                    mv = 0.5 * (left[i] + right[i])
                    pcm[i] = int(round(clamp(mv) * 32767.0))
            if sys.byteorder != "little":
                pcm.byteswap()
            wf.writeframes(pcm.tobytes())


# ---------------------------------------------------------------------------
# Instrument synthesis primitives
# ---------------------------------------------------------------------------


def _cosine_attack(t: float, atk: float) -> float:
    if atk <= 0.0 or t >= atk:
        return 1.0
    return 0.5 - 0.5 * math.cos(math.pi * t / atk)


def synth_marimba(
    freq: float, duration_s: float, vel: float = 1.0, brightness: float = 1.0, seed: int = 0
) -> array.array:
    """Warm rosewood marimba bar: fundamental + soft 4th/10th partials + mallet click."""
    ns = max(1, int(round(duration_s * SAMPLE_RATE)))
    out = array.array("f", [0.0]) * ns
    rng = random.Random(seed)
    w1 = TWO_PI * freq / SAMPLE_RATE
    # Classic rosewood tuning emphasizes 4x fundamental (and faint 9.5x upper partial)
    w2 = TWO_PI * freq * 3.98 / SAMPLE_RATE
    w3 = TWO_PI * freq * 2.0 / SAMPLE_RATE
    atk = 0.0022
    # Faster decay for higher pitches
    pitch_scale = max(0.55, min(1.5, 520.0 / max(120.0, freq)))
    tau1 = duration_s * 0.42 * pitch_scale
    tau2 = 0.022 * brightness
    tau3 = 0.095 * pitch_scale
    fade_out_n = max(1, min(ns // 3, int(0.014 * SAMPLE_RATE)))
    fade_start = ns - fade_out_n

    d1 = math.exp(-1.0 / max(1.0, tau1 * SAMPLE_RATE))
    d2 = math.exp(-1.0 / max(1.0, tau2 * SAMPLE_RATE))
    d3 = math.exp(-1.0 / max(1.0, tau3 * SAMPLE_RATE))
    e1 = 1.0
    e2 = 0.24 * brightness
    e3 = 0.11 * brightness
    noise_lp = 0.0
    mallet_tau = int(0.004 * SAMPLE_RATE)

    for i in range(ns):
        t = i / SAMPLE_RATE
        a = _cosine_attack(t, atk)
        s = (
            e1 * math.sin(w1 * i)
            + e2 * math.sin(w2 * i)
            + e3 * math.sin(w3 * i)
        )
        if i < mallet_tau * 3:
            raw = (rng.random() * 2.0 - 1.0)
            noise_lp = 0.55 * noise_lp + 0.45 * raw
            s += noise_lp * 0.12 * brightness * math.exp(-i / max(1.0, mallet_tau))
        env = a * vel
        if i >= fade_start:
            env *= 0.5 + 0.5 * math.cos(math.pi * (i - fade_start) / fade_out_n)
        out[i] = s * env
        e1 *= d1
        e2 *= d2
        e3 *= d3
    return out


def synth_glass(
    freq: float, duration_s: float, vel: float = 1.0, shimmer: float = 1.0
) -> array.array:
    """Rounded glass / celesta tone with delicate harmonic bloom."""
    ns = max(1, int(round(duration_s * SAMPLE_RATE)))
    out = array.array("f", [0.0]) * ns
    w1 = TWO_PI * freq / SAMPLE_RATE
    w2 = TWO_PI * (freq * 2.0018) / SAMPLE_RATE
    w3 = TWO_PI * (freq * 3.004) / SAMPLE_RATE
    w_chime = TWO_PI * (freq * 4.0) / SAMPLE_RATE
    atk = 0.003
    d1 = math.exp(-1.0 / max(1.0, duration_s * 0.36 * SAMPLE_RATE))
    d2 = math.exp(-1.0 / max(1.0, duration_s * 0.18 * SAMPLE_RATE))
    d3 = math.exp(-1.0 / max(1.0, 0.085 * SAMPLE_RATE))
    d4 = math.exp(-1.0 / max(1.0, 0.045 * SAMPLE_RATE))
    e1 = 0.78
    e2 = 0.24 * shimmer
    e3 = 0.10 * shimmer
    e4 = 0.05 * shimmer
    fade_out_n = max(1, min(ns // 3, int(0.02 * SAMPLE_RATE)))
    fade_start = ns - fade_out_n

    for i in range(ns):
        t = i / SAMPLE_RATE
        a = _cosine_attack(t, atk)
        s = (
            e1 * math.sin(w1 * i)
            + e2 * math.sin(w2 * i)
            + e3 * math.sin(w3 * i)
            + e4 * math.sin(w_chime * i)
        )
        env = a * vel
        if i >= fade_start:
            env *= 0.5 + 0.5 * math.cos(math.pi * (i - fade_start) / fade_out_n)
        out[i] = s * env
        e1 *= d1
        e2 *= d2
        e3 *= d3
        e4 *= d4
    return out


def synth_soft_bell(
    freq: float, duration_s: float, vel: float = 1.0, sparkle: float = 1.0
) -> array.array:
    """Gentle chime bell for Sparkle, Success, Boot, and B-section accents."""
    ns = max(1, int(round(duration_s * SAMPLE_RATE)))
    out = array.array("f", [0.0]) * ns
    w1 = TWO_PI * freq / SAMPLE_RATE
    w2 = TWO_PI * (freq * 2.0) / SAMPLE_RATE
    w3 = TWO_PI * (freq * 2.756) / SAMPLE_RATE
    w4 = TWO_PI * (freq * 4.02) / SAMPLE_RATE
    atk = 0.0025
    d1 = math.exp(-1.0 / max(1.0, duration_s * 0.42 * SAMPLE_RATE))
    d2 = math.exp(-1.0 / max(1.0, duration_s * 0.24 * SAMPLE_RATE))
    d3 = math.exp(-1.0 / max(1.0, duration_s * 0.14 * SAMPLE_RATE))
    d4 = math.exp(-1.0 / max(1.0, 0.055 * SAMPLE_RATE))
    e1 = 0.72
    e2 = 0.22
    e3 = 0.12 * sparkle
    e4 = 0.07 * sparkle
    fade_out_n = max(1, min(ns // 3, int(0.03 * SAMPLE_RATE)))
    fade_start = ns - fade_out_n

    for i in range(ns):
        t = i / SAMPLE_RATE
        a = _cosine_attack(t, atk)
        s = (
            e1 * math.sin(w1 * i)
            + e2 * math.sin(w2 * i)
            + e3 * math.sin(w3 * i)
            + e4 * math.sin(w4 * i)
        )
        env = a * vel
        if i >= fade_start:
            env *= 0.5 + 0.5 * math.cos(math.pi * (i - fade_start) / fade_out_n)
        out[i] = s * env
        e1 *= d1
        e2 *= d2
        e3 *= d3
        e4 *= d4
    return out


def synth_pad_voice(
    freq: float,
    duration_s: float,
    vel: float = 1.0,
    atk_s: float = 0.55,
    rel_s: float = 0.95,
    detune_cents: float = 4.0,
) -> array.array:
    """Airy warm pad voice: gentle detuned sine/2nd/3rd blend with breathing swell."""
    total_s = duration_s + rel_s
    ns = max(1, int(round(total_s * SAMPLE_RATE)))
    out = array.array("f", [0.0]) * ns
    ratio = 2.0 ** (detune_cents / 1200.0)
    wa = TWO_PI * (freq / ratio) / SAMPLE_RATE
    wb = TWO_PI * (freq * ratio) / SAMPLE_RATE
    w2 = TWO_PI * freq * 2.0 / SAMPLE_RATE
    w3 = TWO_PI * freq * 3.0 / SAMPLE_RATE
    lfo_w = TWO_PI * 0.28 / SAMPLE_RATE
    atk_n = max(1, int(atk_s * SAMPLE_RATE))
    rel_n = max(1, int(rel_s * SAMPLE_RATE))
    rel_start = max(atk_n, ns - rel_n)

    for i in range(ns):
        if i < atk_n:
            env = 0.5 - 0.5 * math.cos(math.pi * i / atk_n)
        elif i >= rel_start:
            env = 0.5 + 0.5 * math.cos(math.pi * (i - rel_start) / max(1, ns - rel_start))
        else:
            env = 1.0
        breath = 0.90 + 0.10 * math.sin(lfo_w * i)
        s = (
            0.44 * math.sin(wa * i)
            + 0.44 * math.sin(wb * i)
            + 0.10 * math.sin(w2 * i)
            + 0.025 * math.sin(w3 * i)
        )
        out[i] = s * env * breath * vel
    return out


# ---------------------------------------------------------------------------
# 13 Original Sound Effects (shared D major pentatonic palette)
# ---------------------------------------------------------------------------


def build_sfx_focus() -> StereoBuffer:
    """Whisper-quiet (<40 ms feel) wood/glass tick on A5."""
    dur = 0.036
    buf = StereoBuffer(int(dur * SAMPLE_RATE))
    tone = synth_marimba(midi_to_hz(n("A5")), 0.036, vel=0.75, brightness=0.45, seed=101)
    shimmer = synth_glass(midi_to_hz(n("D6")), 0.028, vel=0.18, shimmer=0.3)
    buf.add_mono_wrapped(0, tone, gain=1.0, pan=0.0)
    buf.add_mono_wrapped(0, shimmer, gain=0.5, pan=0.0)
    buf.apply_fade_in_out(0.0018, 0.010)
    buf.trim_leading_silence(-62.0, 0.4)
    return buf


def build_sfx_tap() -> StereoBuffer:
    """Soft, round tactile marimba pop on F#5."""
    dur = 0.088
    buf = StereoBuffer(int(dur * SAMPLE_RATE))
    bar = synth_marimba(midi_to_hz(n("F#5")), 0.088, vel=0.92, brightness=0.62, seed=102)
    body = synth_glass(midi_to_hz(n("D5")), 0.072, vel=0.22, shimmer=0.25)
    buf.add_mono_wrapped(0, bar, gain=1.0, pan=0.0)
    buf.add_mono_wrapped(0, body, gain=0.45, pan=0.0)
    buf.apply_fade_in_out(0.0015, 0.016)
    buf.trim_leading_silence(-60.0, 0.5)
    return buf


def build_sfx_confirm() -> StereoBuffer:
    """Bright rising two-note dyad: D5 -> A5."""
    dur = 0.25
    buf = StereoBuffer(int(dur * SAMPLE_RATE))
    n1 = synth_marimba(midi_to_hz(n("D5")), 0.16, vel=0.85, brightness=0.8, seed=103)
    n1g = synth_glass(midi_to_hz(n("D5")), 0.18, vel=0.35, shimmer=0.7)
    n2 = synth_marimba(midi_to_hz(n("A5")), 0.18, vel=1.0, brightness=0.95, seed=104)
    n2g = synth_glass(midi_to_hz(n("A5")), 0.19, vel=0.48, shimmer=0.9)
    buf.add_mono_wrapped(0, n1, gain=0.95, pan=-0.16)
    buf.add_mono_wrapped(0, n1g, gain=0.55, pan=-0.18)
    s2 = int(0.062 * SAMPLE_RATE)
    buf.add_mono_wrapped(s2, n2, gain=1.0, pan=0.16)
    buf.add_mono_wrapped(s2, n2g, gain=0.65, pan=0.20)
    buf.apply_fade_in_out(0.0015, 0.032)
    buf.trim_leading_silence(-60.0, 0.5)
    return buf


def build_sfx_back() -> StereoBuffer:
    """Warm gentle falling two-note marimba: F#5 -> D5."""
    dur = 0.21
    buf = StereoBuffer(int(dur * SAMPLE_RATE))
    n1 = synth_marimba(midi_to_hz(n("F#5")), 0.14, vel=0.82, brightness=0.65, seed=105)
    n2 = synth_marimba(midi_to_hz(n("D5")), 0.15, vel=0.88, brightness=0.52, seed=106)
    buf.add_mono_wrapped(0, n1, gain=0.95, pan=0.10)
    buf.add_mono_wrapped(int(0.056 * SAMPLE_RATE), n2, gain=1.0, pan=-0.10)
    buf.apply_fade_in_out(0.0018, 0.030)
    buf.trim_leading_silence(-60.0, 0.5)
    return buf


def build_sfx_error() -> StereoBuffer:
    """Low, gentle, muted two-pulse warning in D pentatonic (never harsh)."""
    dur = 0.29
    buf = StereoBuffer(int(dur * SAMPLE_RATE))

    def muted_tone(freq: float, length_s: float, glide: float) -> array.array:
        ns = int(length_s * SAMPLE_RATE)
        out = array.array("f", [0.0]) * ns
        phase = 0.0
        for i in range(ns):
            t = i / SAMPLE_RATE
            f = freq * (1.0 - glide * (t / length_s))
            phase += TWO_PI * f / SAMPLE_RATE
            atk = _cosine_attack(t, 0.006)
            dec = math.exp(-t / (length_s * 0.44))
            val = 0.82 * math.sin(phase) + 0.18 * math.sin(phase * 2.0)
            out[i] = val * atk * dec
        return out

    t1 = muted_tone(midi_to_hz(n("E3")), 0.135, 0.025)
    t1h = muted_tone(midi_to_hz(n("B3")), 0.115, 0.02)
    t2 = muted_tone(midi_to_hz(n("D3")), 0.185, 0.035)
    t2h = muted_tone(midi_to_hz(n("A3")), 0.15, 0.03)
    buf.add_mono_wrapped(0, t1, gain=0.85, pan=0.0)
    buf.add_mono_wrapped(0, t1h, gain=0.35, pan=0.0)
    s2 = int(0.098 * SAMPLE_RATE)
    buf.add_mono_wrapped(s2, t2, gain=1.0, pan=0.0)
    buf.add_mono_wrapped(s2, t2h, gain=0.28, pan=0.0)
    buf.apply_fade_in_out(0.002, 0.042)
    buf.trim_leading_silence(-60.0, 0.5)
    return buf


def build_sfx_pickup() -> StereoBuffer:
    """Matched pair (1/2): buoyant upward pluck lifting into F#5."""
    dur = 0.145
    buf = StereoBuffer(int(dur * SAMPLE_RATE))
    ns = int(dur * SAMPLE_RATE)
    out = array.array("f", [0.0]) * ns
    f0 = midi_to_hz(n("D5"))
    f1 = midi_to_hz(n("F#5"))
    phase = 0.0
    for i in range(ns):
        t = i / SAMPLE_RATE
        u = min(1.0, t / 0.048)
        f = f0 + (f1 - f0) * (1.0 - (1.0 - u) ** 2.2)
        phase += TWO_PI * f / SAMPLE_RATE
        atk = _cosine_attack(t, 0.002)
        env = atk * math.exp(-t / 0.060)
        out[i] = (0.76 * math.sin(phase) + 0.22 * math.sin(phase * 2.0) * math.exp(-t / 0.03)) * env
    top = synth_glass(midi_to_hz(n("A5")), 0.11, vel=0.35, shimmer=0.85)
    buf.add_mono_wrapped(0, out, gain=1.0, pan=0.0)
    buf.add_mono_wrapped(int(0.028 * SAMPLE_RATE), top, gain=0.65, pan=0.0)
    buf.apply_fade_in_out(0.0015, 0.024)
    buf.trim_leading_silence(-60.0, 0.5)
    return buf


def build_sfx_drop() -> StereoBuffer:
    """Matched pair (2/2): soft settling downward cushion onto D5/D4."""
    dur = 0.165
    buf = StereoBuffer(int(dur * SAMPLE_RATE))
    ns = int(dur * SAMPLE_RATE)
    out = array.array("f", [0.0]) * ns
    f0 = midi_to_hz(n("F#5"))
    f1 = midi_to_hz(n("D5"))
    phase = 0.0
    for i in range(ns):
        t = i / SAMPLE_RATE
        u = min(1.0, t / 0.052)
        f = f0 + (f1 - f0) * (1.0 - (1.0 - u) ** 2.0)
        phase += TWO_PI * f / SAMPLE_RATE
        atk = _cosine_attack(t, 0.0022)
        env = atk * math.exp(-t / 0.065)
        out[i] = (0.80 * math.sin(phase) + 0.18 * math.sin(phase * 2.0) * math.exp(-t / 0.028)) * env
    cushion = synth_marimba(midi_to_hz(n("D4")), 0.135, vel=0.52, brightness=0.45, seed=107)
    buf.add_mono_wrapped(0, out, gain=0.95, pan=0.0)
    buf.add_mono_wrapped(int(0.018 * SAMPLE_RATE), cushion, gain=0.75, pan=0.0)
    buf.apply_fade_in_out(0.0015, 0.028)
    buf.trim_leading_silence(-60.0, 0.5)
    return buf


def build_sfx_open() -> StereoBuffer:
    """Airy expanding 3-note triad bloom: D5 -> F#5 -> A5."""
    dur = 0.28
    buf = StereoBuffer(int(dur * SAMPLE_RATE))
    notes = [("D5", 0.0, 0.72, -0.25), ("F#5", 0.036, 0.84, 0.0), ("A5", 0.072, 0.96, 0.25)]
    for idx, (nm, t0, vel, pan) in enumerate(notes):
        hz = midi_to_hz(n(nm))
        g = synth_glass(hz, 0.20, vel=vel, shimmer=0.85)
        m = synth_marimba(hz, 0.16, vel=vel * 0.65, brightness=0.75, seed=110 + idx)
        buf.add_mono_wrapped(int(t0 * SAMPLE_RATE), g, gain=0.72, pan=pan)
        buf.add_mono_wrapped(int(t0 * SAMPLE_RATE), m, gain=0.52, pan=pan)
    buf.apply_fade_in_out(0.002, 0.042)
    buf.trim_leading_silence(-60.0, 0.5)
    return buf


def build_sfx_close() -> StereoBuffer:
    """Gentle tucking descent: A5 -> F#5 -> D5."""
    dur = 0.24
    buf = StereoBuffer(int(dur * SAMPLE_RATE))
    notes = [("A5", 0.0, 0.72, 0.22), ("F#5", 0.034, 0.80, 0.0), ("D5", 0.068, 0.92, -0.22)]
    for idx, (nm, t0, vel, pan) in enumerate(notes):
        hz = midi_to_hz(n(nm))
        m = synth_marimba(hz, 0.16, vel=vel, brightness=0.58, seed=120 + idx)
        g = synth_glass(hz, 0.15, vel=vel * 0.32, shimmer=0.45)
        buf.add_mono_wrapped(int(t0 * SAMPLE_RATE), m, gain=0.82, pan=pan)
        buf.add_mono_wrapped(int(t0 * SAMPLE_RATE), g, gain=0.42, pan=pan)
    buf.apply_fade_in_out(0.002, 0.038)
    buf.trim_leading_silence(-60.0, 0.5)
    return buf


def build_sfx_success() -> StereoBuffer:
    """Joyful 4-note D major pentatonic flourish: D5 -> F#5 -> A5 -> D6."""
    dur = 0.68
    buf = StereoBuffer(int(dur * SAMPLE_RATE))
    steps = [
        ("D5", 0.000, 0.28, 0.78, -0.28),
        ("F#5", 0.072, 0.30, 0.86, -0.08),
        ("A5", 0.144, 0.34, 0.92, 0.12),
        ("D6", 0.218, 0.45, 1.00, 0.28),
    ]
    for idx, (nm, t0, d, vel, pan) in enumerate(steps):
        hz = midi_to_hz(n(nm))
        s = int(t0 * SAMPLE_RATE)
        buf.add_mono_wrapped(s, synth_marimba(hz, d, vel=vel * 0.85, brightness=0.85, seed=130 + idx), 0.78, pan)
        buf.add_mono_wrapped(s, synth_soft_bell(hz, d + 0.05, vel=vel * 0.52, sparkle=0.85), 0.62, pan)
    # Warm gentle chord bloom under the top note
    chord_start = int(0.218 * SAMPLE_RATE)
    for nm, pan in (("D4", -0.2), ("F#4", 0.0), ("A4", 0.2)):
        buf.add_mono_wrapped(
            chord_start,
            synth_glass(midi_to_hz(n(nm)), 0.42, vel=0.30, shimmer=0.55),
            0.55,
            pan,
        )
    buf.apply_fade_in_out(0.002, 0.085)
    buf.trim_leading_silence(-60.0, 0.5)
    return buf


def build_sfx_page() -> StereoBuffer:
    """Light tactile paper/glass swipe + crisp E5->A5 flick."""
    dur = 0.145
    buf = StereoBuffer(int(dur * SAMPLE_RATE))
    rng = random.Random(140)
    swish_n = int(0.075 * SAMPLE_RATE)
    swish = array.array("f", [0.0]) * swish_n
    prev = 0.0
    lp = 0.0
    for i in range(swish_n):
        x = rng.random() * 2.0 - 1.0
        hp = x - 0.76 * prev
        prev = x
        # Sweeping gentleness
        u = i / swish_n
        c = 0.18 + 0.34 * u
        lp = (1.0 - c) * lp + c * hp
        env = math.sin(math.pi * u) ** 1.6
        swish[i] = lp * env * 0.55
    buf.add_mono_wrapped(0, swish, gain=0.9, pan=0.0)
    buf.add_mono_wrapped(0, synth_glass(midi_to_hz(n("E5")), 0.09, vel=0.38, shimmer=0.65), 0.72, -0.15)
    buf.add_mono_wrapped(int(0.032 * SAMPLE_RATE), synth_glass(midi_to_hz(n("A5")), 0.10, vel=0.46, shimmer=0.75), 0.75, 0.15)
    buf.apply_fade_in_out(0.002, 0.025)
    buf.trim_leading_silence(-60.0, 0.5)
    return buf


def build_sfx_sparkle() -> StereoBuffer:
    """Crystalline shimmering D major pentatonic cascade for shinies."""
    dur = 0.76
    buf = StereoBuffer(int(dur * SAMPLE_RATE))
    twinkles = [
        ("A5", 0.000, 0.42, 0.62, -0.45),
        ("D6", 0.048, 0.45, 0.76, 0.38),
        ("F#6", 0.094, 0.48, 0.85, -0.22),
        ("E6", 0.138, 0.40, 0.64, 0.52),
        ("A6", 0.184, 0.52, 0.92, -0.05),
        ("D7", 0.242, 0.48, 0.55, 0.28),
        ("F#6", 0.305, 0.42, 0.42, -0.35),
    ]
    for nm, t0, d, vel, pan in twinkles:
        hz = midi_to_hz(n(nm))
        s = int(t0 * SAMPLE_RATE)
        buf.add_mono_wrapped(s, synth_soft_bell(hz, d, vel=vel, sparkle=1.15), 0.78, pan)
        buf.add_mono_wrapped(s, synth_glass(hz * 0.5, d * 0.75, vel=vel * 0.22, shimmer=0.9), 0.42, -pan * 0.6)
    buf.apply_fade_in_out(0.0018, 0.11)
    buf.trim_leading_silence(-60.0, 0.5)
    return buf


def build_sfx_boot() -> StereoBuffer:
    """Warm ~2.05 s original opening Dmaj9 chord bloom."""
    dur = 2.08
    buf = StereoBuffer(int(dur * SAMPLE_RATE))
    # Lush warm bed chord (D3, A3, F#4, C#5)
    pad_defs = [
        ("D3", 0.42, -0.18, 0.12, -3.5),
        ("A3", 0.34, 0.18, 0.14, 3.5),
        ("F#4", 0.26, -0.35, 0.22, -4.0),
        ("E4", 0.22, 0.35, 0.28, 4.0),
        ("A4", 0.20, 0.0, 0.34, 2.5),
    ]
    for nm, vel, pan, atk, det in pad_defs:
        p = synth_pad_voice(midi_to_hz(n(nm)), 1.32, vel=vel, atk_s=atk, rel_s=0.74, detune_cents=det)
        buf.add_mono_wrapped(0, p, gain=0.62, pan=pan)

    # Gentle rolled marimba/bell welcome arpeggio
    arp = [
        ("D4", 0.015, 0.90, 0.68, -0.38),
        ("A4", 0.095, 0.95, 0.72, -0.22),
        ("D5", 0.175, 1.05, 0.78, -0.05),
        ("F#5", 0.255, 1.15, 0.86, 0.14),
        ("E5", 0.355, 1.10, 0.68, 0.30),
        ("A5", 0.445, 1.30, 0.80, 0.18),
        ("D6", 0.560, 1.40, 0.62, -0.10),
    ]
    for idx, (nm, t0, d, vel, pan) in enumerate(arp):
        hz = midi_to_hz(n(nm))
        s = int(t0 * SAMPLE_RATE)
        buf.add_mono_wrapped(s, synth_marimba(hz, d * 0.65, vel=vel * 0.7, brightness=0.72, seed=160 + idx), 0.55, pan)
        buf.add_mono_wrapped(s, synth_soft_bell(hz, d, vel=vel * 0.50, sparkle=0.85), 0.48, -pan * 0.5)

    # Subtle gentle tail reverb (non-wrapped single shot with plenty of fade)
    buf.apply_dc_blocker(28.0)
    buf.apply_fade_in_out(0.004, 0.32)
    buf.trim_leading_silence(-60.0, 0.8)
    return buf


SFX_SPECS: List[Tuple[str, Callable[[], StereoBuffer], float, bool]] = [
    # (res_name, builder, target_peak_dbfs, stereo)
    ("sfx_focus", build_sfx_focus, -12.0, False),
    ("sfx_tap", build_sfx_tap, -7.0, False),
    ("sfx_confirm", build_sfx_confirm, SFX_PEAK_DBFS, True),
    ("sfx_back", build_sfx_back, SFX_PEAK_DBFS, False),
    ("sfx_error", build_sfx_error, SFX_PEAK_DBFS, False),
    ("sfx_pickup", build_sfx_pickup, SFX_PEAK_DBFS, False),
    ("sfx_drop", build_sfx_drop, SFX_PEAK_DBFS, False),
    ("sfx_open", build_sfx_open, SFX_PEAK_DBFS, True),
    ("sfx_close", build_sfx_close, SFX_PEAK_DBFS, True),
    ("sfx_success", build_sfx_success, SFX_PEAK_DBFS, True),
    ("sfx_page", build_sfx_page, SFX_PEAK_DBFS, False),
    ("sfx_sparkle", build_sfx_sparkle, SFX_PEAK_DBFS, True),
    ("sfx_boot", build_sfx_boot, SFX_PEAK_DBFS, True),
]


def finished(buf: StereoBuffer, room_s: float) -> StereoBuffer:
    """Adds the short room the music lives in."""
    left, right = music.finish_effect(np.array(buf.left), np.array(buf.right), room_s)
    return from_numpy(left, right)


def from_numpy(left: np.ndarray, right: np.ndarray) -> StereoBuffer:
    buf = StereoBuffer(len(left))
    buf.left = array.array(buf.left.typecode, left.tolist())
    buf.right = array.array(buf.right.typecode, right.tolist())
    return buf


# ---------------------------------------------------------------------------
# ffmpeg encoding, loudness targeting, and verification measurements
# ---------------------------------------------------------------------------


def run_ffmpeg(args: List[str]) -> subprocess.CompletedProcess:
    cmd = ["ffmpeg", "-y", "-hide_banner"] + args
    return subprocess.run(cmd, capture_output=True, text=True, check=True)


def measure_ebur128(path: Path) -> Tuple[float, float]:
    """Return (integrated_lufs, true_peak_dbfs) via ffmpeg ebur128."""
    proc = subprocess.run(
        ["ffmpeg", "-hide_banner", "-nostats", "-i", str(path), "-af", "ebur128=peak=true", "-f", "null", "-"],
        capture_output=True,
        text=True,
        check=True,
    )
    txt = proc.stderr
    m_i = re.findall(r"I:\s*(-?\d+(?:\.\d+)?)\s*LUFS", txt)
    m_p = re.findall(r"Peak:\s*(-?\d+(?:\.\d+)?)\s*dBFS", txt)
    lufs = float(m_i[-1]) if m_i else -120.0
    tp = float(m_p[-1]) if m_p else 0.0
    return lufs, tp


def decode_ogg_to_float_stereo(path: Path) -> Tuple[array.array, array.array, int]:
    """Decode any audio file via ffmpeg into float32 stereo arrays (L, R, sample_rate)."""
    proc = subprocess.run(
        [
            "ffmpeg", "-hide_banner", "-loglevel", "error",
            "-i", str(path),
            "-f", "f32le", "-acodec", "pcm_f32le", "-ar", str(SAMPLE_RATE), "-ac", "2", "-",
        ],
        capture_output=True,
        check=True,
    )
    raw = array.array("f")
    raw.frombytes(proc.stdout)
    if sys.byteorder != "little":
        raw.byteswap()
    n_frames = len(raw) // 2
    left = raw[0::2]
    right = raw[1::2]
    return left, right, n_frames


def check_audio_stats(path: Path, is_music: bool) -> Dict[str, object]:
    left, right, n_frames = decode_ogg_to_float_stereo(path)
    duration_s = n_frames / SAMPLE_RATE
    lufs, tp = measure_ebur128(path)
    peak = 0.0
    sum_sq = 0.0
    clips = 0
    for ch in (left, right):
        for s in ch:
            asv = abs(s)
            if asv > peak:
                peak = asv
            if asv >= 0.9999:
                clips += 1
            sum_sq += s * s
    rms = math.sqrt(sum_sq / max(1, n_frames * 2))

    # Latency (first sample >= -48 dBFS)
    thresh = db_to_lin(-48.0)
    onset_idx = n_frames
    for i in range(n_frames):
        if abs(left[i]) >= thresh or abs(right[i]) >= thresh:
            onset_idx = i
            break
    latency_ms = onset_idx * 1000.0 / SAMPLE_RATE

    info: Dict[str, object] = {
        "file": path.name,
        "bytes": path.stat().st_size,
        "duration_s": duration_s,
        "lufs": lufs,
        "true_peak_dbfs": tp,
        "sample_peak_dbfs": lin_to_db(peak),
        "rms_dbfs": lin_to_db(rms),
        "clips": clips,
        "latency_ms": latency_ms,
    }

    if is_music and n_frames > 100:
        # Loop boundary jump vs typical adjacent sample step
        jump_l = abs(left[0] - left[-1])
        jump_r = abs(right[0] - right[-1])
        jump_max = max(jump_l, jump_r)
        # Compute p95 / max adjacent delta across track (stride 1 on edges, 4 overall for speed)
        deltas = []
        max_delta = 0.0
        for i in range(1, n_frames, 4):
            d = max(abs(left[i] - left[i - 1]), abs(right[i] - right[i - 1]))
            if d > max_delta:
                max_delta = d
            if i % 64 == 1:
                deltas.append(d)
        deltas.sort()
        p50 = deltas[len(deltas) // 2] if deltas else 0.0
        p95 = deltas[int(len(deltas) * 0.95)] if deltas else 0.0
        win = int(0.05 * SAMPLE_RATE)
        end_rms = math.sqrt(
            sum(left[i] * left[i] + right[i] * right[i] for i in range(n_frames - win, n_frames)) / (2 * win)
        )
        start_rms = math.sqrt(
            sum(left[i] * left[i] + right[i] * right[i] for i in range(win)) / (2 * win)
        )
        info["loop_jump"] = jump_max
        info["loop_jump_db"] = lin_to_db(jump_max)
        info["adj_p50"] = p50
        info["adj_p95"] = p95
        info["adj_max"] = max_delta
        info["start_50ms_rms_db"] = lin_to_db(start_rms)
        info["end_50ms_rms_db"] = lin_to_db(end_rms)
    return info


def encode_vorbis(wav_path: Path, ogg_path: Path, quality: float) -> None:
    ogg_path.parent.mkdir(parents=True, exist_ok=True)
    run_ffmpeg([
        "-i", str(wav_path),
        "-c:a", "libvorbis",
        "-q:a", str(quality),
        "-ar", str(SAMPLE_RATE),
        str(ogg_path),
    ])


def master_music_to_lufs(buf: StereoBuffer, tmp_dir: Path, name: str, target_lufs: float) -> None:
    buf.soft_limit(0.74)
    tmp_wav = tmp_dir / f"{name}_probe.wav"
    # Pre-normalize safely to -1 dBFS so ebur128 reads cleanly
    p = buf.peak()
    if p > 1e-6:
        buf.scale(db_to_lin(-3.0) / p)
    buf.write_wav(tmp_wav, stereo=True)
    lufs, _ = measure_ebur128(tmp_wav)
    gain_db = target_lufs - lufs
    buf.scale(db_to_lin(gain_db))
    # Gentle safety ceiling if peak exceeds -1.2 dBFS
    p2 = buf.peak()
    if p2 > db_to_lin(-1.2):
        buf.soft_limit(0.68)
        buf.scale(db_to_lin(-1.2) / buf.peak())
    buf.write_wav(tmp_wav, stereo=True)
    lufs2, _ = measure_ebur128(tmp_wav)
    # Fine trim pass if off by >0.25 LU
    if abs(target_lufs - lufs2) > 0.25 and buf.peak() * db_to_lin(target_lufs - lufs2) < db_to_lin(-1.0):
        buf.scale(db_to_lin(target_lufs - lufs2))


def main() -> int:
    t_start = time.time()
    random.seed(SEED)
    RAW_DIR.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory(prefix="savedex_audio_") as td:
        tmp = Path(td)
        results: List[Dict[str, object]] = []

        print(f"Synthesizing 13 SFX into {RAW_DIR} ...")
        for name, builder, target_peak_db, stereo in SFX_SPECS:
            buf = finished(builder(), ROOM_SECONDS.get(name, 0.16))
            p = buf.peak()
            if p > 1e-8:
                buf.scale(db_to_lin(target_peak_db) / p)
            wav_path = tmp / f"{name}.wav"
            ogg_path = RAW_DIR / f"{name}.ogg"
            buf.write_wav(wav_path, stereo=stereo)
            encode_vorbis(wav_path, ogg_path, quality=5.0)
            results.append(check_audio_stats(ogg_path, is_music=False))

        music_specs = [
            ("music", music.shop_song, 5.0),
        ]
        for name, builder, quality in music_specs:
            t0 = time.time()
            print(f"Synthesizing {name} ...")
            buf = from_numpy(*builder())
            master_music_to_lufs(buf, tmp, name, MUSIC_TARGET_LUFS)
            wav_path = tmp / f"{name}.wav"
            ogg_path = RAW_DIR / f"{name}.ogg"
            buf.write_wav(wav_path, stereo=True)
            encode_vorbis(wav_path, ogg_path, quality=quality)
            print(f"  rendered & encoded {name} in {time.time() - t0:.1f}s")
            results.append(check_audio_stats(ogg_path, is_music=True))

    print("\n=== VERIFICATION REPORT (decoded from app/src/main/res/raw/*.ogg) ===")
    total_bytes = 0
    for r in results:
        total_bytes += int(r["bytes"])
        if "loop_jump" in r:
            print(
                f"{r['file']:16s} | {r['duration_s']:6.3f}s | {r['bytes']/1024:7.1f} KB | "
                f"I={r['lufs']:6.2f} LUFS | TP={r['true_peak_dbfs']:5.2f} dBTP | "
                f"Pk={r['sample_peak_dbfs']:5.2f} dBFS | RMS={r['rms_dbfs']:6.2f} dBFS | "
                f"clips={r['clips']} | "
                f"loopJump={r['loop_jump']:.5f} ({r['loop_jump_db']:.1f} dB) vs p50={r['adj_p50']:.5f} p95={r['adj_p95']:.5f} max={r['adj_max']:.5f} | "
                f"RMS end/start={r['end_50ms_rms_db']:.1f}/{r['start_50ms_rms_db']:.1f} dBFS"
            )
        else:
            print(
                f"{r['file']:16s} | {r['duration_s']:6.3f}s | {r['bytes']/1024:7.1f} KB | "
                f"Pk={r['sample_peak_dbfs']:5.2f} dBFS | TP={r['true_peak_dbfs']:5.2f} dBTP | "
                f"RMS={r['rms_dbfs']:6.2f} dBFS | lat={r['latency_ms']:4.2f} ms | clips={r['clips']}"
            )
    print(f"Total size: {total_bytes} bytes ({total_bytes / (1024 * 1024):.3f} MB)")
    print(f"Elapsed: {time.time() - t_start:.1f}s")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
