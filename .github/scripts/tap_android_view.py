#!/usr/bin/env python3
"""Tap a visible resource ID or exact text in the running clean test emulator."""
import argparse
import re
import subprocess
import time
import xml.etree.ElementTree as ET

parser = argparse.ArgumentParser()
group = parser.add_mutually_exclusive_group(required=True)
group.add_argument("--id")
group.add_argument("--text")
args = parser.parse_args()
path = "/sdcard/androbd-ci-window.xml"
key, value = ("resource-id", args.id) if args.id else ("text", args.text)
for attempt in range(6):
    try:
        subprocess.run(["adb", "shell", "rm", "-f", path], check=True, timeout=10)
        subprocess.run(["adb", "shell", "uiautomator", "dump", path], check=True, timeout=30)
        xml = subprocess.check_output(["adb", "exec-out", "cat", path], timeout=10)
        root = ET.fromstring(xml)
        for node in root.iter("node"):
            if node.get(key) != value or node.get("enabled") != "true":
                continue
            bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
            if bounds:
                l, t, r, b = map(int, bounds.groups())
                if r > l and b > t:
                    subprocess.run(["adb", "shell", "input", "tap", str((l+r)//2), str((t+b)//2)],
                                   check=True, timeout=10)
                    print(f"Tapped {key} {value}")
                    raise SystemExit(0)
    except (subprocess.SubprocessError, ET.ParseError) as ex:
        print(f"View lookup attempt {attempt+1}: {ex}")
    time.sleep(1)
raise SystemExit(f"Could not find visible {key} {value}")
