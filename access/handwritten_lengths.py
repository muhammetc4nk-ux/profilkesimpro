"""Recognize aligned handwritten millimetre lists when the page has a clean ink column."""
from collections import Counter
from dataclasses import dataclass
from functools import lru_cache
from io import BytesIO
from pathlib import Path

import numpy as np
from PIL import Image, ImageOps, UnidentifiedImageError

WEIGHTS = Path(__file__).with_name('handwritten_digits.npz')
MAX_IMAGE_PIXELS = 16_000_000


@dataclass(frozen=True)
class Glyph:
    left: int
    right: int
    ink: np.ndarray

    @property
    def height(self):
        return self.ink.shape[0]


@lru_cache(maxsize=1)
def model():
    with np.load(WEIGHTS, allow_pickle=False) as data:
        return tuple((data[f'w{i}'].astype(np.float32), data[f'b{i}'].astype(np.float32)) for i in range(3))


def digit(ink):
    height, width = ink.shape
    scale = 19 / max(width, height)
    width, height = max(1, round(width * scale)), max(1, round(height * scale))
    glyph = Image.fromarray(ink.astype(np.uint8) * 255).resize((width, height), Image.Resampling.LANCZOS)
    frame = np.zeros((24, 24), dtype=np.float32)
    top, left = (24 - height) // 2, (24 - width) // 2
    frame[top:top + height, left:left + width] = np.asarray(glyph) / 255
    features = frame.ravel()
    for index, (weights, bias) in enumerate(model()):
        features = features @ weights + bias
        if index < 2:
            features = np.maximum(features, 0)
    probabilities = np.exp(features - features.max())
    possibilities = probabilities / probabilities.sum()
    answer = int(possibilities.argmax())
    return str(answer), float(possibilities[answer])


def ranges(active, gap):
    points = np.flatnonzero(active)
    if not len(points):
        return []
    return [(int(run[0]), int(run[-1]) + 1)
            for run in np.split(points, np.flatnonzero(np.diff(points) > gap + 1) + 1)]


def line_glyphs(line):
    height = line.shape[0]
    result = []
    for left, right in ranges(line.any(axis=0), 2 if height >= 32 else 1):
        cell = line[:, left:right]
        ys = np.flatnonzero(cell.any(axis=1))
        if len(ys) and cell.sum() >= max(4, height * .16):
            result.append(Glyph(left, right, cell[ys[0]:ys[-1] + 1]))
    return result


def decode_line(glyphs):
    if not 4 <= len(glyphs) <= 9:
        return None
    number, units = glyphs[:-2], glyphs[-2:]
    size = float(np.median([glyph.height for glyph in number]))
    width = float(np.median([glyph.right - glyph.left for glyph in number]))
    ink_area = float(np.median([glyph.ink.sum() for glyph in number]))
    # The paired unit strokes must follow the digits and be comparable in height.
    # This also rejects most upside-down candidates and entries ending in tall digits.
    if units[1].left - units[0].right > size * .9:
        return None
    if any(not size * .3 <= glyph.height <= size * .97 for glyph in units):
        return None
    if max(g.height for g in units) > 1.65 * min(g.height for g in units):
        return None
    pieces = []
    confidence = []
    for glyph in number:
        if glyph.right - glyph.left < width * .52 and glyph.ink.sum() < ink_area * .44 and glyph.height < size * .62:
            pieces.append('.')
        elif glyph.height < size * .47:
            return None
        else:
            symbol, probability = digit(glyph.ink)
            pieces.append(symbol)
            confidence.append(probability)
    text = ''.join(pieces)
    whole, dot, fraction = text.partition('.')
    if not whole.isdecimal() or not 2 <= len(whole) <= 5 or (dot and (not fraction.isdecimal() or len(fraction) != 1)):
        return None
    length = int(whole) * 10 + int(fraction or '0')
    if not 0 < length <= 1_000_000:
        return None
    # Keep the row visible, but let the operator supply its length if a digit is uncertain.
    weakest = min(confidence)
    return length if weakest >= .76 else None, weakest


def ink_candidates(ink):
    height, width = ink.shape
    for left, right in ((0, 1), (.075, .68), (.0, .68), (.12, .9), (.25, 1)):
        region = ink[:, round(width * left):round(width * right)]
        lines = []
        for top, bottom in ranges(region.sum(axis=1) >= max(3, width * .005), 4):
            if not 11 <= bottom - top <= min(105, height * .16):
                continue
            glyphs = line_glyphs(region[top:bottom])
            result = decode_line(glyphs)
            if result is not None:
                lines.append((glyphs[0].left + round(width * left), glyphs[0].height,
                              (top + (bottom - top) // 2, *result)))
        if len(lines) >= 3:
            median_left = float(np.median([x for x, _, _ in lines]))
            line_size = float(np.median([size for _, size, _ in lines]))
            aligned = [value for x, _, value in lines if abs(x - median_left) <= line_size * 1.25]
            if len(aligned) >= 3 and sum(value is not None for _, value, _ in aligned) >= 2:
                yield aligned


def scan_lengths(photo):
    try:
        with Image.open(BytesIO(photo)) as image:
            if image.width * image.height > MAX_IMAGE_PIXELS or min(image.size) < 60:
                return []
            image = ImageOps.exif_transpose(image).convert('RGB')
            image.thumbnail((1800, 1800))
            rgb = np.asarray(image, dtype=np.int16)
    except (OSError, UnidentifiedImageError, Image.DecompressionBombError):
        return []
    red, green, blue = np.moveaxis(rgb, 2, 0)
    chroma = 2 * blue - red - green
    paper = int(np.percentile(green, 75))
    masks = [(green < paper - contrast) & (chroma >= 2) for contrast in (58, 68, 48, 78)]
    masks.append((blue >= red) & (chroma >= 2) & (green < 201))
    masks = [mask for mask in masks if .0001 < mask.mean() < .32]
    per_turn = []
    for turn in range(4):
        trials = []
        for ink in masks:
            trial = max(ink_candidates(np.rot90(ink, turn)), key=score, default=[])
            if trial:
                trials.append(trial)
        if trials:
            per_turn.append(trials)
    if not per_turn:
        return []
    trials = max(per_turn, key=lambda rows: (len(rows), max(map(score, rows))))
    anchor = max(trials, key=score)
    results = []
    for center, _, _ in anchor:
        votes = Counter()
        for trial in trials:
            y, value, confidence = min(trial, key=lambda row: abs(row[0] - center))
            if abs(y - center) <= 13 and value is not None and confidence >= .85:
                votes[value] += 1
        leaders = votes.most_common(2)
        value = leaders[0][0] if leaders and (len(leaders) == 1 or leaders[0][1] > leaders[1][1]) else None
        results.append(value)
    known = [value for value in results if value is not None]
    if len(known) >= 3:
        typical = float(np.median(known))
        # A lost decimal can look like a highly confident long integer. Keep an
        # isolated order-of-magnitude outlier editable instead of proposing it.
        results = [None if value is not None and value > typical * 8 else value for value in results]
    return results if sum(value is not None for value in results) >= 2 else []


def score(rows):
    return (len(rows), sum(value is not None for _, value, _ in rows),
            sum(confidence for _, _, confidence in rows))
