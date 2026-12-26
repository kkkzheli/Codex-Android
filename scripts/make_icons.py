# © 2026 kkkzheli — Codex for Android (kkkzheli)
#!/usr/bin/env python3
"""Generate the adaptive launcher icon foreground from the official Codex app asset.

Source: the white OpenAI knot shipped in the official Codex Windows package
(Square44x44Logo.targetsize-256_altform-unplated.png, transparent background).
Output: a 432x432 RGBA transparent PNG whose logo sits inside the 66dp safe zone.

The OpenAI name and logo are trademarks of OpenAI; this generated icon is only
for the unofficial personal app per the project README notice.
"""

from __future__ import annotations

import argparse
import glob
import math
import sys
from pathlib import Path

try:
    from PIL import Image
except ImportError:  # pragma: no cover - developer tooling
    print("Pillow is required: python -m pip install --user pillow", file=sys.stderr)
    raise SystemExit(1)

ROOT = Path(__file__).resolve().parent.parent
OUTPUT = ROOT / "app" / "src" / "main" / "res" / "drawable-xxxhdpi" / "ic_launcher_foreground.png"
CANVAS = 432  # 108dp at xxxhdpi
SAFE_RADIUS = 130  # 66dp safe zone has radius 132px; keep a 2px margin
DEFAULT_GLOB = (
    r"C:\Program Files\WindowsApps\OpenAI.Codex_*\assets"
    r"\Square44x44Logo.targetsize-256_altform-unplated.png"
)


def find_source() -> Path:
    matches = sorted(glob.glob(DEFAULT_GLOB))
    if not matches:
        raise SystemExit(
            "Official Codex icon asset not found. Pass --source <path to a white transparent-background PNG>."
        )
    return Path(matches[-1])


def build(source: Path, output: Path) -> None:
    icon = Image.open(source).convert("RGBA")
    alpha = icon.getchannel("A")
    width, height = icon.size
    cx, cy = width / 2, height / 2

    max_radius = 0.0
    for y in range(height):
        for x in range(width):
            if alpha.getpixel((x, y)) > 8:
                max_radius = max(max_radius, math.hypot(x + 0.5 - cx, y + 0.5 - cy))
    if max_radius <= 0:
        raise SystemExit(f"{source} has no opaque pixels")

    scale = SAFE_RADIUS / max_radius
    target_size = max(1, round(width * scale))
    # Transparent source pixels carry black RGB; make every pixel white so LANCZOS
    # resampling cannot darken anti-aliased edges on the black background.
    white = Image.new("RGBA", icon.size, (255, 255, 255, 0))
    white.putalpha(alpha)
    logo = white.resize((target_size, target_size), Image.LANCZOS)

    canvas = Image.new("RGBA", (CANVAS, CANVAS), (0, 0, 0, 0))
    offset = ((CANVAS - target_size) // 2, (CANVAS - target_size) // 2)
    canvas.alpha_composite(logo, offset)

    output.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(output, optimize=True)
    print(
        f"[icon] {output.relative_to(ROOT)} {canvas.size[0]}x{canvas.size[1]} {canvas.mode}, "
        f"source logo {width}x{height} scaled {scale:.3f} -> {target_size}px "
        f"(radius {max_radius * scale:.1f}px <= safe {SAFE_RADIUS}px)"
    )


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, help="white transparent-background OpenAI knot PNG")
    parser.add_argument("--output", type=Path, default=OUTPUT)
    args = parser.parse_args()
    source = args.source or find_source()
    build(source, args.output)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
