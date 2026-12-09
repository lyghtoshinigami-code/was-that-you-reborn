"""Offline diagnostic: decoder errors versus Reborn filtering and alignment.

Synthetic fixtures by default; --manifest accepts explicitly selected local
audio. Private transcripts and audio are never printed, written or uploaded.
Does not change the game's recognition configuration.
"""
import argparse
import json
import time
from pathlib import Path

import numpy as np
from compare_whisper import ROOT, synthetic_samples, local_samples, words, edit_distance
from language_worker import infer, text_segment, strict_segment


class DecoderProbe:
    def __init__(self, model, text_only=False):
        self.model = model
        self.text_only = text_only
        self.segments = []

    def transcribe(self, audio, **options):
        if self.text_only:
            options.update(without_timestamps=True, word_timestamps=False)
        segments, info = self.model.transcribe(audio, **options)
        self.segments = list(segments)
        return iter(self.segments), info


def inspect_case(model, label, expected, pcm, mode, public):
    probe = DecoderProbe(model, text_only=mode == "text_only")
    start = time.perf_counter()
    result = infer(probe, pcm, mode == "aligned")
    elapsed = time.perf_counter() - start
    raw = " ".join(s.text.strip() for s in probe.segments)
    ref, before, after = words(expected), words(raw), words(result["text"])
    data = np.frombuffer(pcm, dtype="<i2").astype(np.float32)
    centered = data - data.mean()
    rms = float(np.sqrt(np.mean(centered ** 2)))
    peak = float(np.max(np.abs(centered)))
    # Candidate silence gate, diagnostic only. Never discard quiet speech in live code
    # based on this experiment alone.
    gate = rms < 100 and peak < 350
    row = {
        "case": label, "seconds": round(elapsed, 3), "input_rms": round(rms, 1),
        "input_peak": round(peak, 1), "candidate_quiet_gate": bool(gate),
        "reference_words": len(ref), "raw_word_errors": edit_distance(ref, before),
        "filtered_word_errors": edit_distance(ref, after),
        "raw_exact": ref == before, "filtered_exact": ref == after,
        "raw_nonempty": bool(before), "filtered_nonempty": bool(after),
        "reason": result["reason"], "proposed_spans": len(result["spans"]),
        "segments": [
            {"logprob": round(float(s.avg_logprob), 3),
             "no_speech": round(float(s.no_speech_prob), 3),
             "compression": round(float(s.compression_ratio), 3),
             "text_filter_pass": bool(text_segment(s)),
             "strict_pass": bool(strict_segment(s))}
            for s in probe.segments
        ],
    }
    if public:
        row.update(expected=expected, raw=raw, filtered=result["text"])
    return row


def summarize(rows):
    speech = [r for r in rows if r["reference_words"]]
    silence = [r for r in rows if not r["reference_words"]]
    n = sum(r["reference_words"] for r in speech)
    return {
        "speech_cases": len(speech),
        "raw_exact_phrases": sum(r["raw_exact"] for r in speech),
        "filtered_exact_phrases": sum(r["filtered_exact"] for r in speech),
        "raw_word_error_pct": round(100 * sum(r["raw_word_errors"] for r in speech) / n, 2) if n else None,
        "filtered_word_error_pct": round(100 * sum(r["filtered_word_errors"] for r in speech) / n, 2) if n else None,
        "correct_raw_lost_to_filter": sum(r["raw_exact"] and not r["filtered_exact"] for r in speech),
        "raw_false_speech": sum(r["raw_nonempty"] for r in silence),
        "filtered_false_speech": sum(r["filtered_nonempty"] for r in silence),
        "quiet_gate_would_reject_speech": sum(r["candidate_quiet_gate"] for r in speech),
        "quiet_gate_would_skip_silence": sum(r["candidate_quiet_gate"] for r in silence),
        "mean_speech_seconds": round(sum(r["seconds"] for r in speech) / len(speech), 3) if speech else None,
        "proposed_spans": sum(r["proposed_spans"] for r in rows),
        "cases": rows,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", choices=("base", "small"), default="base")
    parser.add_argument("--manifest", type=Path)
    args = parser.parse_args()
    from faster_whisper import WhisperModel
    if args.manifest:
        samples = local_samples(args.manifest)
    else:
        selected = {"normal", "normal_2", "colloquial", "fast", "discovery", "silence", "quiet_noise"}
        samples = [s for s in synthetic_samples() if s[0] in selected]
    model = WhisperModel(args.model, device="cpu", compute_type="int8",
                         cpu_threads=2, num_workers=1,
                         download_root=str(ROOT / "whisper-models"), local_files_only=True)
    report = {"model": args.model, "source": "local_selected_audio" if args.manifest else "synthetic_pt_br",
              "notes": ["Raw means before Reborn filters, not before Whisper's own decoding.",
                        "Quiet gate is measured, not applied. No live settings changed.",
                        "Synthetic speech cannot establish microphone accuracy."]}
    for mode in ("aligned", "no_alignment", "text_only"):
        rows = [inspect_case(model, label, expected, pcm, mode, args.manifest is None)
                for label, expected, pcm in samples]
        report[mode] = summarize(rows)
    print(json.dumps(report, ensure_ascii=True, indent=2))


if __name__ == "__main__":
    main()
