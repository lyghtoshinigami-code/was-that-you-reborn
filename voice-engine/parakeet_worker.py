"""Experimental text-only Parakeet backend; explicit VAD setup, offline runtime."""
import argparse
import json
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


def infer(model, pcm):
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
    return response(text, "ACCEPTED", rms, len(segments))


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
    while True:
        header = sys.stdin.buffer.read(4)
        if not header:
            return
        if len(header) != 4:
            return
        size = struct.unpack(">I", header)[0] & 0x7fffffff
        if not 6400 <= size <= 192000 or size % 2:
            return
        pcm = sys.stdin.buffer.read(size)
        if len(pcm) != size:
            return
        try:
            print(json.dumps(infer(model, pcm), ensure_ascii=True), flush=True)
        except Exception:
            print('{"ok":false,"text":""}', flush=True)


if __name__ == "__main__":
    main()
