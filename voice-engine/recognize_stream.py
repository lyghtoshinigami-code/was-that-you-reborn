import os
import sys
import io
import json
import wave
import time
import traceback
from pathlib import Path

os.environ["HF_HUB_DISABLE_TELEMETRY"] = "1"
os.environ["HF_HUB_DISABLE_SYMLINKS_WARNING"] = "1"
os.environ["OMP_NUM_THREADS"] = "2"
os.environ["HF_HUB_OFFLINE"] = "1"

from faster_whisper import WhisperModel

ROOT = Path(__file__).resolve().parent
MODEL_CACHE = ROOT / "whisper-models"

MAX_AUDIO_BYTES = 768000

def load_model():

    return WhisperModel(
        "base",
        device="cpu",
        compute_type="int8",
        cpu_threads=2,
        num_workers=1,
        download_root=str(MODEL_CACHE),
        local_files_only=True
    )

def recognize(model, audio):

    segments, info = model.transcribe(
        audio,
        language="pt",
        task="transcribe",
        beam_size=3,
        temperature=0.0,
        condition_on_previous_text=False,
        vad_filter=False,
        without_timestamps=True,
        no_speech_threshold=0.6
    )

    return " ".join(
        segment.text.strip()
        for segment in segments
    ).strip()

def prepare():

    started = time.perf_counter()

    model = load_model()

    test_file = ROOT / "test.wav"

    if test_file.is_file():

        text = recognize(model, str(test_file))

        print(json.dumps({
            "success": True,
            "engine": "faster-whisper",
            "text": text,
            "seconds": round(
                time.perf_counter() - started, 2
            )
        }, ensure_ascii=True))

    else:

        print("Whisper model initialized.")

def main():

    started = time.perf_counter()

    pcm = sys.stdin.buffer.read(MAX_AUDIO_BYTES + 1)

    if not pcm:
        raise ValueError("Empty audio")

    if len(pcm) > MAX_AUDIO_BYTES:
        raise ValueError("Audio too long")

    if len(pcm) % 2:
        raise ValueError("Invalid PCM")

    # Audio remains in memory.

    audio = io.BytesIO()

    with wave.open(audio, "wb") as wav:

        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(48000)
        wav.writeframes(pcm)

    audio.seek(0)

    load_started = time.perf_counter()
    model = load_model()
    load_seconds = time.perf_counter() - load_started

    text = recognize(model, audio)

    print(json.dumps({
        "success": True,
        "text": text,
        "engine": "faster-whisper",
        "audio_seconds": round(len(pcm) / 96000, 2),
        "model_load_seconds": round(load_seconds, 2),
        "processing_seconds": round(
            time.perf_counter() - started, 2
        )
    }, ensure_ascii=True), flush=True)

if __name__ == "__main__":

    try:

        if "--prepare" in sys.argv:
            prepare()
        else:
            main()

    except Exception as error:

        traceback.print_exc(file=sys.stderr)

        print(json.dumps({
            "success": False,
            "error": str(error)
        }), flush=True)

        sys.exit(1)