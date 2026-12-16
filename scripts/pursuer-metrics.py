#!/usr/bin/env python3
"""Turn server log rows into CSV. Never drop failed or incomplete trials."""
import csv
import sys
from pathlib import Path

FIELDS = ("scene seed success ticks idle longest_idle stalls recovered recovery_ticks revisits "
          "distance native_probes local_requests clear_calls light_samples mean_us p95_us entity_ticks block_queries").split()

def read(log):
    rows = {}
    for line in Path(log).read_text(errors="replace").splitlines():
        if "WTY_LAB," not in line:
            continue
        fields = line.split("WTY_LAB,", 1)[1].split(",")
        if len(fields) == len(FIELDS) - 1:
            fields.append("")  # initial harness did not count block iterators
        if len(fields) != len(FIELDS):
            raise SystemExit(f"Malformed result in {log}: {line}")
        row = dict(zip(FIELDS, fields))
        key = row["scene"], row["seed"]
        if key in rows:
            raise SystemExit(f"Duplicate trial {key}")
        rows[key] = row
    if not rows:
        raise SystemExit(f"No results in {log}")
    return rows

def summarize(log, rows):
    def total(name):
        return sum(int(r[name]) for r in rows.values())
    n = len(rows)
    mean = sum(float(r["mean_us"]) * int(r["entity_ticks"]) for r in rows.values()) / total("entity_ticks")
    print(f'{log}  {sum(r["success"]=="true" for r in rows.values())}/{n} reached, '
          f'{total("idle")/n:.2f} idle ticks/trial, {total("stalls")} stalls, '
          f'{total("recovered")} recovered in {total("recovery_ticks")} ticks, '
          f'{total("revisits")} revisits, {total("entity_ticks")} entity ticks, '
          f'{mean:.1f} us/tick', file=sys.stderr)

if __name__ == "__main__":
    if len(sys.argv) not in (2,3):
        raise SystemExit("Usage: pursuer-metrics.py LOG [AFTER_LOG] > routes.csv")
    writer = csv.DictWriter(sys.stdout, fieldnames=["run", *FIELDS], lineterminator="\n")
    writer.writeheader()
    expected = None
    for index, log in enumerate(sys.argv[1:], 1):
        rows = read(log)
        if expected is not None and expected != rows.keys():
            raise SystemExit("Trials do not match across runs")
        expected = rows.keys()
        summarize(log, rows)
        for row in rows.values():
            writer.writerow({"run": index, **row})
