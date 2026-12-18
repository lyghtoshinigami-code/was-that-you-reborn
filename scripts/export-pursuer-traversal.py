#!/usr/bin/env python3
"""Export just the nine authored Feral Traversal clips. The .bbmodel is never edited."""
import argparse
import json
import math
from pathlib import Path

NAMES = {
    "drop_down": 2.15, "deliberate_descent": 3.9,
    "crawl_enter": 1.2, "crawl_loop": 1.25, "crawl_fast": 0.8, "crawl_exit": 1.2,
    "leap_up": 0.88, "ledge_grab": 0.66, "pull_up": 1.55,
}
LOOPS = {"crawl_loop", "crawl_fast"}

def export(model):
    groups = {}
    def visit(items):
        for item in items:
            if isinstance(item, dict):
                groups[item["uuid"]] = item["name"]
                visit(item.get("children", []))
    visit(model["outliner"])
    clips = {}
    for anim in model["animations"]:
        name = anim["name"]
        short = name.removeprefix("animation.pursuer.")
        if short not in NAMES:
            continue
        if name in clips or abs(float(anim["length"]) - NAMES[short]) > 1e-6:
            raise ValueError(f"Unexpected or repeated clip: {name}")
        if (anim["loop"] == "loop") != (short in LOOPS):
            raise ValueError(f"Unexpected loop mode: {name}")
        bones = {}
        for uuid, animator in anim["animators"].items():
            bone = animator.get("name")
            if groups.get(uuid) != bone or bone in bones or animator.get("type") != "bone":
                raise ValueError(f"Incompatible bone in {name}: {bone}")
            channels = {}
            for frame in animator["keyframes"]:
                channel = frame["channel"]
                if channel not in {"position", "rotation"} or frame["interpolation"] != "linear" or len(frame["data_points"]) != 1:
                    raise ValueError(f"Unsupported authored keyframe: {name}/{bone}")
                point = frame["data_points"][0]
                values = [float(point[axis]) for axis in "xyz"]
                t = float(frame["time"])
                if not all(map(math.isfinite, values + [t])) or not 0 <= t <= NAMES[short] + 1e-6:
                    raise ValueError(f"Invalid keyframe: {name}/{bone}")
                track = channels.setdefault(channel, {})
                key = str(t)
                if key in track:
                    raise ValueError(f"Duplicate frame: {name}/{bone}/{channel}/{key}")
                track[key] = values
            if channels:
                bones[bone] = channels
        clips[name] = {"loop": short in LOOPS, "animation_length": NAMES[short], "bones": bones}
    expected = {"animation.pursuer." + name for name in NAMES}
    if set(clips) != expected:
        raise ValueError("Missing traversal clips: " + str(expected - set(clips)))
    return {"format_version": "1.8.0", "animations": clips}

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("model", type=Path)
    p.add_argument("output", type=Path)
    args = p.parse_args()
    if args.model.resolve() == args.output.resolve() or args.output.exists():
        p.error("Choose a new output file; do not overwrite an existing asset.")
    result = export(json.loads(args.model.read_text(encoding="utf-8")))
    args.output.write_text(json.dumps(result, separators=(",", ":"), allow_nan=False), encoding="utf-8")
    print(f"Exported {len(result['animations'])} authored clips to {args.output}")

if __name__ == "__main__":
    main()
