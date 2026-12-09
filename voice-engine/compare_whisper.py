"""Compare offline Whisper models through the actual Reborn language worker.

Default: synthetic PT-BR fixtures generated in RAM using eSpeak NG.
Optional: --manifest with explicitly selected local audio files and references.
No microphone capture, network, audio export, or persistent benchmark data.
"""
import argparse
import io
import json
import re
import shutil
import subprocess
import time
import unicodedata
from pathlib import Path

import numpy as np
from language_worker import infer

ROOT = Path(__file__).resolve().parent
FIXTURES = (
    ("normal", "Vem aqui.", 165),
    ("normal_2", "Vem cá.", 165),
    ("colloquial", "Mano, se liga.", 185),
    ("question", "Que negócio é esse?", 175),
    ("description", "Tem uma vila ali.", 175),
    ("fast", "Pera aí que eu já volto.", 225),
    ("object", "Olha a casa.", 175),
    ("warning", "Cuidado com o creeper.", 180),
    ("wait", "Espera um pouco.", 175),
    ("discovery", "Achei uma caverna.", 175),
)


def words(text):
    return re.findall(r"[^\W\d_]+", unicodedata.normalize("NFC", text).casefold())


def edit_distance(a, b):
    row = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        next_row = [i]
        for j, y in enumerate(b, 1):
            next_row.append(min(row[j] + 1, next_row[-1] + 1, row[j-1] + (x != y)))
        row = next_row
    return row[-1]


def pcm_from_audio(source):
    from faster_whisper.audio import decode_audio
    audio = decode_audio(source, sampling_rate=16000)
    if not 3200 <= len(audio) <= 96000:
        raise ValueError("Each sample must be 0.2 to 6 seconds; no truncation.")
    if not np.isfinite(audio).all():
        raise ValueError("Non-finite audio.")
    return np.rint(np.clip(audio, -1.0, 32767 / 32768) * 32768).astype("<i2").tobytes()


def synthetic_samples():
    executable = shutil.which("espeak-ng")
    if not executable:
        raise RuntimeError("eSpeak NG not found on PATH; install it or use --manifest.")
    samples = []
    for label, expected, speed in FIXTURES:
        wav = subprocess.run([executable, "-v", "pt-br", "-s", str(speed),
                              "--stdout", expected],
                             capture_output=True, check=True, timeout=15).stdout
        samples.append((label, expected, pcm_from_audio(io.BytesIO(wav))))
    samples.append(("silence", "", bytes(16000 * 2 * 2)))
    rng = np.random.default_rng(42)
    noise = rng.integers(-100, 101, 32000, dtype=np.int16).astype("<i2")
    samples.append(("quiet_noise", "", noise.tobytes()))
    return samples


def local_samples(manifest):
    # The caller deliberately selects their own non-sensitive clips.
    # Resolve paths relative to the supplied manifest, not to the repository.
    if manifest.stat().st_size > 65536:
        raise ValueError("Manifest too large.")
    entries = json.loads(manifest.read_text(encoding="utf-8-sig"))
    if not isinstance(entries, list) or not 1 <= len(entries) <= 40:
        raise ValueError("Provide 1 to 40 entries.")
    samples = []
    for i, entry in enumerate(entries, 1):
        expected = entry["expected"]
        if not isinstance(expected, str) or len(expected) > 240:
            raise ValueError("Expected transcript must be a short string.")
        path = (manifest.parent / entry["file"]).resolve()
        if not path.is_file() or path.stat().st_size > 20 * 1024 * 1024:
            raise ValueError("Audio file missing or exceeds 20 MiB.")
        # Read local bytes only; do not allow a media playlist to fetch other files.
        if path.suffix.lower() not in {".wav", ".m4a", ".mp3", ".flac", ".ogg"}:
            raise ValueError("Unsupported audio extension.")
        samples.append((f"local_{i}", expected, pcm_from_audio(io.BytesIO(path.read_bytes()))))
    return samples


def measure(model, samples, show_text=False):
    speech = correct = accepted = errors = total_words = silent = false_speech = 0
    elapsed_total = 0.0
    rows = []
    for label, expected, pcm in samples:
        started = time.perf_counter()
        result = infer(model, pcm, True)
        elapsed = time.perf_counter() - started
        elapsed_total += elapsed
        ref, hyp = words(expected), words(result["text"])
        if ref:
            speech += 1
            correct += ref == hyp
            accepted += bool(hyp)
            errors += edit_distance(ref, hyp)
            total_words += len(ref)
        else:
            silent += 1
            false_speech += bool(hyp)
        audio = np.frombuffer(pcm, dtype="<i2").astype(np.int32)
        row = {"case": label, "seconds": round(len(audio)/16000, 3),
               "recognition_seconds": round(elapsed, 3),
               "reason": result["reason"], "rms": result["rms"],
               "peak": int(np.max(np.abs(audio))),
               "clipped_samples": int(np.count_nonzero(np.abs(audio) >= 32767)),
               "exact_match": ref == hyp, "word_errors": edit_distance(ref, hyp),
               "reference_words": len(ref), "proposed_spans": len(result["spans"]),
               "strict_segments": result["strict"]}
        # Private samples never print transcripts, paths or audio.
        if show_text:
            row.update(expected=expected, recognized=result["text"])
        rows.append(row)
    return {"speech_cases": speech, "exact_phrases": correct,
            "accepted_speech": accepted,
            "word_error_rate_pct": round(100 * errors / total_words, 2) if total_words else None,
            "silence_cases": silent, "false_speech_on_silence": false_speech,
            "mean_recognition_seconds": round(elapsed_total / len(samples), 3),
            "cases": rows}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--models", nargs="+", choices=["base", "small"], default=["base", "small"])
    parser.add_argument("--manifest", type=Path, help="Optional local JSON list of file/expected pairs.")
    args = parser.parse_args()
    from faster_whisper import WhisperModel
    samples = local_samples(args.manifest) if args.manifest else synthetic_samples()
    report = {"source": "local_selected_audio" if args.manifest else "synthetic_pt_br",
              "notes": ["Same 16 kHz PCM and live worker configuration for both models.",
                        "Proposed spans are counts, not proof of correct alignment.",
                        "Synthetic speech does not establish real microphone accuracy."]}
    for name in dict.fromkeys(args.models):
        started = time.perf_counter()
        model = WhisperModel(name, device="cpu", compute_type="int8", cpu_threads=2,
                             num_workers=1, download_root=str(ROOT / "whisper-models"),
                             local_files_only=True)
        load_seconds = round(time.perf_counter() - started, 3)
        report[name] = measure(model, samples, show_text=args.manifest is None)
        report[name]["load_seconds"] = load_seconds
        del model
    print(json.dumps(report, ensure_ascii=True, indent=2))


if __name__ == "__main__":
    main()
