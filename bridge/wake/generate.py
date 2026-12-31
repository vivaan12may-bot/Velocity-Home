#!/usr/bin/env python3
"""Generate independent synthetic wake-word datasets for all VELOCITY profiles.

Usage: generate.py OUT_DIR
Creates OUT_DIR/<profile>/{pos,neg}; no personal recordings are required.
"""
import asyncio
import random
import subprocess
import sys
from pathlib import Path

import edge_tts

OUT = Path(sys.argv[1])
PROFILES = {
    "jarvis": ("Jarvis", ["Javed", "Javid", "Davis", "Travis", "Harvey", "service", "nervous", "Jervis", "Marvis"]),
    "ultron": ("Ultron", ["Altron", "alter on", "ultra", "electron", "old Ron", "Walter"]),
    "friday": ("Friday", ["Freddy", "fry day", "Freida", "Thursday", "Saturday"]),
    "edith": ("EDITH", ["Edit", "Eddie", "Eden", "Aedith", "edit this"]),
    "ava": ("AVA", ["Eva", "have a", "ever", "alpha", "other", "over"]),
    "vision": ("Vision", ["mission", "version", "visions", "fission", "decision"]),
}
OPENERS = ["{name}", "{name}!", "{name}?", "Hey {name}", "Hey, {name}", "Okay {name}", "OK {name}", "Hi {name}", "Hello {name}", "Yo {name}"]
SPEECH = [
    "I went to the market this morning and came back home to read for a while.",
    "The meeting has been moved to three o'clock, please prepare accordingly.",
    "Turn on the lights, play some music and tell me the weather.",
    "That movie was really good, especially the ending.",
    "Can you pass me the salt and pepper, please?",
    "My phone keeps buzzing with notifications all day long.",
    "We should go for a walk after dinner if it doesn't rain.",
    "Set a timer for ten minutes and remind me to check the oven.",
    "I cannot decide what to do this weekend, maybe a hike.",
    "Please remember to finish the report before tomorrow morning.",
]
PROSODY = [("+0%", "+0Hz"), ("-20%", "+0Hz"), ("+15%", "+0Hz"), ("+0%", "-25Hz"), ("+0%", "+25Hz"), ("-15%", "-15Hz"), ("+10%", "+15Hz")]

async def save_clip(sem, text, voice, prosody, path):
    if path.exists() and path.stat().st_size:
        return True
    async with sem:
        for attempt in range(6):
            mp3 = path.with_suffix(".mp3")
            try:
                await edge_tts.Communicate(text, voice, rate=prosody[0], pitch=prosody[1]).save(str(mp3))
                subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", str(mp3),
                                "-ar", "16000", "-ac", "1", str(path)], check=True)
                mp3.unlink(missing_ok=True)
                if path.exists() and path.stat().st_size:
                    return True
            except Exception as error:
                mp3.unlink(missing_ok=True)
                path.unlink(missing_ok=True)
                if attempt == 5:
                    print(f"WARNING: skipping one unavailable synthesis clip ({voice}): {error}", flush=True)
                else:
                    await asyncio.sleep(min(2 ** attempt, 20))
        return False

async def main():
    random.seed(19)
    voices = await edge_tts.list_voices()
    # Keep the generated corpus practical: a balanced, deterministic sample of
    # English locales instead of thousands of clips from every available voice.
    locales = ("en-IN", "en-US", "en-GB", "en-AU", "en-CA")
    english = []
    for locale in locales:
        candidates = sorted(v["ShortName"] for v in voices if v["ShortName"].startswith(locale + "-"))
        english.extend(candidates[:3])
    if not english:
        raise RuntimeError("edge-tts returned no supported English voices")
    sem, jobs = asyncio.Semaphore(8), []
    for profile, (name, near) in PROFILES.items():
        pos, neg = OUT / profile / "pos", OUT / profile / "neg"
        pos.mkdir(parents=True, exist_ok=True)
        neg.mkdir(parents=True, exist_ok=True)
        index = 0
        for voice in english:
            for phrase in OPENERS:
                text = phrase.format(name=name)
                for prosody in random.sample(PROSODY, 4):
                    index += 1
                    jobs.append(save_clip(sem, text, voice, prosody, pos / f"{voice}__{index:05d}.wav"))
            negatives = near + [other[0] for key, other in PROFILES.items() if key != profile]
            negatives += random.sample(SPEECH, min(6, len(SPEECH)))
            for phrase in negatives:
                for prosody in random.sample(PROSODY, 2):
                    index += 1
                    jobs.append(save_clip(sem, phrase, voice, prosody, neg / f"{voice}__{index:05d}.wav"))
    print(f"Generating {len(jobs)} clips across {len(english)} English voices and six profiles.", flush=True)
    print("Selected voices: " + ", ".join(english), flush=True)
    results = await asyncio.gather(*jobs)
    failed = sum(1 for result in results if not result)
    print(f"Synthesis completed: {len(results) - failed}/{len(results)} clips; {failed} skipped.", flush=True)
    for profile in PROFILES:
        pos_count = sum(1 for p in (OUT / profile / "pos").glob("*.wav") if p.stat().st_size)
        neg_count = sum(1 for p in (OUT / profile / "neg").glob("*.wav") if p.stat().st_size)
        print(f"{profile}: {pos_count} positive, {neg_count} negative clips", flush=True)
        if pos_count < 100 or neg_count < 100:
            raise RuntimeError(f"Insufficient generated data for {profile}: {pos_count} positive, {neg_count} negative")
    print("Synthetic datasets ready. Each profile has its own positive and negative clips.", flush=True)

asyncio.run(main())
