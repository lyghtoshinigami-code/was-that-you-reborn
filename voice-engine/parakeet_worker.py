"""Offline Parakeet recognition with optional aggregate token timing diagnostics."""
import argparse
import json
import math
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
            stamps = [float(t) for t in stamps]
            if (len(stamps) > 200 or
                    any(not math.isfinite(t) or t < 0 or t > duration + 0.08 for t in stamps) or
                    any(a > b for a, b in zip(stamps, stamps[1:]))):
                raise ValueError("invalid timing")
            valid += 1
            tokens += len(stamps)
        except (AttributeError, TypeError, ValueError, OverflowError):
            invalid += 1
    return {"timing_valid_segments": valid, "timing_invalid_segments": invalid,
            "timing_tokens": min(tokens, 200)}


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
        result.update(timing_diagnostics(segments, len(audio) / 16000))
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
            if timing and timed is not None:
                result = infer(timed, pcm, timing=True)
                result["timing_mode"] = 1
            else:
                result = infer(model, pcm)
                if timing:
                    result["timing_mode"] = 2
            print(json.dumps(result, ensure_ascii=True), flush=True)
        except Exception:
            print('{"ok":false,"text":""}', flush=True)


if __name__ == "__main__":
    main()
