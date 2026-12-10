"""Offline Parakeet recognition with optional aggregate token timing diagnostics."""
import argparse
import json
import math
import re
import unicodedata
import time
import os
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MODEL = ROOT / "whisper-models" / "parakeet-ptbr-30s-int8"
VAD = ROOT / "whisper-models" / "silero-wty"
os.environ["HF_HUB_DISABLE_TELEMETRY"] = "1"


def load(setup=False):
    os.environ["HF_HUB_OFFLINE"] = "0" if setup else "1"
    import onnxruntime as ort
    import onnx_asr
    opts = ort.SessionOptions()
    opts.intra_op_num_threads = 2
    opts.inter_op_num_threads = 1
    if not setup and not VAD.is_dir():
        raise RuntimeError("Run --setup-vad first.")
    vad = onnx_asr.load_vad("silero", str(VAD), providers=["CPUExecutionProvider"],
                           sess_options=opts)
    model = onnx_asr.load_model("nemo-conformer-tdt", str(MODEL), quantization="int8",
                               providers=["CPUExecutionProvider"], sess_options=opts)
    return model.with_vad(vad, threshold=0.7, min_speech_duration_ms=180,
                          speech_pad_ms=200)


def response(text="", reason="NO_SPEECH", rms=0, segments=0):
    return {"ok": True, "text": text, "reason": reason, "rms": rms,
            "segments": segments, "strict": 0, "spans": [], "aligned": 0,
            "timed_words": 0, "confident_words": 0}


def timing_diagnostics(segments, duration):
    """Check timing metadata only. Token timestamps are not verified word boundaries."""
    valid = invalid = tokens = 0
    for segment in segments:
        if not segment.text.strip():
            continue
        try:
            stamps = segment.timestamps
            pieces = segment.tokens
            if stamps is None or pieces is None or not len(stamps) or len(stamps) != len(pieces):
                raise ValueError("missing or inconsistent timing")
            # v0.12 reports timestamps relative to the VAD segment.
            start, end = float(segment.start), float(segment.end)
            if not (math.isfinite(start) and math.isfinite(end) and
                    0 <= start < end <= duration + 0.08):
                raise ValueError("invalid segment bounds")
            stamps = [float(t) for t in stamps]
            if (len(stamps) > 200 or
                    any(not math.isfinite(t) or t < 0 or t > end - start + 0.08 for t in stamps) or
                    any(a > b for a, b in zip(stamps, stamps[1:]))):
                raise ValueError("invalid timing")
            valid += 1
            tokens += len(stamps)
        except (AttributeError, TypeError, ValueError, OverflowError):
            invalid += 1
    return {"timing_valid_segments": valid, "timing_invalid_segments": invalid,
            "timing_tokens": min(tokens, 200)}


def isolated_candidate(segments, sample_count, diagnostic):
    """Accept at most one naturally separate whole-word VAD interval per clip.
    A clip may contain multiple speech intervals; multiword intervals remain
    text-only. This is not token slicing or continuous-speech voice synthesis.
    """
    if not diagnostic["timing_valid_segments"]:
        return []
    duration = sample_count / 16000
    for segment in segments:
        word = segment.text.strip().strip(".,!?").strip().lower()
        if not word.isalpha() or len(word) > 24:
            continue
        if timing_diagnostics([segment], duration)["timing_valid_segments"] != 1:
            continue
        start = max(0, round(float(segment.start) * 16000))
        end = min(sample_count, round(float(segment.end) * 16000))
        if not 1280 <= end - start <= 24000:
            continue
        # Reject overlapping VAD intervals, including malformed neighbor bounds.
        separate = True
        for other in segments:
            if other is segment:
                continue
            try:
                a, b = float(other.start), float(other.end)
                if not (math.isfinite(a) and math.isfinite(b) and 0 <= a < b <= duration + 0.08):
                    separate = False
                    break
                if a < end / 16000 and b > start / 16000:
                    separate = False
                    break
            except (AttributeError, TypeError, ValueError, OverflowError):
                separate = False
                break
        if separate:
            return [{"word": word, "start": start, "end": end}]
    return []


# A finite vocabulary for the labeled private creature-effect test. No arbitrary
# sentences or third-party speaker synthesis. Token times are approximate.
NATIVE_TEST_WORDS = frozenset(["quero","preciso","tento","entender","compreender","conhecer","explorar","examinar","observar","ver","olhar","saber","pensar","ainda","não","entendo","compreendo","conheço","sei","entendi","agora","bem","melhor","este","esta","lugar","ambiente","região","espaço","subterrâneo","subterrânea"])
WORD_RE = re.compile(r"[^\W\d_]+", re.UNICODE)


