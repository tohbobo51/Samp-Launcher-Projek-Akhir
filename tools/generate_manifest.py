#!/usr/bin/env python3
import hashlib
import json
import os
import sys
from pathlib import Path

def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        while True:
            chunk = f.read(65536)
            if not chunk:
                break
            h.update(chunk)
    return h.hexdigest()

def main():
    if len(sys.argv) < 4:
        print("Usage: python3 tools/generate_manifest.py <assets_dir> <base_url> <version> [out_file]")
        sys.exit(1)
    assets_dir = Path(sys.argv[1]).resolve()
    base_url = sys.argv[2].rstrip("/") + "/"
    version = sys.argv[3]
    out_file = Path(sys.argv[4]) if len(sys.argv) > 4 else assets_dir / "manifest.json"

    files = []
    for file_path in sorted(assets_dir.rglob("*")):
        if not file_path.is_file():
            continue
        if file_path.resolve() == out_file.resolve() or file_path.name.endswith(".tmp"):
            continue
        rel = file_path.relative_to(assets_dir).as_posix()
        files.append({
            "name": file_path.name,
            "path": rel,
            "url": base_url + rel,
            "sha256": sha256_file(file_path),
            "size": file_path.stat().st_size,
        })

    manifest = {
        "version": version,
        "force_update": True,
        "base_url": base_url,
        "files": files,
    }
    out_file.write_text(json.dumps(manifest, indent=2), encoding="utf-8")
    print(f"Manifest generated: {out_file} ({len(files)} files)")

if __name__ == "__main__":
    main()
