"""Generate one LED intensity byte per 50 ms of the bundled track."""
from array import array
from math import sqrt
from pathlib import Path
import subprocess
import sys

RATE = 8000
WINDOW = RATE // 20


def write_energy(track, destination):
    pcm = subprocess.check_output([
        'ffmpeg', '-v', 'error', '-i', str(track), '-vn', '-map', '0:a:0',
        '-af', 'highpass=f=27:p=2,lowpass=f=105:p=2',
        '-ac', '1', '-ar', str(RATE), '-f', 'f32le', '-',
    ])
    samples = array('f')
    samples.frombytes(pcm)
    if sys.byteorder != 'little':
        samples.byteswap()
    levels = [
        sqrt(sum(sample * sample for sample in samples[start:start + WINDOW]) / WINDOW)
        for start in range(0, len(samples), WINDOW)
    ]
    if not levels or max(levels) <= 0:
        raise ValueError('The track has no bass signal.')
    ordered = sorted(levels)
    reference = ordered[min(len(ordered) - 1, int(len(ordered) * .96))]
    if reference <= 0:
        reference = ordered[-1]
    floor = reference * .07
    result = bytearray()
    previous = peak = 0.0
    for level in levels:
        attack = min(1.0, max(0.0, (level - previous) / (reference * .65)))
        depth = min(1.0, max(0.0, (level - floor) / (reference - floor)))
        peak = max(peak * .56, min(1.0, .88 * depth ** 1.35 + .26 * attack))
        result.append(round(255 * peak))
        previous = level
    destination.write_bytes(result)


if __name__ == '__main__':
    write_energy(Path(sys.argv[1]), Path(sys.argv[2]))
