"""Independent 95% acceptance gate. Human-reviewed synthetic/authorized text only.
No audio capture, voice generation, uploads, or changes to game memory.
"""
import argparse
import csv
import json
import math
from pathlib import Path

MIN_CASES = 100
AXES = ("intent", "meaning", "context", "grammar", "appropriate")
REQUIRED = {"case_id", "group", "outcome", *AXES}

def evaluate(rows):
    seen = set()
    groups = {}
    def empty():
        return {"cases":0,"answered":0,"correct":0,"wrong":0,"abstained":0,
                "unreviewed":0,**{axis:0 for axis in AXES}}
    overall = empty()
    for row in rows:
        if not REQUIRED.issubset(row) or not row["case_id"] or row["case_id"] in seen:
            raise ValueError("Missing or duplicate case ID or columns")
        seen.add(row["case_id"])
        if not row["group"] or row["outcome"] not in {"answer","abstain","unreviewed"}:
            raise ValueError("Invalid case group or outcome")
        answer = row["outcome"] == "answer"
        if answer and any(row[axis] not in {"0","1"} for axis in AXES):
            raise ValueError("Every answered case needs independent 0/1 review on every axis")
        if not answer and any(row[axis] not in {"","0"} for axis in AXES):
            raise ValueError("Abstention or unreviewed case cannot earn correctness credit")
        passed = answer and all(row[axis]=="1" for axis in AXES)
        for m in (overall,groups.setdefault(row["group"],empty())):
            m["cases"]+=1
            m["answered"]+=answer
            m["correct"]+=passed
            m["wrong"]+=answer and not passed
            m["abstained"]+=row["outcome"]=="abstain"
            m["unreviewed"]+=row["outcome"]=="unreviewed"
            for axis in AXES:
                m[axis]+=answer and row[axis]=="1"
    def finish(m):
        n=m["cases"]
        # Integer comparisons avoid rounding 94.995% into a pass.
        m["success_percent"]=round(100*m["correct"]/n,2) if n else None
        m["error_percent"]=round(100*(n-m["correct"])/n,2) if n else None
        m["coverage_percent"]=round(100*m["answered"]/n,2) if n else None
        m["passes_95"]=n>0 and m["correct"]*100>=95*n and m["unreviewed"]==0
        if n:
            p=m["correct"]/n;z=1.96;d=1+z*z/n
            m["wilson_lower_95_percent"]=round(100*(p+z*z/(2*n)-z*math.sqrt(p*(1-p)/n+z*z/(4*n*n)))/d,2)
        return m
    finish(overall)
    for m in groups.values():finish(m)
    # Minimum overall sample and every represented group must meet the target.
    return {"overall":overall,"groups":groups,
            "pass":overall["cases"]>=MIN_CASES and overall["passes_95"] and all(m["passes_95"] for m in groups.values()),
            "notes":"Observed holdout score only; Wilson lower bound is informational. No automatic model judge counts as independent review."}

def evaluate_asr(report):
    groups=report.get("groups",{})
    if not groups:
        raise ValueError("Missing ASR groups")
    results={}
    for group,m in groups.items():
        speech_words=m["reference_words"]+m["failed_reference_words"]
        errors=m["errors"]+m["failed_reference_words"]
        # Use integer counts, not rounded WER; no hiding failed worker responses.
        speech_pass=speech_words==0 or errors*100<=5*speech_words
        results[group]={"reference_words":speech_words,"errors":errors,
            "speech_pass":speech_pass,"pass":speech_pass and m["worker_errors"]==0
                and m["false_speech"]==0 and m["failed_silence_clips"]==0}
    total_words=sum(v["reference_words"] for v in results.values())
    speech_groups=sum(v["reference_words"]>0 for v in results.values())
    return {"groups":results,"reference_words":total_words,"speech_groups":speech_groups,
        "pass":total_words>=1000 and speech_groups>=3 and
            all(v["pass"] for v in results.values()) and
            any(m["silence_clips"]>=10 for m in groups.values()),
        "notes":"Target WER <=5% in every speech group; at least three groups, 1000 reference words, ten silence clips in one group. No proof of universal robustness."}

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("review_csv",type=Path)
    p.add_argument("--asr-report",type=Path)
    args=p.parse_args()
    with args.review_csv.open(encoding="utf-8-sig",newline="") as f:
        result=evaluate(csv.DictReader(f))
    if args.asr_report:
        result["asr"]=evaluate_asr(json.loads(args.asr_report.read_text(encoding="utf-8-sig")))
        result["pass"]=result["pass"] and result["asr"]["pass"]
    print(json.dumps(result,indent=2))
    if not result["pass"]:raise SystemExit(2)

if __name__=="__main__":
    main()
