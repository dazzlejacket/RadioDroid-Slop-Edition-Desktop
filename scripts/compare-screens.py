"""Visual comparison of the Android and Windows screenshots.

Builds side-by-side composites and a measurable report: the dominant
palette of each screen (quantised colours with their share) and the
row-brightness profile that carries the structure of the screen (top
bar, list, bottom bar). The report states the palette distance and
the profile correlation so "looks like the Android app" becomes a
number instead of an opinion.

Usage:
    python compare-screens.py <android.png> <desktop.png> <composite.png>
"""

import sys

from PIL import Image


def dominant_palette(path, count=8):
    image = Image.open(path).convert("RGB")
    small = image.resize((64, 64))
    quantised = small.quantize(colors=count, method=Image.Quantize.MEDIANCUT)
    palette = quantised.getpalette()
    counts = sorted(quantised.getcolors(64 * 64), reverse=True)
    total = 64 * 64
    result = []
    for amount, index in counts[:count]:
        rgb = tuple(palette[index * 3:index * 3 + 3])
        result.append((rgb, amount / total))
    return result


def row_profile(path, bands=24):
    image = Image.open(path).convert("L")
    width, height = image.size
    small = image.resize((32, bands))
    pixels = small.load()
    profile = []
    for y in range(bands):
        total = 0
        for x in range(32):
            total += pixels[x, y]
        profile.append(total / 32 / 255)
    return profile


def correlation(left, right):
    n = min(len(left), len(right))
    mean_left = sum(left[:n]) / n
    mean_right = sum(right[:n]) / n
    num = sum((left[i] - mean_left) * (right[i] - mean_right) for i in range(n))
    den_left = sum((left[i] - mean_left) ** 2 for i in range(n)) ** 0.5
    den_right = sum((right[i] - mean_right) ** 2 for i in range(n)) ** 0.5
    if den_left == 0 or den_right == 0:
        return 0.0
    return num / (den_left * den_right)


def palette_distance(left, right):
    """How much of the desktop palette's weight has a close Android match."""
    matched = 0.0
    for colour, share in right:
        best = min(
            (abs(colour[0] - other[0]) + abs(colour[1] - other[1]) + abs(colour[2] - other[2])) / 765.0
            for other, _ in left
        )
        if best <= 0.08:
            matched += share
    return matched


def composite(android_path, desktop_path, out_path):
    android = Image.open(android_path).convert("RGB")
    desktop = Image.open(desktop_path).convert("RGB")
    target_height = 1400
    android = android.resize(
        (int(android.width * target_height / android.height), target_height))
    desktop = desktop.resize(
        (int(desktop.width * target_height / desktop.height), target_height))
    gap = 24
    canvas = Image.new("RGB", (android.width + desktop.width + gap, target_height), (255, 255, 255))
    canvas.paste(android, (0, 0))
    canvas.paste(desktop, (android.width + gap, 0))
    canvas.save(out_path)


def main():
    if len(sys.argv) != 4:
        print(__doc__)
        return 2
    android_path, desktop_path, composite_path = sys.argv[1:4]
    android_palette = dominant_palette(android_path)
    desktop_palette = dominant_palette(desktop_path)
    matched = palette_distance(android_palette, desktop_palette)
    android_profile = row_profile(android_path)
    desktop_profile = row_profile(desktop_path)
    structure = correlation(android_profile, desktop_profile)
    composite(android_path, desktop_path, composite_path)
    print(f"COMPOSITE {composite_path}")
    print(f"ANDROID_PALETTE " + " ".join(
        f"#{r:02X}{g:02X}{b:02X}:{share:.2f}" for (r, g, b), share in android_palette))
    print(f"DESKTOP_PALETTE " + " ".join(
        f"#{r:02X}{g:02X}{b:02X}:{share:.2f}" for (r, g, b), share in desktop_palette))
    print(f"PALETTE_MATCH {matched:.2f} (share of the desktop palette that has a close Android colour)")
    print(f"STRUCTURE_CORRELATION {structure:.2f} (row-brightness profile correlation)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
