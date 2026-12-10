import unittest
from types import SimpleNamespace
from parakeet_worker import infer, timing_diagnostics, recognize_request, isolated_candidate, continuous_candidates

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
                                  timestamps=[0.0, 0.3, 0.5], start=0.2, end=0.9)
        self.assertEqual(timing_diagnostics([segment], 1.0),
                         {"timing_valid_segments": 1, "timing_invalid_segments": 0,
                          "timing_tokens": 3})

    def test_missing_nonfinite_and_unordered_metadata(self):
        segments = [
            SimpleNamespace(text="teste"),
            SimpleNamespace(text="teste", tokens=["a"], timestamps=[float("nan")], start=0, end=1),
            SimpleNamespace(text="teste", tokens=["a","b"], timestamps=[0.8,0.2], start=0, end=1),
            SimpleNamespace(text="teste", tokens=["a"], timestamps=[2.0], start=0, end=1),
            SimpleNamespace(text="teste", tokens=["a","b"], timestamps=[0.1], start=0, end=1),
        ]
        self.assertEqual(timing_diagnostics(segments, 1.0),
                         {"timing_valid_segments": 0, "timing_invalid_segments": 5,
                          "timing_tokens": 0})

    def test_single_word_probe_can_offer_whole_segment(self):
        import numpy as np
        pcm = np.tile(np.array([-1500, 1500], dtype="<i2"), 1600).tobytes()
        class TimedFake:
            def recognize(self, audio, sample_rate):
                return [SimpleNamespace(text="Aqui", tokens=[" aqui"], timestamps=[0.05], start=0, end=0.2)]
        result = infer(TimedFake(), pcm, timing=True)
        self.assertEqual(result["text"], "Aqui")
        self.assertEqual(result["timing_tokens"], 1)
        self.assertEqual(result["spans"], [{"word":"aqui","start":0,"end":3200}])
        self.assertEqual(result["isolated_candidates"], 1)
        self.assertEqual(result["aligned"], 0)  # not verified word alignment

    def test_no_fragments_from_continuous_speech_or_invalid_metadata(self):
        good = {"timing_valid_segments":1}
        segment = SimpleNamespace(text="Vem aqui.", start=0.1, end=0.7)
        self.assertEqual(isolated_candidate([segment],16000,good),[])
        segment.text = "Aqui"
        self.assertEqual(isolated_candidate([segment,segment],16000,good),[])
        self.assertEqual(isolated_candidate([segment],16000,{"timing_valid_segments":0}),[])
        segment.end = 2.0
        self.assertEqual(isolated_candidate([segment],32000,good),[])

    def test_naturally_separate_word_in_multi_segment_recording(self):
        segments = [
            SimpleNamespace(text="Uma frase normal.", tokens=[" uma"," frase"," normal","."],
                            timestamps=[0.1,0.3,0.5,0.7], start=0.0,end=1.0),
            SimpleNamespace(text="Aqui.", tokens=[" aqui","."],
                            timestamps=[0.1,0.25], start=1.4,end=1.9),
        ]
        diagnostic = timing_diagnostics(segments, 2.0)
        self.assertEqual(isolated_candidate(segments,32000,diagnostic),
                         [{"word":"aqui","start":22400,"end":30400}])
        segments[1].start = 0.8
        self.assertEqual(isolated_candidate(segments,32000,
                         timing_diagnostics(segments,2.0)),[])
        segments[1].start = 1.4
        segments[1].timestamps = [float("nan"),0.25]
        self.assertEqual(isolated_candidate(segments,32000,
                         timing_diagnostics(segments,2.0)),[])

    def test_continuous_native_candidates_are_bounded_and_transcript_matched(self):
        segment = SimpleNamespace(text="Eu quero entender isso.",
                                  tokens=[" Eu"," quero"," ent","ender"," isso","."],
                                  timestamps=[0.1,0.25,0.5,0.6,0.85,1.0],
                                  start=0.2,end=1.4)
        result = continuous_candidates([segment],24000)
        self.assertEqual(result, [{"word":"quero","start":7200,"end":11200},
                                  {"word":"entender","start":11200,"end":16800}])
        segment.text = "Eu preciso entender isso."
        self.assertEqual(continuous_candidates([segment],24000),[])
        segment.text = "Eu quero entender isso."
        segment.timestamps[2] = segment.timestamps[1]
        self.assertFalse(any(x["word"] == "quero" for x in continuous_candidates([segment],24000)))

    def test_unsupported_words_and_shared_token_boundaries_are_rejected(self):
        segment = SimpleNamespace(text="quero entender",
                                  tokens=[" quero entender"], timestamps=[0.2],
                                  start=0,end=1)
        self.assertEqual(continuous_candidates([segment],16000),[])
        segment = SimpleNamespace(text="palavra desconhecida.",
                                  tokens=[" palavra"," desconhecida","."],
                                  timestamps=[0.1,0.4,0.8],start=0,end=1)
        self.assertEqual(continuous_candidates([segment],16000),[])

    def test_offsets_are_relative_to_segment(self):
        good = SimpleNamespace(text="Aqui", tokens=[" aqui"], timestamps=[0.1], start=3.0, end=3.5)
        bad = SimpleNamespace(text="Aqui", tokens=[" aqui"], timestamps=[1.0], start=3.0, end=3.5)
        self.assertEqual(timing_diagnostics([good,bad],4.0),
                         {"timing_valid_segments":1,"timing_invalid_segments":1,"timing_tokens":1})

    def test_timing_failure_preserves_text_recognition(self):
        import numpy as np
        pcm = np.tile(np.array([-1500,1500],dtype="<i2"),1600).tobytes()
        class Broken:
            def recognize(self, audio, sample_rate):
                raise RuntimeError("fixture")
        normal = Fake(["Vem aqui."])
        result = recognize_request(normal,Broken(),pcm,True)
        self.assertEqual(result["text"],"Vem aqui.")
        self.assertEqual(result["timing_mode"],3)
        self.assertEqual(result["spans"],[])
        self.assertEqual(normal.calls,1)


class Fake:
    def __init__(self, texts):
        self.texts = texts
        self.calls = 0
    def recognize(self, audio, sample_rate):
        self.calls += 1
        return [SimpleNamespace(text=t) for t in self.texts]

if __name__ == "__main__":
    unittest.main()
