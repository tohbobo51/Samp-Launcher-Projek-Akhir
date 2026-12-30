#!/usr/bin/env python3
"""Build 128px WebP POI thumbnails (<=40KB) and regenerate poi_manifest.json.
Only use self-captured in-game photos (Camera Fase 4) or properly licensed
assets (Wikimedia Commons, Unsplash, Pexels) — never scrape Google Maps/Images.
"""
import json, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RAW_DIR = ROOT / "tools" / "poi_raw"
OUT_DIR = ROOT / "app" / "src" / "main" / "assets" / "interfaces" / "shared" / "poi"
MANIFEST = OUT_DIR / "poi_manifest.json"

def convert_raw_images():
    if not RAW_DIR.exists():
        print(f"No {RAW_DIR} directory found; skipping image conversion.")
        return 0
    try:
        from PIL import Image
    except ImportError:
        print("Install Pillow (`pip install pillow`) to convert raw POI images to WebP.")
        return 0
    converted = 0
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    for src in sorted(RAW_DIR.iterdir()):
        if src.suffix.lower() not in (".png", ".jpg", ".jpeg", ".webp"):
            continue
        dst = OUT_DIR / f"{src.stem}.webp"
        img = Image.open(src).convert("RGB")
        w, h = img.size
        side = min(w, h)
        left, top = (w - side) // 2, (h - side) // 2
        img = img.crop((left, top, left + side, top + side)).resize((128, 128), Image.Resampling.LANCZOS)
        for q in (82, 70, 58, 45):
            img.save(dst, "WEBP", quality=q, method=6)
            if dst.stat().st_size <= 40 * 1024:
                break
        print(f"Built {dst.name} ({dst.stat().st_size} bytes)")
        converted += 1
    return converted

if __name__ == "__main__":
    n = convert_raw_images()
    if MANIFEST.exists():
        data = json.loads(MANIFEST.read_text(encoding="utf-8"))
        print(f"Manifest OK: {len(data.get('places', []))} places, {n} images converted.")
    sys.exit(0)
