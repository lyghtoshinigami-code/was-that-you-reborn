"""Explicit local microphone comparison; audio stays in RAM, report is metrics only."""
import argparse
import json
import os
import struct
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MODELS = ROOT / "whisper-models"


def worker():
    os.environ["HF_HUB_OFFLINE"] = "1"
    os.environ["HF_HUB_DISABLE_TELEMETRY"] = "1"
    import numpy as np
    import onnxruntime as ort
    import onnx_asr
    opts = ort.SessionOptions()
    opts.intra_op_num_threads = 2
    opts.inter_op_num_threads = 1
    model = onnx_asr.load_model("nemo-conformer-tdt", str(MODELS / "parakeet-ptbr-30s-int8"),
                               quantization="int8", providers=["CPUExecutionProvider"],
                               sess_options=opts)
    print('{"ready":true}', flush=True)
    while True:
        header = sys.stdin.buffer.read(4)
        if not header:
            return
        if len(header) != 4:
            raise ValueError("Incomplete header")
        size = struct.unpack(">I", header)[0]
        if not 6400 <= size <= 192000 or size % 2:
            raise ValueError("Invalid frame")
        pcm = sys.stdin.buffer.read(size)
        if len(pcm) != size:
            raise ValueError("Incomplete PCM")
        audio = np.frombuffer(pcm, dtype="<i2").astype(np.float32) / 32768
        start = time.perf_counter()
        result = model.recognize(audio, sample_rate=16000)
        elapsed = time.perf_counter() - start
        if not isinstance(result, str):
            raise TypeError("Unexpected Parakeet result")
        print(json.dumps({"text": result, "seconds": elapsed}, ensure_ascii=True), flush=True)


def score(expected, text, seconds, case):
    from compare_whisper import words, edit_distance
    ref, hyp = words(expected), words(text)
    return {"case": case, "reference_words": len(ref), "word_errors": edit_distance(ref, hyp),
            "exact": ref == hyp, "nonempty": bool(hyp), "seconds": round(seconds, 3)}


def summarize(rows):
    speech = [r for r in rows if r["reference_words"]]
    silence = [r for r in rows if not r["reference_words"]]
    count = sum(r["reference_words"] for r in speech)
    return {"speech_cases": len(speech), "exact_phrases": sum(r["exact"] for r in speech),
            "word_error_rate_pct": round(100 * sum(r["word_errors"] for r in speech) / count, 2),
            "false_speech": sum(r["nonempty"] for r in silence), "silence_cases": len(silence),
            "mean_speech_seconds": round(sum(r["seconds"] for r in speech) / len(speech), 3),
            "cases": rows}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--worker", action="store_true", help=argparse.SUPPRESS)
    parser.add_argument("--device", type=int)
    parser.add_argument("--parakeet-only", action="store_true")
    args = parser.parse_args()
    if args.worker:
        worker()
        return
    from test_microphone import PHRASES, ask, record
    import sounddevice as sd
    exe = MODELS / "onnx-env" / ("Scripts/python.exe" if os.name == "nt" else "bin/python")
    if not exe.is_file():
        raise SystemExit("ONNX environment not found; finish the Parakeet setup first.")
    print("Teste local: somente sua própria voz e frases do teste, sem dados pessoais. "
          "Cada Enter inicia quatro segundos de gravação. Sem arquivos de áudio ou "
          "transcrições no relatório. Ctrl+C cancela.", file=sys.stderr, flush=True)
    if ask("Autorizar este teste? Digite SIM:") != "sim":
        return
    samples = []
    process = None
    try:
        for i, expected in enumerate(PHRASES, 1):
            while True:
                print(f"\n{i}/{len(PHRASES)}: {expected or 'Fique em silêncio.'}", file=sys.stderr)
                if ask("Enter para gravar; q para sair:") == "q":
                    return
                print("GRAVANDO AGORA", file=sys.stderr, flush=True)
                pcm = record(sd, args.device)
                choice = ask("Gravação encerrada. Enter para aceitar; r para repetir; q para sair:")
                if choice == "q":
                    return
                if choice == "r":
                    continue
                samples.append((expected, pcm))
                break
        print("Carregando Parakeet...", file=sys.stderr, flush=True)
        process = subprocess.Popen([str(exe), str(Path(__file__).resolve()), "--worker"],
                                   stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                   stderr=subprocess.DEVNULL)
        ready = json.loads(process.stdout.readline())
        if not ready.get("ready"):
            raise RuntimeError("Parakeet worker failed to start")
        rows = []
        for i, (expected, pcm) in enumerate(samples, 1):
            print(f"Parakeet {i}/{len(samples)}", file=sys.stderr, flush=True)
            process.stdin.write(struct.pack(">I", len(pcm)) + pcm)
            process.stdin.flush()
            result = json.loads(process.stdout.readline())
            rows.append(score(expected, result["text"], result["seconds"], i))
        process.stdin.close()
        process.wait(timeout=10)
        report = {"source": "explicit_local_microphone",
                  "notes": ["Identical PCM; Parakeet raw output versus filtered Whisper with alignment.",
                            "No transcripts or audio in report; not a game performance or alignment test."],
                  "parakeet": summarize(rows)}
        if not args.parakeet_only:
            from faster_whisper import WhisperModel
            from language_worker import infer
            print("Carregando Whisper Small...", file=sys.stderr, flush=True)
            model = WhisperModel("small", device="cpu", compute_type="int8",
                                 cpu_threads=2, num_workers=1,
                                 download_root=str(MODELS), local_files_only=True)
            rows = []
            for i, (expected, pcm) in enumerate(samples, 1):
                print(f"Whisper {i}/{len(samples)}", file=sys.stderr, flush=True)
                start = time.perf_counter()
                result = infer(model, pcm, True)
                rows.append(score(expected, result["text"], time.perf_counter() - start, i))
            report["whisper_small"] = summarize(rows)
        print(json.dumps(report, ensure_ascii=True, indent=2))
    finally:
        if process is not None and process.poll() is None:
            process.kill()
            process.wait()
        sd.stop()
        samples.clear()


if __name__ == "__main__":
    main()
