import unittest
from types import SimpleNamespace
from parakeet_worker import infer, timing_diagnostics

class ParakeetTest(unittest.TestCase):
    def test_silence_not_decoded(self):
        m = Fake(["invented"])
        self.assertEqual(infer(m, bytes(6400))["reason"], "NO_SPEECH")
        self.assertEqual(m.calls, 0)

    def test_text_only_and_filter(self):
        import numpy as np
        pcm = np.tile(np.array([-1500, 1500], dtype="<i2"), 1600).tobytes()
        result = infer(Fake(["Vem aqui."]), pcm)
        self.assertEqual(result["text"], "Vem aqui.")
        self.assertEqual(result["spans"], [])
        self.assertEqual(result["strict"], 0)
        self.assertEqual(infer(Fake(["Thank you."]), pcm)["text"], "")

    def test_metadata_counts_without_producing_word_spans(self):
        segment = SimpleNamespace(text="Vem aqui.", tokens=[" vem", " aqui", "."],
                                  timestamps=[0.0, 0.3, 0.5])
        self.assertEqual(timing_diagnostics([segment], 1.0),
                         {"timing_valid_segments": 1, "timing_invalid_segments": 0,
                          "timing_tokens": 3})

    def test_missing_nonfinite_and_unordered_metadata(self):
        segments = [
            SimpleNamespace(text="teste"),
            SimpleNamespace(text="teste", tokens=["a"], timestamps=[float("nan")]),
            SimpleNamespace(text="teste", tokens=["a","b"], timestamps=[0.8,0.2]),
            SimpleNamespace(text="teste", tokens=["a"], timestamps=[2.0]),
            SimpleNamespace(text="teste", tokens=["a","b"], timestamps=[0.1]),
        ]
        self.assertEqual(timing_diagnostics(segments, 1.0),
                         {"timing_valid_segments": 0, "timing_invalid_segments": 5,
                          "timing_tokens": 0})

    def test_timestamp_probe_remains_text_only(self):
        import numpy as np
        pcm = np.tile(np.array([-1500, 1500], dtype="<i2"), 1600).tobytes()
        class TimedFake:
            def recognize(self, audio, sample_rate):
                return [SimpleNamespace(text="Aqui", tokens=[" aqui"], timestamps=[0.05])]
        result = infer(TimedFake(), pcm, timing=True)
        self.assertEqual(result["text"], "Aqui")
        self.assertEqual(result["timing_tokens"], 1)
        self.assertEqual(result["spans"], [])
        self.assertEqual(result["aligned"], 0)


class Fake:
    def __init__(self, texts):
        self.texts = texts
        self.calls = 0
    def recognize(self, audio, sample_rate):
        self.calls += 1
        return [SimpleNamespace(text=t) for t in self.texts]

if __name__ == "__main__":
    unittest.main()
