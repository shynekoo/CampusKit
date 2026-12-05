# SPDX-License-Identifier: MPL-2.0
"""Pack Blender's rendered skin frames as Android WebP atlases."""
import argparse
from pathlib import Path

from PIL import Image


def pack(frames, output):
    cell = 224
    columns = 6
    rows = (len(frames) + columns - 1) // columns
    atlas = Image.new("RGBA", (columns * cell, rows * cell))
    for index, frame in enumerate(frames):
        with Image.open(frame) as source:
            image = source.convert("RGBA")
        bounds = image.getbbox()
        if image.size != (cell, cell) or bounds is None or min(bounds[:2]) <= 0 or max(bounds[2:]) >= cell:
            raise ValueError(f"Invalid or clipped skin frame {frame}: {image.size}, {bounds}")
        atlas.paste(image, (index % columns * cell, index // columns * cell))
    atlas.save(output, quality=92, method=6, exact=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("poses", type=Path)
    parser.add_argument("idle", type=Path)
    args = parser.parse_args()
    resources = Path(__file__).resolve().parents[1] / "client/android/res/drawable-nodpi"
    pack([args.poses / f"{frame:02d}.png" for frame in range(60)], resources / "jump_pawn.webp")
    cat = [args.poses / f"{frame:02d}.png" for frame in range(60, 120)]
    cat += [args.idle / f"{frame:02d}.png" for frame in range(120, 132)]
    pack(cat, resources / "jump_cat.webp")