def continuous_candidates(segments, sample_count):
    """Conservative candidates for an audible artificial montage.
    Match token spelling to the transcript before consulting approximate times.
    Reject ambiguous metadata; do not claim acoustic word alignment.
    """
    candidates = []
    duration = sample_count / 16000
    last_end = 0
    for segment in segments:
        if timing_diagnostics([segment], duration)["timing_valid_segments"] != 1:
            continue
        pieces = [unicodedata.normalize("NFC", str(t).replace("▁", " "))
                  for t in segment.tokens]
        if any("<" in piece or ">" in piece for piece in pieces):
            continue
        joined = "".join(pieces)
        spans = list(WORD_RE.finditer(joined))
        expected = WORD_RE.findall(unicodedata.normalize("NFC", segment.text))
        if len(spans) < 2 or [m.group().lower() for m in spans] != [w.lower() for w in expected]:
            continue
        # Map spelling ranges to token indexes. A piece that straddles words
        # cannot establish a separate candidate boundary.
        owners = [i for i, piece in enumerate(pieces) for _ in piece]
        first = [owners[m.start()] for m in spans]
        last = [owners[m.end()-1] for m in spans]
        stamps = [float(t) for t in segment.timestamps]
        base, limit = float(segment.start), float(segment.end)
        for i, match in enumerate(spans):
            word = match.group().lower()
            if word not in NATIVE_TEST_WORDS:
                continue
            if i and last[i-1] >= first[i]:
                continue
            if i+1 < len(spans) and last[i] >= first[i+1]:
                continue
            begin = base + stamps[first[i]]
            # Adjacent token times are only an estimate; omit the final word
            # unless punctuation supplies a later timestamp inside the interval.
            if i+1 < len(spans):
                finish = base + stamps[first[i+1]]
            elif last[i]+1 < len(stamps):
                finish = base + stamps[last[i]+1]
            else:
                continue
            if not (begin <= base + stamps[last[i]] < finish <= limit):
                continue
            start, end = round(begin*16000), min(sample_count, round(finish*16000))
            if start < last_end or not 1280 <= end-start <= 24000:
                continue
            candidates.append({"word":word,"start":start,"end":end})
            last_end = end
            if len(candidates) == 8:
                return candidates
    return candidates


def infer(model, pcm, timing=False):
    import numpy as np
    from language_worker import foreign_hallucination
    audio = np.frombuffer(pcm, dtype="<i2").astype(np.float32) / 32768
    audio -= audio.mean()
    rms = round(float(np.sqrt(np.mean(audio * audio))) * 32768)
    if rms < 100 and float(np.max(np.abs(audio))) * 32768 < 350:
        return response(rms=rms)
    segments = list(model.recognize(audio, sample_rate=16000))
    text = " ".join(s.text.strip() for s in segments).strip()
    if not text:
        return response(rms=rms, segments=len(segments))
    if len(text) > 240 or foreign_hallucination(text):
        return response(reason="LOW_CONFIDENCE", rms=rms, segments=len(segments))
    result = response(text, "ACCEPTED", rms, len(segments))
    if timing:
        diagnostic = timing_diagnostics(segments, len(audio) / 16000)
        result.update(diagnostic)
        isolated = isolated_candidate(segments, len(audio), diagnostic)
        # Keep whole isolated intervals on their existing path. Continuous
        # candidates are deliberately separate, approximate and test-only.
        continuous = [] if isolated else continuous_candidates(segments, len(audio))
        result["spans"] = isolated or continuous
        result["isolated_candidates"] = len(isolated)
        result["continuous_candidates"] = len(continuous)
        result["single_word_segments"] = sum(
            1 for s in segments
            if s.text.strip().strip(".,!?").strip().isalpha()
        )
    return result


def recognize_request(model, timed, pcm, timing):
    """A timing failure must not disable ordinary recognition."""
    started = time.perf_counter()
    mode = 0
    if timing and timed is not None:
        try:
            result = infer(timed, pcm, timing=True)
            mode = 1
        except Exception:
            result = infer(model, pcm)
            mode = 3
    else:
        result = infer(model, pcm)
        if timing:
            mode = 2
    result["timing_mode"] = mode
    result["inference_ms"] = round((time.perf_counter() - started) * 1000)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--setup-vad", action="store_true")
    args = parser.parse_args()
    model = load(args.setup_vad)
    if args.setup_vad:
        import numpy as np
        # Exercise actual inference on a fixture; no microphone use.
        if list(model.recognize(np.zeros(32000, dtype=np.float32), sample_rate=16000)):
            raise RuntimeError("VAD did not reject the zero signal")
        print("PARAKEET VAD OK")
        return
    # Adapter shares the loaded model; no second ASR model is created.
    timed = None
    timing_checked = False
    while True:
        header = sys.stdin.buffer.read(4)
        if not header:
            return
        if len(header) != 4:
            return
        flags = struct.unpack(">I", header)[0]
        timing = bool(flags & 0x80000000)
        size = flags & 0x7fffffff
        if not 6400 <= size <= 192000 or size % 2:
            return
        pcm = sys.stdin.buffer.read(size)
        if len(pcm) != size:
            return
        try:
            if timing and not timing_checked:
                timing_checked = True
                try:
                    timed = model.with_timestamps()
                except (AttributeError, TypeError, NotImplementedError):
                    timed = None
            result = recognize_request(model, timed, pcm, timing)
            if result["timing_mode"] == 3:
                timed = None  # no repeated double inference until a worker restart
            print(json.dumps(result, ensure_ascii=True), flush=True)
        except Exception:
            print('{"ok":false,"text":""}', flush=True)


if __name__ == "__main__":
    main()
