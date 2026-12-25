#!/usr/bin/env python3
"""Drive the Meridian debug build on an emulator and capture real device screenshots.

Run under GitHub Actions where adb, an API 34 x86_64 AVD, and the debug APK exist.
Uses uiautomator hierarchy dumps to locate UI elements by their text, so taps do
not depend on hardcoded pixel coordinates.
"""
import os
import re
import subprocess
import sys
import time

OUT = "docs/assets/screens/device"
PKG = "app.meridian.calendar"
XML = "/sdcard/window.xml"


def adb(*args, check=True):
    cmd = ["adb", *args]
    r = subprocess.run(cmd, capture_output=True, text=True)
    if check and r.returncode != 0:
        raise RuntimeError(" ".join(cmd) + "\n" + r.stdout + r.stderr)
    return r.stdout.strip()


def wait_boot():
    for _ in range(90):
        if adb("shell", "getprop", "sys.boot_completed", check=False) == "1":
            return
        time.sleep(2)
    raise RuntimeError("Emulator did not boot")


def dump():
    last = ""
    for _ in range(16):
        adb("shell", "uiautomator", "dump", XML, check=False)
        last = adb("shell", "cat", XML, check=False)
        if "<hierarchy" in last and "</hierarchy>" in last:
            return last
        time.sleep(0.5)
    print("UI DUMP FAILED:", last[:300], flush=True)
    return ""


def find(xml, text, exact=False, contains=False):
    """Return (x, y, bounds) for the first node whose text/content-desc matches."""
    for node in re.finditer(r"<node\b([^>]+)/?>", xml):
        attrs = dict(re.findall(r'(\w[\w:-]*)="([^"]*)"', node.group(1)))
        label = attrs.get("text", "")
        desc = attrs.get("content-desc", "")
        candidates = [label, desc]
        ok = any(
            (c == text if exact else text.lower() in c.lower()) if contains else (c == text)
            for c in candidates
        )
        if ok and attrs.get("bounds"):
            m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", attrs["bounds"])
            if m:
                x1, y1, x2, y2 = map(int, m.groups())
                if x2 > x1 and y2 > y1:
                    return (x1 + x2) // 2, (y1 + y2) // 2, attrs["bounds"]
    return None


def tap_text(text, timeout=8, exact=False, contains=False):
    end = time.time() + timeout
    while time.time() < end:
        xml = dump()
        hit = find(xml, text, exact=exact, contains=contains)
        if hit:
            adb("shell", "input", "tap", str(hit[0]), str(hit[1]))
            time.sleep(0.6)
            return hit
        time.sleep(0.35)
    raise RuntimeError("UI element not found: " + text)


def tap_xy(x, y):
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(0.6)


def type_text(text):
    adb("shell", "input", "text", text.replace(" ", "%s"))
    time.sleep(0.4)


def back():
    adb("shell", "input", "keyevent", "4")
    time.sleep(0.6)


def shot(name):
    os.makedirs(OUT, exist_ok=True)
    dest = os.path.join(OUT, name)
    adb("shell", "screencap", "-p", "/sdcard/capture.png")
    adb("pull", "/sdcard/capture.png", dest)
    print("CAPTURED", dest, os.path.getsize(dest), "bytes", flush=True)


def add_event(quick_text):
    tap_text("+")  # FloatingActionButton content text
    time.sleep(0.4)
    # First editable field is the quick-add field.
    xml = dump()
    nodes = [n for n in re.finditer(r'<node\b([^>]+)/?>', xml)
             if 'class="android.widget.EditText"' in n.group(0)]
    if not nodes:
        raise RuntimeError("Quick add field not found")
    attrs = dict(re.findall(r'(\w[\w:-]*)="([^"]*)"', nodes[0].group(1)))
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", attrs["bounds"])
    x1, y1, x2, y2 = map(int, m.groups())
    tap_xy((x1 + x2) // 2, (y1 + y2) // 2)
    type_text(quick_text)
    tap_text("Apply")
    tap_text("Save event")
    time.sleep(0.5)


def main():
    wait_boot()
    # Disable system and app motion (rememberMotionMs honours animator_duration_scale)
    # so uiautomator can reach idle and captures are crisp.
    for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        adb("shell", "settings", "put", "global", key, "0", check=False)
    adb("shell", "cmd", "uimode", "night", "yes", check=False)
    adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS", check=False)
    adb("shell", "am", "force-stop", PKG)
    adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity")
    time.sleep(5)

    shot("01-voice.png")
    try:
        tap_text("Tap anywhere to continue", timeout=10)
    except Exception as e:
        print("VOICE DISMISS SKIP", e, flush=True)
        raw = adb("shell", "wm", "size")
        m = re.search(r"(\d+)x(\d+)", raw)
        w, h = (int(m.group(1)), int(m.group(2))) if m else (1080, 2160)
        tap_xy(w // 2, h // 2)
        time.sleep(0.5)
        tap_xy(w // 2, h // 2)
    time.sleep(0.8)
    shot("02-onboarding.png")
    tap_text("Continue", timeout=15)
    time.sleep(1.5)

    # Seed a realistic spread of events through the quick-add parser.
    for line in [
        "Board review in 2 hours",
        "Dentist tomorrow 15:00",
        "Flight to Rome 2027-01-10 08:30",
        "Annual renewal next year",
        "Coffee with Ana next week",
    ]:
        try:
            add_event(line)
        except Exception as e:
            print("SEED SKIP", line, e, flush=True)
            back()
            back()
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity")
    time.sleep(4)

    shot("03-orbit.png")
    try:
        tap_text("List", exact=True)
        time.sleep(0.8)
        shot("04-list.png")
    except Exception as e:
        print("LIST SKIP", e, flush=True)
    try:
        tap_text("Month", exact=True)
        time.sleep(0.8)
        shot("05-month.png")
    except Exception as e:
        print("MONTH SKIP", e, flush=True)
    try:
        tap_text("Orbit", exact=True)
        time.sleep(0.6)
        tap_text("Settings", exact=True)
        time.sleep(0.8)
        shot("06-settings.png")
    except Exception as e:
        print("SETTINGS SKIP", e, flush=True)
    try:
        back()
        time.sleep(0.5)
        tap_text("+")
        time.sleep(0.8)
        shot("07-editor.png")
    except Exception as e:
        print("EDITOR SKIP", e, flush=True)
    print("SCREEN CAPTURE COMPLETE", flush=True)


if __name__ == "__main__":
    sys.exit(main())
