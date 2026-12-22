# SPDX-License-Identifier: GPL-3.0-or-later
"""Reproduce EstimatedLAR.java from the FSDD recordings directory. See docs/TETRAPOL.md."""
from pathlib import Path
import sys

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, sosfilt


def speech_frames(path):
    bandpass = butter(4, (300, 3400), fs=8000, btype="bandpass", output="sos")
    for file in sorted(path.glob("*.wav")):
        if int(file.stem.split("_")[-1]) < 5:  # Hold out the official test set.
            continue
        rate, x = wavfile.read(file)
        if rate != 8000 or x.ndim != 1:
            raise ValueError(f"Expected mono audio at 8 kHz in {file}")
        x = sosfilt(bandpass, x.astype(float))
        x = x[:len(x) // 160 * 160].reshape(-1, 160)
        power = (x * x).sum(axis=1)
        yield x[power > power.max() * 0.0001]


def log_area_ratios(x):
    """Autocorrelation with the Table 3 expansion window and Levinson recursion."""
    r = np.array([np.sum(x[:, k:] * x[:, :160 - k], axis=1) for k in range(11)])
    r *= np.array([1, .9995, .9982, .9959, .9928, .9888, .9839, .9781, .9716, .9641, .9559])[:, None]
    a = np.ones((1, len(x)))
    energy = r[0]
    for i in range(1, 11):
        k = -(a * r[i:0:-1]).sum(axis=0) / energy
        a = np.vstack((a, np.zeros(len(x))))
        a += k * a[::-1]
        energy *= 1 - k * k
        v = np.abs(k)
        yield np.sign(k) * np.maximum(v, np.maximum(2 * v - .675, 8 * v - 6.375))


def quantize(values, count):
    """Lloyd-Max scalar quantizer with nearest-level decisions."""
    levels = np.linspace(*np.quantile(values, [.001, .999]), count)
    for _ in range(500):
        indices = np.searchsorted((levels[1:] + levels[:-1]) / 2, values)
        updated = np.bincount(indices, values) / np.bincount(indices)
        if np.array_equal(updated, levels):
            break
        levels = updated
    return levels


def calibrate_first(levels):
    # The modal LAR1 index of each of the seven tone segments.
    indices = [0, 3, 7, 11, 15, 17, 20]
    tones = np.sin(2 * np.pi * (250 * np.arange(1, 8))[:, None] * np.arange(160) / 8000)
    anchors = next(log_area_ratios(tones))
    correction = anchors[-1] - levels[20]
    levels[:21] = np.interp(np.arange(21), indices, anchors)
    levels[21:] += np.linspace(correction, 0, 12)[1:]


if __name__ == "__main__":
    frames = np.vstack(list(speech_frames(Path(sys.argv[1]))))
    sizes = [32, 32, 16, 16, 16, 8, 8, 8, 8, 8]
    for i, (values, size) in enumerate(zip(log_area_ratios(frames), sizes)):
        table = quantize(values, size)
        if i == 0:
            calibrate_first(table)
        lines = [", ".join(f"{x:.4f}" for x in row) for row in table.reshape(-1, 8)]
        print("        {" + ",\n         ".join(lines) + "},")
