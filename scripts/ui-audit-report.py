#!/usr/bin/env python3
"""Validate ProfilX screen-audit reports and compare CI screenshots."""
import argparse
import base64
import json
from pathlib import Path
import re
import sys

ACTION = re.compile(r"^[a-z]+(?:[.-][a-z]+)*$")
SCREENS = {"home", "balcony", "albert", "albert.lock", "slide.folder", "slide.form",
           "slide.result", "pvc", "thermal", "workspace", "workshop", "pdf", "other"}
EVENTS = {"screen", "tap", "back", "overlay_open", "overlay_close", "scan_started",
          "scan_ready", "scan_empty", "scan_failed", "scan_applied", "report"}


def read(path):
    path = Path(path)
    if path.stat().st_size > 4_000_000:
        raise ValueError("Report is too large")
    value = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(value, dict):
        raise ValueError("Expected an object")
    return value


def replay_input(path):
    report = read(path)
    if report.get("schema") != "profilx-ui-audit-v1":
        raise ValueError("Expected a ProfilX device UI report")
    events = report.get("events")
    if not isinstance(events, list) or not 0 < len(events) <= 40:
        raise ValueError("Invalid event count")
    replay = []
    for raw in events:
        screen, event, control = raw["screen"], raw["event"], raw.get("control", "")
        if screen not in SCREENS or event not in EVENTS:
            raise ValueError("Unknown screen or event")
        if not isinstance(control, str) or len(control) > 48 or control and not ACTION.fullmatch(control):
            raise ValueError("Invalid control ID")
        replay.append(dict(screen=screen, event=event, control=control))
    return {"schema": report["schema"], "events": replay}


def check(path):
    report = read(path)
    if report.get("schema") != "profilx-ui-test-v1" or report.get("status") != "passed":
        raise ValueError(str(report.get("failure", "UI audit did not pass")))
    if not report.get("checks"):
        raise ValueError("UI audit ran without checking a screen")
    print(f"{report.get('profile', '?')}: {len(report['checks'])} screen checks passed")


def compare(current, baseline, output):
    from PIL import Image, ImageChops
    current, baseline, output = map(Path, (current, baseline, output))
    output.mkdir(parents=True, exist_ok=True)
    entries = []
    for screenshot in sorted(current.glob("*/*.png")):
        key = screenshot.relative_to(current)
        former = baseline / key
        if not former.is_file():
            entries.append({"screen": str(key), "status": "no_baseline"})
            continue
        with Image.open(former) as left, Image.open(screenshot) as right:
            before, after = left.convert("RGB"), right.convert("RGB")
        if before.size != after.size:
            entries.append({"screen": str(key), "status": "different_dimensions",
                            "before": before.size, "after": after.size})
            continue
        diff = ImageChops.difference(before, after)
        box = diff.getbbox()
        if box is None:
            entries.append({"screen": str(key), "status": "unchanged"})
            continue
        mask = diff.convert("L").point(lambda value: 140 if value > 18 else 0)
        highlighted = Image.composite(Image.new("RGB", after.size, "#fb4343"), after, mask)
        panel = Image.new("RGB", (after.width * 2, after.height))
        panel.paste(before)
        panel.paste(highlighted, (after.width, 0))
        target = output / key
        target.parent.mkdir(parents=True, exist_ok=True)
        panel.save(target)
        entries.append({"screen": str(key), "status": "changed", "bounds": box,
                        "comparison": str(target.relative_to(output))})
    (output / "comparisons.json").write_text(json.dumps(entries, indent=2), encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    for name in ("replay-input", "check"):
        sub.add_parser(name).add_argument("report")
    comparator = sub.add_parser("compare")
    for name in ("current", "baseline", "output"):
        comparator.add_argument(name)
    args = parser.parse_args()
    try:
        if args.command == "check":
            check(args.report)
        elif args.command == "replay-input":
            print(base64.b64encode(json.dumps(replay_input(args.report), separators=(",", ":")).encode()).decode())
        else:
            compare(args.current, args.baseline, args.output)
    except (ValueError, OSError, KeyError, TypeError) as error:
        print(error, file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
