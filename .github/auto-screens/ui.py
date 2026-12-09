"""Tiny UI driver for the emulator: tap on-screen text, or list what's there.

  python3 ui.py tap "albums"      tap the element whose text/description matches
  python3 ui.py dump name         save the screen's element tree (for debugging)
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, text=True).stdout


def nodes():
    for _ in range(3):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        raw = adb("exec-out", "cat", "/sdcard/ui.xml")
        if raw.strip().startswith("<?xml"):
            return raw, list(ET.fromstring(raw).iter("node"))
        time.sleep(1)
    return "", []


def find(target):
    raw, all_nodes = nodes()
    if target.startswith("id:"):
        want = target[3:]
        return next((n for n in all_nodes if want in (n.get("resource-id") or "")), None)
    t = target.lower()
    labelled = [(n, (n.get("text") or "") + "|" + (n.get("content-desc") or "")) for n in all_nodes]
    exact = [n for n, label in labelled if t in [s.strip().lower() for s in label.split("|")]]
    partial = [n for n, label in labelled if t in label.lower()]
    return (exact or partial or [None])[0]


def tap(target, required=True):
    node = find(target)
    if node is None:
        print(f"ui: '{target}' not found")
        if required:
            sys.exit(1)
        return False
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    print(f"ui: tapped '{target}'")
    return True


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "tap":
        sys.exit(0 if tap(sys.argv[2], required=len(sys.argv) < 4) else 2)
    elif cmd == "dump":
        raw, all_nodes = nodes()
        open(sys.argv[2], "w").write(raw)
        for n in all_nodes:
            label = (n.get("text") or n.get("content-desc") or "").strip()
            if label:
                print(f"  {label!r} {n.get('resource-id')} {n.get('bounds')}")
