import unittest
from quality_gate import evaluate, evaluate_asr, AXES

def row(i, good=True, outcome="answer", group="a"):
    return {"case_id":str(i),"group":group,"outcome":outcome,
            **{axis:("1" if good else "0") if outcome=="answer" else "" for axis in AXES}}

class QualityGateTests(unittest.TestCase):
    def test_exact_threshold(self):
        self.assertTrue(evaluate([row(i,i<95) for i in range(100)])["pass"])
        self.assertFalse(evaluate([row(i,i<94) for i in range(100)])["pass"])
    def test_abstention_not_success(self):
        r=evaluate([row(i,outcome="answer" if i<94 else "abstain") for i in range(100)])
        self.assertFalse(r["pass"])
        self.assertEqual(r["overall"]["error_percent"],6)
    def test_each_axis_required(self):
        cases=[row(i) for i in range(100)]
        for i in range(6):cases[i]["context"]="0"
        self.assertFalse(evaluate(cases)["pass"])
    def test_no_masking_groups(self):
        cases=[row(i) for i in range(99)]+[row(99,False,group="b")]
        self.assertFalse(evaluate(cases)["pass"])
    def test_asr_threshold_and_group_failure(self):
        def speech(errors):
            return {"reference_words":400,"failed_reference_words":0,"errors":errors,
                "worker_errors":0,"false_speech":0,"failed_silence_clips":0,"silence_clips":0}
        quiet=speech(0);quiet["reference_words"]=0;quiet["silence_clips"]=10
        groups={"a":speech(20),"b":speech(19),"c":speech(0),"quiet":quiet}
        self.assertTrue(evaluate_asr({"groups":groups})["pass"])
        groups["a"]["errors"]=21
        self.assertFalse(evaluate_asr({"groups":groups})["pass"])
        groups["a"]["errors"]=0
        quiet["false_speech"]=1
        self.assertFalse(evaluate_asr({"groups":groups})["pass"])
    def test_incomplete_and_duplicate(self):
        self.assertFalse(evaluate([row(i) for i in range(99)])["pass"])
        self.assertFalse(evaluate([row(i,outcome="unreviewed" if i==99 else "answer") for i in range(100)])["pass"])
        with self.assertRaises(ValueError):evaluate([row(0),row(0)])

if __name__=="__main__":unittest.main()
