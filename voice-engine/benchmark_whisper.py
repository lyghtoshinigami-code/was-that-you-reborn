"""Offline cold/warm benchmark using ONLY the bundled synthetic test clip.

Does not read microphone input, create recordings, print transcriptions,
or download models. Run with the project's existing voice-engine Python.
"""
import argparse
import json
import os
import statistics
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SAMPLE = ROOT.parent / "src/main/resources/assets/was-that-you/voice/first_words.wav"


def memory_mib():
    """Peak resident/working set, including native model allocations."""
    if os.name == "nt":
        import ctypes
        from ctypes import wintypes
        class Counters(ctypes.Structure):
            _fields_ = [("cb", wintypes.DWORD), ("PageFaultCount", wintypes.DWORD)] + [
                (name, ctypes.c_size_t) for name in (
                    "PeakWorkingSetSize", "WorkingSetSize", "QuotaPeakPagedPoolUsage",
                    "QuotaPagedPoolUsage", "QuotaPeakNonPagedPoolUsage", "QuotaNonPagedPoolUsage",
                    "PagefileUsage", "PeakPagefileUsage"
                )
            ]
        kernel = ctypes.WinDLL("kernel32", use_last_error=True)
        psapi = ctypes.WinDLL("psapi", use_last_error=True)
        kernel.GetCurrentProcess.restype = wintypes.HANDLE
        psapi.GetProcessMemoryInfo.argtypes = [
            wintypes.HANDLE, ctypes.POINTER(Counters), wintypes.DWORD
        ]
        psapi.GetProcessMemoryInfo.restype = wintypes.BOOL
        counters = Counters()
        counters.cb = ctypes.sizeof(counters)
        if psapi.GetProcessMemoryInfo(kernel.GetCurrentProcess(), ctypes.byref(counters), counters.cb):
            return {
                "peak_mib": round(counters.PeakWorkingSetSize / 1048576, 2),
                "resident_mib": round(counters.WorkingSetSize / 1048576, 2)
            }
        return {"peak_mib": None, "resident_mib": None}
    try:
        import resource
        scale = 1048576 if sys.platform == "darwin" else 1024
        peak = resource.getrusage(resource.RUSAGE_SELF).ru_maxrss / scale
        resident = None
        if sys.platform.startswith("linux"):
            for line in Path("/proc/self/status").read_text().splitlines():
                if line.startswith("VmRSS:"):
                    resident = int(line.split()[1]) / 1024
                    break
        return {"peak_mib": round(peak, 2), "resident_mib": None if resident is None else round(resident, 2)}
    except (OSError, ImportError, ValueError):
        return {"peak_mib": None, "resident_mib": None}


def child(repeats):
    if not SAMPLE.is_file():
        raise FileNotFoundError("Bundled synthetic WAV is missing")
    started = time.perf_counter()
    cpu_started = time.process_time()
    from recognize_stream import load_model, recognize
    import_done = time.perf_counter()
    model = load_model()
    load_done = time.perf_counter()
    loaded_memory = memory_mib()
    latencies = []
    for _ in range(repeats):
        before = time.perf_counter()
        recognize(model, str(SAMPLE))
        latencies.append(round(time.perf_counter() - before, 3))
    return {
        "import_seconds": round(import_done - started, 3),
        "load_seconds": round(load_done - import_done, 3),
        "recognition_seconds": latencies,
        "loaded_memory": loaded_memory,
        "final_memory": memory_mib(),
        "cpu_seconds": round(time.process_time() - cpu_started, 3),
        "total_seconds": round(time.perf_counter() - started, 3),
    }


def run_child(repeats):
    proc = subprocess.run(
        [sys.executable, "-B", str(Path(__file__).resolve()), "--child", "--repeats", str(repeats)],
        capture_output=True, text=True, timeout=240, check=True,
        cwd=ROOT
    )
    return json.loads(proc.stdout.strip().splitlines()[-1])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--repeats", type=int, choices=range(1, 6), default=3)
    parser.add_argument("--child", action="store_true", help=argparse.SUPPRESS)
    args = parser.parse_args()
    if args.child:
        print(json.dumps(child(args.repeats)))
        return
    cold = [run_child(1) for _ in range(args.repeats)]
    warm = run_child(args.repeats)
    print(json.dumps({
        "sample": "bundled fictional voice",
        "cold_runs": cold,
        "warm_run": warm,
        "cold_median_total_seconds": statistics.median(r["total_seconds"] for r in cold),
        "warm_median_recognition_seconds": statistics.median(warm["recognition_seconds"]),
        "note": "Warm recognition excludes startup; resident memory is sampled, not an idle-time benchmark."
    }, indent=2))


if __name__ == "__main__":
    main()
