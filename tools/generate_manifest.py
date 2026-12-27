#!/usr/bin/env python3
import hashlib
import json
import sys
from pathlib import Path
from urllib.parse import quote


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        while True:
            chunk = f.read(65536)
            if not chunk:
                break
            h.update(chunk)
    return h.hexdigest()


def detect_gpu_tag(filename: str) -> str:
    lower = filename.lower()
    if lower.endswith((".dat", ".toc", ".tmb", ".img", ".txd")):
        if ".dxt." in lower:
            return "dxt"
        if ".etc." in lower:
            return "etc"
        if ".pvr." in lower:
            return "pvr"
    return ""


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
        entry = {
            "name": file_path.name,
            "path": rel,
            "url": base_url + quote(rel, safe="/"),
            "sha256": sha256_file(file_path),
            "size": file_path.stat().st_size,
        }
        gpu = detect_gpu_tag(file_path.name)
        if gpu:
            entry["gpu"] = gpu
        files.append(entry)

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
