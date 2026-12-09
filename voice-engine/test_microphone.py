"""Explicit local microphone benchmark. No audio files, uploads or transcript output."""
import argparse
import io
import json
import sys
import wave

from compare_whisper import ROOT, pcm_from_audio
from diagnose_whisper import inspect_case, summarize

PHRASES = (
    "Vem aqui.", "Vem cá.", "Mano, se liga.", "Olha a casa.",
    "Que negócio é esse?", "Tem uma vila ali.", "Pera aí que eu já volto.",
    "Achei uma caverna.", "", "",
)


def record(sd, device):
    info = sd.query_devices(device, "input")
    rate = int(info["default_samplerate"])
    # Blocking acquisition for just four seconds, no background listener.
    audio = sd.rec(rate * 4, samplerate=rate, channels=1, dtype="int16",
                   device=device, blocking=True)
    try:
        with io.BytesIO() as buffer:
            with wave.open(buffer, "wb") as wav:
                wav.setnchannels(1)
                wav.setsampwidth(2)
                wav.setframerate(rate)
                wav.writeframes(audio.astype("<i2", copy=False).tobytes())
            buffer.seek(0)
            return pcm_from_audio(buffer)
    finally:
        audio.fill(0)


def ask(prompt):
    print(prompt, file=sys.stderr, flush=True)
    return input().strip().casefold()


class CandidateDecoder:
    """Benchmark-only configuration; live worker remains unchanged."""
    def __init__(self, model, fast=False):
        self.model = model
        self.fast = fast

    def transcribe(self, audio, **options):
        options.update(vad_filter=True, vad_parameters={
            "threshold": 0.5, "min_speech_duration_ms": 100,
            "min_silence_duration_ms": 300, "speech_pad_ms": 250,
        })
        if self.fast:
            options["beam_size"] = 1
        return self.model.transcribe(audio, **options)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", type=int)
    parser.add_argument("--optimize", action="store_true", help="Compare Small baseline, VAD, and VAD with beam 1.")
    parser.add_argument("--list-devices", action="store_true")
    args = parser.parse_args()
    import sounddevice as sd
    if args.list_devices:
        print(sd.query_devices())
        return
    print("Teste local: somente sua própria voz, frases do teste, sem dados pessoais.",
          file=sys.stderr)
    print("O microfone só grava 4 segundos após cada Enter. Áudio em RAM; "
          "relatório contém apenas métricas. Ctrl+C cancela.", file=sys.stderr)
    if ask("Autorizar este teste? Digite SIM:") != "sim":
        return
    samples = []
    try:
        for i, expected in enumerate(PHRASES, 1):
            while True:
                print(f"\n{i}/{len(PHRASES)}: {expected or 'Fique em silêncio.'}", file=sys.stderr)
                if ask("Enter para gravar, ou q para sair:") == "q":
                    return
                print("GRAVANDO AGORA", file=sys.stderr, flush=True)
                pcm = record(sd, args.device)
                print("Gravação encerrada.", file=sys.stderr)
                choice = ask("Enter para aceitar; r para repetir; q para sair:")
                if choice == "q":
                    return
                if choice == "r":
                    continue
                samples.append((f"case_{i}", expected, pcm))
                break
        from faster_whisper import WhisperModel
        report = {"source": "explicit_local_microphone", "cases": len(samples),
                  "notes": ["Same microphone PCM for both models.",
                            "No raw transcripts or recordings in this report.",
                            "No Simple Voice Chat capture or fragment accuracy validation."]}
        for name in (("small",) if args.optimize else ("base", "small")):
            print(f"Carregando {name}...", file=sys.stderr, flush=True)
            model = WhisperModel(name, device="cpu", compute_type="int8",
                                 cpu_threads=2, num_workers=1,
                                 download_root=str(ROOT / "whisper-models"),
                                 local_files_only=True)
            modes = [(name, model)]
            if args.optimize:
                modes += [("small_vad", CandidateDecoder(model)),
                          ("small_vad_fast", CandidateDecoder(model, fast=True))]
            for label, decoder in modes:
                print(f"Testando {label}...", file=sys.stderr, flush=True)
                rows = []
                for case, expected, pcm in samples:
                    print(f"  {case}/{len(samples)}", file=sys.stderr, flush=True)
                    rows.append(inspect_case(decoder, case, expected, pcm, "aligned", False))
                report[label] = summarize(rows)
            del modes, decoder, model
        print(json.dumps(report, ensure_ascii=True, indent=2))
    finally:
        sd.stop()
        samples.clear()


if __name__ == "__main__":
    main()
