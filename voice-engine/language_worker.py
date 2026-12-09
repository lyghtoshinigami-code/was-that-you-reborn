"""Local-only, framed 16 kHz PCM input; one model per authorized session."""
import os
import sys
import json
import math
import re
import struct
from pathlib import Path

os.environ["HF_HUB_OFFLINE"] = "1"
os.environ["HF_HUB_DISABLE_TELEMETRY"] = "1"
os.environ["OMP_NUM_THREADS"] = "2"

def send(value):
    print(json.dumps(value, ensure_ascii=True), flush=True)

def prepare_audio(pcm):
    import numpy as np
    audio = np.frombuffer(pcm, dtype="<i2").astype(np.float32) / 32768.0
    audio -= np.mean(audio)
    rms = float(np.sqrt(np.mean(audio * audio)))
    peak = float(np.max(np.abs(audio)))
    # Bounded gain for quiet speech; no amplification of near silence.
    gain = min(4.0, 0.075 / max(rms, 1e-8), 0.95 / max(peak, 1e-8))
    if rms >= 0.003 and gain > 1.0:
        audio *= gain
    # Preserve all original sample offsets; extra trailing silence is not recorded.
    return np.pad(audio, (0, 3200)), round(rms * 32768), len(audio)

def strict_segment(segment):
    return (segment.avg_logprob >= -0.8 and segment.no_speech_prob <= 0.45
            and segment.compression_ratio <= 2.4)

# Conservative rejection of common non-Portuguese short hallucinations.
# This is not general language identification: preserve unfamiliar PT-BR words.
ENGLISH_FILLERS = {"oh", "uh", "um", "well", "yeah", "okay"}
ENGLISH_HALLUCINATIONS = {
    ("thank", "you"), ("thanks", "for", "watching"), ("thank", "you", "for", "watching"),
    ("see", "you"), ("you", "know"), ("subscribe", "to", "the", "channel"),
    ("hello", "everyone"), ("good", "bye"),
}

def foreign_hallucination(text):
    tokens = re.findall(r"[^\W\d_]+", text.casefold())
    while tokens and tokens[0] in ENGLISH_FILLERS:
        tokens.pop(0)
    return tuple(tokens) in ENGLISH_HALLUCINATIONS

def text_segment(segment):
    if foreign_hallucination(segment.text):
        return False
    # Admit a slightly weaker language-model score only with strong speech evidence.
    # Fragment alignment keeps the original, stricter segment and word requirements.
    return strict_segment(segment) or (
        segment.avg_logprob >= -1.0 and segment.no_speech_prob <= 0.20
        and segment.compression_ratio <= 2.4)

def infer(model, pcm, align):
    audio, rms, original_length = prepare_audio(pcm)
    # Keep decoder settings identical with or without fragment consent.
    # Word offsets only come from the optional alignment pass on this PCM.
    segments, _ = model.transcribe(audio, language="pt", task="transcribe",
            beam_size=3, temperature=0.0, condition_on_previous_text=False,
            vad_filter=False, without_timestamps=False, word_timestamps=align,
            no_speech_threshold=0.6)
    segments = list(segments)
    reliable = [s for s in segments if text_segment(s)]
    strict = [s for s in reliable if strict_segment(s)]
    text = " ".join(s.text.strip() for s in reliable)[:240]
    spans = []
    timed_words = confident_words = 0
    if align:
        for segment in strict:
            for word in segment.words or []:
                if word.start is None or word.end is None or not (math.isfinite(word.start) and math.isfinite(word.end)):
                    continue
                timed_words += 1
                if not word.probability >= 0.85:
                    continue
                confident_words += 1
                start = max(0, round(word.start * 16000))
                end = min(original_length, round(word.end * 16000))
                if 1280 <= end - start <= 24000 and len(spans) < 20:
                    spans.append({"word": word.word.strip(), "start": start, "end": end})
    reason = "ACCEPTED" if text else (
        "NO_SEGMENTS" if not segments else
        "NO_SPEECH" if all(s.no_speech_prob > 0.45 for s in segments) else
        "LOW_CONFIDENCE" if not reliable else "BLANK_TEXT")
    return {"ok": True, "text": text, "spans": spans, "reason": reason, "rms": rms,
            "segments": len(segments), "strict": len(strict), "aligned": len(spans),
            "timed_words": timed_words, "confident_words": confident_words}


def main():
    from faster_whisper import WhisperModel
    model_name = os.environ.get("WTY_WHISPER_MODEL", "base")
    if model_name not in {"base", "small"}:
        raise ValueError("unsupported local model")
    model = WhisperModel(model_name, device="cpu", compute_type="int8",
                         cpu_threads=2, num_workers=1,
                         download_root=str(Path(__file__).parent / "whisper-models"),
                         local_files_only=True)
    while True:
        header = sys.stdin.buffer.read(4)
        if len(header) != 4:
            return
        frame = struct.unpack(">I", header)[0]
        align = bool(frame & 0x80000000)
        size = frame & 0x7fffffff
        if not 6400 <= size <= 192000 or size % 2:
            return
        pcm = sys.stdin.buffer.read(size)
        if len(pcm) != size:
            return
        try:
            send(infer(model, pcm, align))
        except Exception:
            send({"ok": False, "text": ""})

if __name__ == "__main__":
    try:
        main()
    except Exception:
        # Never write audio or recognized content to logs.
        send({"ok": False, "text": ""})
        sys.exit(1)
