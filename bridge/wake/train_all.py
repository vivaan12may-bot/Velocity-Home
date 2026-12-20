#!/usr/bin/env python3
"""Train and report held-out results for six independent VELOCITY wake models.

Usage: train_all.py CLIPS MODELS OUT_DIR [--holdout VOICE_PREFIX[,VOICE_PREFIX...]]
Expected data: CLIPS/<profile>/{pos,neg}/*.wav
Writes OUT_DIR/<profile>.bin. The default holds out the final two voice IDs.
"""
import argparse
import subprocess
import sys
from pathlib import Path

PROFILES = ("jarvis", "ultron", "friday", "edith", "ava", "vision")
MODEL_BYTES = 410_372

def voice_ids(folder: Path):
    return sorted({p.name.split("__", 1)[0] for p in folder.glob("*.wav")})

def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("clips", type=Path)
    ap.add_argument("models", type=Path)
    ap.add_argument("out_dir", type=Path)
    ap.add_argument("--holdout", help="comma-separated voice prefixes held out from training")
    args = ap.parse_args()

    trainer = Path(__file__).with_name("train.py")
    args.out_dir.mkdir(parents=True, exist_ok=True)
    holdout = args.holdout
    if not holdout:
        sample = voice_ids(args.clips / "jarvis" / "pos")
        if len(sample) >= 3:
            holdout = ",".join(sample[-2:])
    if holdout:
        print(f"Held-out voices (never used for fitting): {holdout}", flush=True)
    else:
        print("WARNING: fewer than three voices; no held-out voice evaluation is possible.", flush=True)

    for profile in PROFILES:
        root = args.clips / profile
        pos, neg = root / "pos", root / "neg"
        if not list(pos.glob("*.wav")) or not list(neg.glob("*.wav")):
            raise SystemExit(f"Missing positive or negative training clips for {profile}: {root}")
        voices = set(voice_ids(pos))
        if holdout and not any(v in voices for v in holdout.split(",")):
            raise SystemExit(f"No held-out positive clips for {profile}: {holdout}")
        destination = args.out_dir / f"{profile}.bin"
        command = [sys.executable, str(trainer), str(root), str(args.models), str(destination)]
        if holdout:
            command += ["--holdout", holdout]
        print(f"\n=== Training {profile.upper()} ===", flush=True)
        subprocess.run(command, check=True)
        actual = destination.stat().st_size
        if actual != MODEL_BYTES:
            raise SystemExit(f"{profile}: expected {MODEL_BYTES} bytes, got {actual}")
        print(f"Saved {destination} ({actual} bytes)", flush=True)

    print("\nAll six classifiers trained. Review each held-out recall/false-clip report before packaging.", flush=True)

if __name__ == "__main__":
    main()
