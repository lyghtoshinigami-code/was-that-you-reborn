import unittest
from types import SimpleNamespace
from parakeet_worker import infer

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

class Fake:
    def __init__(self, texts):
        self.texts = texts
        self.calls = 0
    def recognize(self, audio, sample_rate):
        self.calls += 1
        return [SimpleNamespace(text=t) for t in self.texts]

if __name__ == "__main__":
    unittest.main()
