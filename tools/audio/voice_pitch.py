#!/usr/bin/env python3
"""Median voice pitch (Hz) of each recording, to tell the male (Tokyo) and female (Kansai) WaniKani voices apart.
usage: voice_pitch.py <dir of audio files> <out.tsv>"""
import os, sys, subprocess, numpy as np
from multiprocessing import Pool

SR = 16000

def f0(path):
    try:
        raw = subprocess.run(['ffmpeg', '-v', 'quiet', '-i', path, '-ac', '1', '-ar', str(SR), '-f', 's16le', '-'],
                             capture_output=True, timeout=30).stdout
    except Exception:
        return path, -1.0, 0.0
    x = np.frombuffer(raw, dtype=np.int16).astype(np.float32)
    dur = len(x) / SR
    if len(x) < SR // 10:
        return path, -1.0, dur
    x /= (np.abs(x).max() + 1e-6)
    frame, hop = 640, 160
    lo, hi = SR // 400, SR // 70          # 70..400 Hz
    pitches = []
    energy_thr = 0.25 * np.sqrt(np.mean(x ** 2) + 1e-9)
    for s in range(0, len(x) - frame, hop):
        fr = x[s:s + frame] - x[s:s + frame].mean()
        if np.sqrt(np.mean(fr ** 2)) < energy_thr:
            continue
        ac = np.correlate(fr, fr, 'full')[frame - 1:]
        if ac[0] <= 0:
            continue
        ac /= ac[0]
        lag = lo + int(np.argmax(ac[lo:hi]))
        if ac[lag] > 0.45:
            pitches.append(SR / lag)
    if len(pitches) < 3:
        return path, -1.0, dur
    return path, float(np.median(pitches)), dur

if __name__ == '__main__':
    d, out = sys.argv[1], sys.argv[2]
    files = sorted(os.path.join(d, f) for f in os.listdir(d))
    with Pool(os.cpu_count() or 4) as p:
        res = p.map(f0, files, chunksize=20)
    with open(out, 'w', encoding='utf-8') as fh:
        for path, hz, dur in res:
            fh.write(f"{os.path.basename(path)}\t{hz:.1f}\t{dur:.2f}\n")
