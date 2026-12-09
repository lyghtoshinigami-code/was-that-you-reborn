import json
import sys
import wave
from pathlib import Path

from vosk import Model, KaldiRecognizer, SetLogLevel

SetLogLevel(-1)

ROOT = Path(__file__).resolve().parent
MODEL = ROOT / "vosk-model-small-pt-0.3"

def recognize(path):

    with wave.open(str(path), "rb") as audio:

        if (
            audio.getnchannels() != 1
            or audio.getsampwidth() != 2
            or audio.getcomptype() != "NONE"
        ):
            raise ValueError("Expected mono PCM 16-bit WAV")

        rate = audio.getframerate()

        if not 16000 <= rate <= 48000:
            raise ValueError("Unsupported sample rate")

        if audio.getnframes() > rate * 10:
            raise ValueError("Maximum audio duration: 10 seconds")

        model = Model(str(MODEL))
        recognizer = KaldiRecognizer(model, rate)

        parts = []

        while True:

            data = audio.readframes(4000)

            if not data:
                break

            if recognizer.AcceptWaveform(data):

                result = json.loads(recognizer.Result())
                text = result.get("text", "")

                if text:
                    parts.append(text)

        final = json.loads(recognizer.FinalResult())
        text = final.get("text", "")

        if text:
            parts.append(text)

        return " ".join(parts)

if __name__ == "__main__":

    if len(sys.argv) != 2:
        sys.exit("Usage: recognize.py audio.wav")

    try:

        result = recognize(Path(sys.argv[1]))

        print(json.dumps({
            "success": True,
            "text": result
        }, ensure_ascii=True))

    except Exception as error:

        print(json.dumps({
            "success": False,
            "error": str(error)
        }))

        sys.exit(1)