#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""기어 음성 (GearVoice): the words in apps/dashboard/res/raw/gear_{ko,en}_{p,r,n,d,m,1..8}.pcm, made by Qwen3-TTS (Apache-2.0,
NOTICE.md) with its own voice Sohee. Nobody's recording or cloned voice. Writes files only, plays nothing.

  pip install torch qwen-tts soundfile librosa
  python scripts/gear_voice.py MODEL_DIR TAKE_DIR [OUT_DIR]     MODEL_DIR: Qwen/Qwen3-TTS-12Hz-0.6B-CustomVoice at 85e237c1
A take already in TAKE_DIR is not made again. Made again on the same PC, the Korean words came out the same
(three checked) but the English rows did not: the .pcm files in the repo are the words chosen, keep them; listen before replacing any.
"""
import sys
from pathlib import Path

import librosa
import numpy as np
import soundfile as sf

OUT = Path(__file__).resolve().parents[1] / "apps/dashboard/res/raw"
SETS = {"ko": {"p": "주차.", "r": "후진.", "n": "중립.", "d": "전진.", "m": "수동."},
        "kg": {str(i + 1): w for i, w in enumerate("일단. 이단. 삼단. 사단. 오단. 육단. 칠단.".split())},
        "en": {"p": "Park.", "r": "Reverse.", "n": "Neutral.", "d": "Drive.", "m": "Manual."},
        "eg": {str(i + 1): w for i, w in enumerate("First. Second. Third. Fourth. Fifth. Sixth. Seventh.".split())}}
# 8 came later (test-0102c), in batches of its own: the same seed gives other sounds once the texts change.
SETS["kh"] = {"8": "팔단."}
SETS["eh"] = {**SETS["eg"], "8": "Eighth."}
# The takes chosen (owner 2027-01-02, by ear; before that the right word by speech recognition). Korean: a word a take, its seed.
# English is steadier read as one row and cut at the pauses: seed * 10 + its place in ROWS.
PICKS = {"ko": {"p": 8, "r": 6, "n": 0, "d": 2, "m": 3}, "kg": {"1": 1, "2": 5, "3": 7, "4": 1, "5": 11, "6": 4, "7": 1},
         "en": {"p": 130, "r": 151, "n": 130, "d": 160, "m": 130},
         "eg": {"1": 153, "2": 163, "3": 144, "4": 153, "5": 144, "6": 133, "7": 134},
         "kh": {"8": 222}, "eh": {"8": 153}}   # the takes nearest to 1-7 in pitch and length, clear to speech recognition
ROWS = ("en", "en", "en", "eg", "eg")
RATE = 22050                     # ShiftBeep's own track
LOUD, PEAK = 10 ** (-18.3 / 20), .95   # A-weighted: the four words of test-0102a; a word that would clip stays quieter (1.3 dB at most)


def takes(model, folder):
    need = [(s, n) for s in PICKS for n in sorted(set(PICKS[s].values())) if not (folder / f"{s}_{n}_{next(iter(SETS[s]))}.wav").exists()]
    if not need:
        return
    import torch
    from qwen_tts import Qwen3TTSModel
    tts = Qwen3TTSModel.from_pretrained(model, device_map="cpu", dtype=torch.float32)

    def say(seed, texts, lang, most):
        torch.manual_seed(seed)
        return tts.generate_custom_voice(text=texts, language=[lang] * len(texts), speaker=["Sohee"] * len(texts), max_new_tokens=most)
    for s, n in need:
        if s == "kh":   # eight takes a seed: seed * 10 + its place
            made, rate = say(n // 10, [SETS[s]["8"]] * 8, "Korean", 22)
            sf.write(folder / f"{s}_{n}_8.wav", made[n % 10], rate)
        elif s[0] == "k":
            made, rate = say(n, list(SETS[s].values()), "Korean", 22)
            for k, x in zip(SETS[s], made):
                sf.write(folder / f"{s}_{n}_{k}.wav", x, rate)
    for seed, rows in sorted({(n // 10, ("eh",) * 5 if s == "eh" else ROWS) for s, n in need if s[0] == "e"}):
        made, rate = say(seed, [" ".join(SETS[s].values()) for s in rows], "English", 135 if rows[0] == "eh" else 115)
        for i, (s, x) in enumerate(zip(rows, made)):
            if seed * 10 + i in PICKS[s].values():
                for k, y in zip(SETS[s], words(x, rate, len(SETS[s]))):
                    sf.write(folder / f"{s}_{seed * 10 + i}_{k}.wav", y, rate)


def rms(x, f):
    return np.sqrt((x[:len(x) // f * f].reshape(-1, f) ** 2).mean(1))


def words(x, rate, n):
    """A row cut in the middle of its n - 1 longest pauses."""
    f = rate // 100
    e = rms(x, f)
    on = np.where(e > np.percentile(e, 95) * .05)[0]
    gaps = sorted(((b - a, a, b) for a, b in zip(on, on[1:])), reverse=True)[:n - 1]
    ends = [max(0, on[0] - 3)] + sorted((a + b) // 2 for _, a, b in gaps) + [on[-1] + 6]
    return [x[a * f:b * f] for a, b in zip(ends, ends[1:])]


def loud(x):
    """A-weighted RMS."""
    f = np.fft.rfftfreq(len(x), 1 / RATE) ** 2
    a = 12194 ** 2 * f * f / ((f + 20.6 ** 2) * np.sqrt((f + 107.7 ** 2) * (f + 737.9 ** 2)) * (f + 12194 ** 2)) * 1.2589
    return float(np.sqrt((np.fft.irfft(np.fft.rfft(x) * a, len(x)) ** 2).mean()))


def pack(wav):
    x, rate = sf.read(wav)
    f = rate // 100
    e = rms(x, f)
    on = np.where(e > e.max() * .04)[0]
    x = librosa.resample(x[max(0, on[0] - 1) * f:(on[-1] + 3) * f], orig_sr=rate, target_sr=RATE)
    a, z = RATE // 200, RATE // 33
    x[:a] *= np.linspace(0, 1, a)
    x[-z:] *= np.linspace(1, 0, z)
    x *= min(LOUD / loud(x), PEAK / abs(x).max())
    return x


if __name__ == "__main__":
    folder = Path(sys.argv[2])
    folder.mkdir(parents=True, exist_ok=True)
    out = Path(sys.argv[3]) if len(sys.argv) > 3 else OUT
    takes(sys.argv[1], folder)
    for s in PICKS:
        for k, n in PICKS[s].items():
            x = pack(folder / f"{s}_{n}_{k}.wav")
            name = f"gear_{'ko' if s[0] == 'k' else 'en'}_{k}"
            (out / f"{name}.pcm").write_bytes((x * 32767).round().astype("<i2").tobytes())
            print(name, len(x) * 1000 // RATE, "ms, peak", round(float(abs(x).max()), 2), "loud", round(20 * np.log10(loud(x)), 1), "dB(A)")
