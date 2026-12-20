#!/usr/bin/env python3
"""Train six independent VELOCITY wake-word models.

Usage: train_all.py CLIPS MODELS OUT_DIR
Expected data: CLIPS/<profile>/{pos,neg}/*.wav
Writes OUT_DIR/<profile>.bin. Requires the dependencies used by train.py.
"""
import subprocess
import sys
from pathlib import Path

PROFILES = ("jarvis", "ultron", "friday", "edith", "ava", "vision")

def main():
    if len(sys.argv) != 4:
        raise SystemExit(__doc__)
    clips, models, output = map(Path, sys.argv[1:])
    output.mkdir(parents=True, exist_ok=True)
    trainer = Path(__file__).with_name("train.py")
    for profile in PROFILES:
        root = clips / profile
        if not list((root / "pos").glob("*.wav")) or not list((root / "neg").glob("*.wav")):
            raise SystemExit(f"Missing positive or negative training clips for {profile}: {root}")
        destination = output / f"{profile}.bin"
        print(f"\n=== Training {profile.upper()} ===", flush=True)
        subprocess.run([sys.executable, str(trainer), str(root), str(models), str(destination)], check=True)
        print(f"Saved {destination}", flush=True)
    print("\nAll six independent models trained. Run the Android tests before packaging.", flush=True)

if __name__ == "__main__":
    main()
