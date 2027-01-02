#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""기어 음성 (GearVoice): the four words in apps/dashboard/res/raw/gear_{p,r,n,d}.pcm, made by Qwen3-TTS (Apache-2.0, NOTICE.md)
with its own Korean voice Sohee. Nobody's recording or cloned voice. Writes files only, plays nothing.

  pip install torch qwen-tts soundfile librosa
  python scripts/gear_voice.py MODEL_DIR [WAV_DIR]     MODEL_DIR: Qwen/Qwen3-TTS-12Hz-0.6B-CustomVoice at 85e237c1
"""
import sys
from pathlib import Path

import librosa
import numpy as np
import soundfile as sf

OUT = Path(__file__).resolve().parents[1] / "apps/dashboard/res/raw"
WORDS = {"p": "피단.", "r": "알단.", "n": "엔단.", "d": "디단."}
SEEDS = {"p": 7, "r": 4, "n": 1, "d": 1}   # of 14 tries each: the right word by speech recognition, clean, about 0.6 s
RATE, LOUD = 22050, 10 ** (-16 / 20)       # ShiftBeep's own track; all four at the same RMS


def words(model, folder):
    import torch
    from qwen_tts import Qwen3TTSModel
    tts = Qwen3TTSModel.from_pretrained(model, device_map="cpu", dtype=torch.float32)
    for seed in sorted(set(SEEDS.values())):
        torch.manual_seed(seed)
        made, rate = tts.generate_custom_voice(text=list(WORDS.values()), language=["Korean"] * 4, speaker=["Sohee"] * 4, max_new_tokens=40)
        for k, x in zip(WORDS, made):
            sf.write(folder / f"{k}{seed}.wav", x, rate)


def pack(wav):
    x, rate = sf.read(wav)
    f = rate // 100
    e = np.sqrt((x[:len(x) // f * f].reshape(-1, f) ** 2).mean(1))
    on = np.where(e > e.max() * .04)[0]
    x = librosa.resample(x[max(0, on[0] - 1) * f:(on[-1] + 3) * f], orig_sr=rate, target_sr=RATE)
    x *= LOUD / np.sqrt((x ** 2).mean())
    a, z = RATE // 200, RATE // 33
    x[:a] *= np.linspace(0, 1, a)
    x[-z:] *= np.linspace(1, 0, z)
    assert abs(x).max() < .95, f"{wav}: would clip, {abs(x).max():.2f}"
    return (x * 32767).round().astype("<i2").tobytes()


if __name__ == "__main__":
    folder = Path(sys.argv[2] if len(sys.argv) > 2 else "gear_voice_wav")
    folder.mkdir(parents=True, exist_ok=True)
    if any(not (folder / f"{k}{s}.wav").exists() for k, s in SEEDS.items()):
        words(sys.argv[1], folder)
    for k, s in SEEDS.items():
        pcm = pack(folder / f"{k}{s}.wav")
        (OUT / f"gear_{k}.pcm").write_bytes(pcm)
        print(k, len(pcm) * 500 // RATE, "ms", len(pcm), "B, peak", round(float(abs(np.frombuffer(pcm, "<i2").astype(float)).max() / 32767), 2))
