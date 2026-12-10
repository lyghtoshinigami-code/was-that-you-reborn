import unittest
from benchmark_asr import distance, tokens, summarize

class ASRBenchmarkTest(unittest.TestCase):
    def test_word_error_and_normalization(self):
        self.assertEqual(tokens("Olá, MUNDO!"), ["olá","mundo"])
        self.assertEqual(distance(["a","b"],["a","c","d"]),2)
    def test_rejections_and_silence(self):
        cases=[("a","um dois"),("a","três"),("a",""),("a",""),("a","quatro")]
        answers=[{"ok":True,"text":"um dois"},{"ok":True,"text":"três","reason":"LOW_CONFIDENCE"},
                 {"ok":True,"text":"fantasma"},{"ok":True,"text":""},{"ok":False,"text":""}]
        m=summarize(cases,answers)["a"]
        self.assertAlmostEqual(m["wer_percent"],33.33)
        self.assertEqual(m["missed_speech"],1)
        self.assertEqual(m["false_speech"],1)
        self.assertEqual(m["worker_errors"],1)

if __name__ == "__main__":
    unittest.main()
