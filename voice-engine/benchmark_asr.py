"""Offline ASR-only benchmark of the same framed worker used in Minecraft.
Use only authorized/appropriately licensed clips. No download, alignment, echo,
voice learning, world access, or transcript output. See docs/ASR-VALIDATION.md.
"""
import argparse
import csv
import json
import os
from pathlib import Path
import re
import struct
import subprocess
import sys
import unicodedata
import wave

ROOT = Path(__file__).resolve().parent
REJECTED = {"NO_SEGMENTS", "NO_SPEECH", "LOW_CONFIDENCE", "BLANK_TEXT"}

def tokens(text):
    return re.findall(r"[^\W\d_]+|\d+", unicodedata.normalize("NFC", text).casefold())

def distance(ref, hyp):
    row = list(range(len(hyp) + 1))
    for i, a in enumerate(ref, 1):
        new = [i]
        for j, b in enumerate(hyp, 1):
            new.append(min(row[j] + 1, new[-1] + 1, row[j-1] + (a != b)))
        row = new
    return row[-1]

def read_clip(path):
    with wave.open(str(path), "rb") as f:
        if (f.getnchannels(), f.getsampwidth(), f.getframerate(), f.getcomptype()) != (1, 2, 16000, "NONE"):
            raise ValueError("Use WAV PCM mono 16-bit, 16000 Hz.")
        n = f.getnframes()
        if not 3200 <= n <= 96000:
            raise ValueError("Clip duration must be 0.2–6 seconds.")
        pcm = f.readframes(n)
        if len(pcm) != n * 2:
            raise ValueError("Truncated WAV")
        return pcm

def summarize(cases, responses):
    groups = {}
    for (group, reference), answer in zip(cases, responses, strict=True):
        metrics = groups.setdefault(group, dict(clips=0, reference_words=0, errors=0,
            missed_speech=0, false_speech=0, silence_clips=0, worker_errors=0,
            failed_reference_words=0, failed_silence_clips=0))
        metrics["clips"] += 1
        ref = tokens(reference)
        if not isinstance(answer, dict) or answer.get("ok") is not True or not isinstance(answer.get("text"), str):
            metrics["worker_errors"] += 1
            metrics["failed_reference_words"] += len(ref)
            metrics["failed_silence_clips"] += not ref
            continue
        hyp = [] if answer.get("reason") in REJECTED else tokens(answer["text"])
        if not ref:
            metrics["silence_clips"] += 1
            metrics["false_speech"] += bool(hyp)
            continue
        metrics["reference_words"] += len(ref)
        metrics["errors"] += distance(ref, hyp)
        metrics["missed_speech"] += not hyp
    for m in groups.values():
        m["wer_percent"] = round(100*m["errors"]/m["reference_words"], 2) if m["reference_words"] else None
        denominator=m["reference_words"]+m["failed_reference_words"]
        m["wer_including_failures_percent"]=round(100*(m["errors"]+m["failed_reference_words"])/denominator,2) if denominator else None
        m["coverage_percent"]=round(100*(m["clips"]-m["worker_errors"])/m["clips"],2)
    return groups

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--recognizer", choices=["whisper-base","whisper-small","parakeet"], required=True)
    args = parser.parse_args()
    frames, cases = [], []
    with args.manifest.open(encoding="utf-8-sig", newline="") as f:
        reader = csv.DictReader(f)
        if not {"path","group","reference"}.issubset(reader.fieldnames or []):
            raise ValueError("Expected path,group,reference columns")
        for row in reader:
            if len(cases) >= 100:
                raise ValueError("At most 100 clips per run")
            group = row["group"]
            if not re.fullmatch(r"[a-zA-Z0-9_-]{1,24}",group):
                raise ValueError("Use anonymous group labels")
            reference = row["reference"] or ""
            if len(reference) > 240:
                raise ValueError("Reference too long")
            clip = (args.manifest.parent / row["path"]).resolve()
            pcm = read_clip(clip)
            frames.append(struct.pack(">I",len(pcm))+pcm)  # alignment flag always off
            cases.append((group, reference))
    if not cases:
        raise ValueError("Manifest is empty")
    parakeet = args.recognizer == "parakeet"
    env = dict(os.environ, HF_HUB_OFFLINE="1", HF_HUB_DISABLE_TELEMETRY="1",
        WTY_WHISPER_MODEL="small" if args.recognizer=="whisper-small" else "base")
    worker = ROOT / ("parakeet_worker.py" if parakeet else "language_worker.py")
    # Execute using the caller's model-specific Python environment; no setup/download.
    result = subprocess.run([sys.executable,"-B",str(worker)], input=b"".join(frames),
        capture_output=True,env=env,timeout=60+45*len(cases),check=False)
    if result.returncode or len(result.stdout)>4096*len(cases):
        raise RuntimeError("Worker unavailable or response invalid; check local model setup.")
    answers = [json.loads(line) for line in result.stdout.splitlines()]
    if len(answers)!=len(cases):
        raise RuntimeError("Worker returned an unexpected number of results.")
    report = summarize(cases,answers)
    print(json.dumps({"recognizer":args.recognizer,"groups":report},indent=2))
    if any(m["worker_errors"] for m in report.values()):
        raise SystemExit(2)

if __name__ == "__main__":
    main()
