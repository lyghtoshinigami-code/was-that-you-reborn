"""Experimental Parakeet PT-BR compatibility probe, no gameplay changes.

Run --setup once to download only the INT8 model. Subsequent runs are offline.
Synthetic speech is a runtime smoke test, not an accuracy benchmark.
No microphone capture or user audio.
"""
import argparse
import io
import json
import os
import shutil
import subprocess
import time
import wave
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MODEL = ROOT / "whisper-models" / "parakeet-ptbr-30s-int8"
REPO = "alefiury/parakeet-tdt-v3-ptBR-30s-onnx"
PHRASES = ("Vem aqui.", "Tem uma vila ali.", "Achei uma caverna.")


def synthesize(text):
    import numpy as np
    exe = shutil.which("espeak-ng")
    if not exe:
        raise RuntimeError("eSpeak NG not found on PATH.")
    wav = subprocess.run([exe, "-v", "pt-br", "-b", "1", "--stdin", "--stdout"],
                         input=text.encode("utf-8"), capture_output=True,
                         check=True, timeout=15).stdout
    with wave.open(io.BytesIO(wav), "rb") as stream:
        if stream.getnchannels() != 1 or stream.getsampwidth() != 2:
            raise ValueError("Unexpected synthetic audio format.")
        rate = stream.getframerate()
        # eSpeak streaming WAV headers can report a placeholder data size.
        data = stream.readframes(len(wav) // 2)
    return np.frombuffer(data, dtype="<i2").astype(np.float32) / 32768, rate


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--setup", action="store_true", help="Explicitly download INT8 model files.")
    parser.add_argument("--threads", type=int, choices=(1, 2, 4), default=2)
    args = parser.parse_args()
    os.environ["HF_HUB_DISABLE_TELEMETRY"] = "1"
    os.environ["HF_HUB_OFFLINE"] = "0" if args.setup else "1"
    if args.setup:
        from huggingface_hub import snapshot_download
        snapshot_download(repo_id=REPO, local_dir=str(MODEL),
                          allow_patterns=["*.int8.onnx", "nemo128.onnx", "vocab.txt", "config.json"])
    required = ["encoder-model.int8.onnx", "decoder_joint-model.int8.onnx", "config.json", "vocab.txt"]
    if not all((MODEL / item).is_file() for item in required):
        raise SystemExit("Model files missing: run once with --setup.")
    # Loading from the local directory must not use a remote model or code.
    os.environ["HF_HUB_OFFLINE"] = "1"
    import numpy as np
    import onnxruntime as ort
    import onnx_asr
    options = ort.SessionOptions()
    options.intra_op_num_threads = args.threads
    options.inter_op_num_threads = 1
    start = time.perf_counter()
    model = onnx_asr.load_model("nemo-conformer-tdt", str(MODEL), quantization="int8",
                               providers=["CPUExecutionProvider"], sess_options=options)
    report = {"source": "synthetic_smoke_only", "model": REPO,
              "runtime": ort.__version__, "threads": args.threads,
              "model_load_seconds": round(time.perf_counter() - start, 3),
              "cases": []}
    samples = [(phrase, *synthesize(phrase)) for phrase in PHRASES]
    samples.append(("", np.zeros(32000, dtype=np.float32), 16000))
    for expected, audio, rate in samples:
        start = time.perf_counter()
        result = model.recognize(audio, sample_rate=rate)
        elapsed = time.perf_counter() - start
        report["cases"].append({"expected": expected, "recognized": str(result),
                                "audio_seconds": round(len(audio) / rate, 3),
                                "recognition_seconds": round(elapsed, 3)})
    print(json.dumps(report, ensure_ascii=True, indent=2))


if __name__ == "__main__":
    main()
