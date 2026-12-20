# VELOCITY wake words

VELOCITY uses a small on-device classifier for each AI name. The phone shares one ONNX
feature extractor (melspectrogram + speech embedding) across six independent classifiers:
`jarvis.bin`, `ultron.bin`, `friday.bin`, `edith.bin`, `ava.bin`, and `vision.bin`.
The classifiers run locally on 80 ms microphone frames. Audio is not sent anywhere by
the wake-word detector.

## Generate training data (no personal recording required)

The training pipeline can create synthetic examples automatically with Edge TTS:

```bash
uv run --with edge-tts python bridge/wake/generate.py clips
```

This creates separate `clips/<profile>/pos` and `clips/<profile>/neg` datasets.
Positive clips contain that profile's name with different openers and prosody. Negative
clips include similar-sounding words, the other five profile names, and ordinary speech.
The generator uses a bounded sample of Indian, US, UK, Australian, and Canadian English
Edge TTS voices; it requires internet access while generating audio. The resulting clips
stay in the local `clips/` directory, which is git-ignored.

## Train all six models

```bash
uv run --with numpy --with onnxruntime --with soundfile python bridge/wake/train_all.py clips app/src/main/assets/wake app/src/main/assets/wake
```

Each profile is trained independently by `train.py` and writes its own `<profile>.bin`.
By default, the final two synthetic voice IDs are held out from fitting and used for a
basic cross-voice report. Review the held-out wake recall and false-clip rates printed
for each profile; a successful training process alone is not a quality pass.
Do not copy one model under another profile's name. The six binary models are expected to
have the same architecture and byte size, but different learned weights.

## Validation and limitations

Run the Android tests before packaging:

```bash
./gradlew test
./gradlew assembleDebug
```

Synthetic training is a bootstrap dataset, not proof of reliable recognition for every
real speaker, accent, microphone, or room. Validate false activations and wake recall
on varied held-out audio before describing the models as production-reliable. The
current repository's checked-in `jarvis.bin` was trained on synthetic voices; the
other five models are not considered available until generated, trained, and added as
assets. The app only enables classifier files that actually exist.

If later adding optional real-device calibration, keep recordings local and obtain
explicit user consent. Personal recordings are not required by this pipeline.
