import struct
import unittest
from types import SimpleNamespace

from language_worker import infer, prepare_audio


def segment(logprob=-0.5, silence=0.1, words=()):
    return SimpleNamespace(avg_logprob=logprob, no_speech_prob=silence,
                           compression_ratio=1.0, text="Olha a casa.", words=words)


def word(name, start, end, confidence):
    return SimpleNamespace(word=name, start=start, end=end, probability=confidence)


class Model:
    def __init__(self, *segments):
        self.segments = segments

    def transcribe(self, audio, **options):
        self.options = options
        return iter(self.segments), None


class LanguageWorkerTest(unittest.TestCase):
    pcm = struct.pack("<h", 1200) * 6400

    def test_rejects_low_confidence_and_speechless_segments(self):
        self.assertEqual(infer(Model(segment(logprob=-1.1)), self.pcm, True)["reason"], "LOW_CONFIDENCE")
        self.assertEqual(infer(Model(segment(silence=.6)), self.pcm, True)["reason"], "NO_SPEECH")

    def test_text_only_confidence_never_authorizes_fragments(self):
        model = Model(segment(logprob=-.95, words=(word("Olha", 0.02, .15, .95),)))
        result = infer(model, self.pcm, True)
        self.assertEqual(result["reason"], "ACCEPTED")
        self.assertFalse(result["spans"])

    def test_fragment_bounds_apply_to_original_pcm_and_confidence(self):
        model = Model(segment(words=(word("Olha", .02, .15, .95), word("a", .15, .27, .84),
                                     word("casa", .3, .6, .86), word("a", .2, .36, float("nan")),
                                     word("a", .4, .5, .95))))
        result = infer(model, self.pcm, True)
        self.assertEqual(result["spans"], [{"word": "Olha", "start": 320, "end": 2400},
                                           {"word": "casa", "start": 4800, "end": 6400}])
        self.assertEqual(result["timed_words"], 5)
        self.assertEqual(result["confident_words"], 3)
        self.assertEqual(infer(model, self.pcm, False)["spans"], [])
        self.assertFalse(model.options["word_timestamps"])

    def test_common_english_hallucinations_are_not_learned(self):
        for phrase in ("Oh, thank you!", "Thanks for watching."):
            sample = segment()
            sample.text = phrase
            result = infer(Model(sample), self.pcm, True)
            self.assertEqual(result["text"], "")
            self.assertEqual(result["spans"], [])
        for phrase in ("Vem cá!", "Um pouco.", "Obrigado.", "Vemki"):
            sample = segment()
            sample.text = phrase
            result = infer(Model(sample), self.pcm, True)
            self.assertEqual(result["text"], phrase)

    def test_normalization_keeps_original_sample_offsets(self):
        pcm = b"\x00\x00" * 3200 + struct.pack("<h", 3000) + b"\x00\x00" * 3199
        audio, _, length = prepare_audio(pcm)
        self.assertEqual(length, 6400)
        self.assertEqual(int(audio.argmax()), 3200)
        self.assertEqual(len(audio), 9600)


if __name__ == "__main__":
    unittest.main()
