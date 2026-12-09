import unittest
from unittest.mock import patch
from compare_whisper import words, edit_distance, measure


class ComparisonTest(unittest.TestCase):
    def test_words(self):
        self.assertEqual(words("Vem CÁ!"), ["vem", "cá"])
        self.assertEqual(words(""), [])

    def test_distance(self):
        self.assertEqual(edit_distance(["vem", "aqui"], ["vem", "cá"]), 1)
        self.assertEqual(edit_distance(["vem"], []), 1)
        self.assertEqual(edit_distance([], ["oi"]), 1)

    def test_silence_and_privacy(self):
        pcm = bytes(6400)
        sample = {"text": "vem cá", "reason": "ACCEPTED", "rms": 100,
                  "spans": [], "strict": 1}
        with patch("compare_whisper.infer", return_value=sample):
            report = measure(None, [("local_1", "vem aqui", pcm), ("silence", "", pcm)])
        self.assertEqual(report["word_error_rate_pct"], 50.0)
        self.assertEqual(report["false_speech_on_silence"], 1)
        self.assertEqual(report["exact_phrases"], 0)
        self.assertNotIn("recognized", report["cases"][0])
        self.assertNotIn("expected", report["cases"][0])


if __name__ == "__main__":
    unittest.main()
