#!/usr/bin/env python3
"""Drive the Meridian debug build on an emulator and capture real device screenshots.

Uses uiautomator hierarchy dumps to locate UI elements by text, with coordinate
fallbacks for Compose elements that are partially off screen.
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
    r = subprocess.run(["adb", *args], capture_output=True, text=True)
    if check and r.returncode != 0:
        raise RuntimeError(" ".join(cmd_str(args)) + "\n" + r.stdout + r.stderr)
    return r.stdout.strip()


def cmd_str(args):
    return ["adb"] + list(args)


def screen_size():
    raw = adb("shell", "wm", "size")
    m = re.search(r"(\d+)x(\d+)", raw)
    return (int(m.group(1)), int(m.group(2))) if m else (1080, 2160)


def wait_boot():
    for _ in range(90):
        if adb("shell", "getprop", "sys.boot_completed", check=False) == "1":
            return
        time.sleep(2)
    raise RuntimeError("Emulator did not boot")


def dump():
    for _ in range(14):
        adb("shell", "uiautomator", "dump", XML, check=False)
        out = adb("shell", "cat", XML, check=False)
        if "<hierarchy" in out and "</hierarchy>" in out:
            return out
        time.sleep(0.4)
    return ""


def find(xml, text, exact=False):
    for node in re.finditer(r"<node\b([^>]+)/?>", xml):
        attrs = dict(re.findall(r'(\w[\w:-]*)="([^"]*)"', node.group(1)))
        labels = [attrs.get("text", ""), attrs.get("content-desc", "")]
        ok = any((c == text if exact else text.lower() in c.lower()) for c in labels)
        if ok and attrs.get("bounds"):
            m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", attrs["bounds"])
            if m:
                x1, y1, x2, y2 = map(int, m.groups())
                if x2 > x1 and y2 > y1:
                    return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def tap_xy(x, y):
    adb("shell", "input", "tap", str(int(x)), str(int(y)))
    time.sleep(0.55)


def tap_text(text, timeout=8, exact=False):
    end = time.time() + timeout
    while time.time() < end:
        hit = find(dump(), text, exact=exact)
        if hit:
            tap_xy(*hit)
            return hit
        time.sleep(0.3)
    return None


def swipe_up():
    w, h = screen_size()
    adb("shell", "input", "swipe", str(w // 2), str(int(h * 0.82)), str(w // 2), str(int(h * 0.28)), "260")
    time.sleep(0.55)


def type_text(text):
    adb("shell", "input", "text", text.replace(" ", "%s"))
    time.sleep(0.35)


def back():
    adb("shell", "input", "keyevent", "4")
    time.sleep(0.5)


def shot(name):
    os.makedirs(OUT, exist_ok=True)
    dest = os.path.join(OUT, name)
    adb("shell", "screencap", "-p", "/sdcard/capture.png")
    adb("pull", "/sdcard/capture.png", dest)
    print("CAPTURED", dest, os.path.getsize(dest), "bytes", flush=True)


def first_edit_text():
    xml = dump()
    for n in re.finditer(r'<node\b([^>]+)/?>', xml):
        if 'class="android.widget.EditText"' not in n.group(0):
            continue
        attrs = dict(re.findall(r'(\w[\w:-]*)="([^"]*)"', n.group(1)))
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", attrs.get("bounds", ""))
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def add_event(quick_text):
    w, h = screen_size()
    if not tap_text("+", timeout=3, exact=True):
        tap_xy(w - 110, h - 110)  # FloatingActionButton
    time.sleep(0.5)
    field = first_edit_text()
    if not field:
        raise RuntimeError("Quick add field not found")
    tap_xy(*field)
    type_text(quick_text)
    # Dismiss the soft keyboard so the next tap reaches the Compose button.
    adb("shell", "input", "keyevent", "111", check=False)
    time.sleep(0.35)
    if not tap_text("Apply", timeout=6):
        raise RuntimeError("Apply button not found")
    for _ in range(6):
        if tap_text("Save event", timeout=2):
            time.sleep(0.5)
            return
        swipe_up()
    raise RuntimeError("Save event button not found")


def main():
    wait_boot()
    for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        adb("shell", "settings", "put", "global", key, "0", check=False)
    adb("shell", "cmd", "uimode", "night", "yes", check=False)
    adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS", check=False)
    adb("shell", "am", "force-stop", PKG)
    adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity")
    time.sleep(5)

    w, h = screen_size()
    shot("02-onboarding.png")
    # Onboarding is a ModalBottomSheet above the voice overlay: dismiss it first.
    if not tap_text("Continue", timeout=10):
        swipe_up()
        tap_text("Continue", timeout=8)
    time.sleep(0.8)

    shot("01-voice.png")
    if not tap_text("Tap anywhere to continue", timeout=6):
        tap_xy(w // 2, int(h * 0.45))
    time.sleep(0.6)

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
            adb("shell", "input", "keyevent", "111", check=False)
            for _ in range(3):
                back()

    adb("shell", "am", "force-stop", PKG)
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity")
    time.sleep(4)
    # Suppress the second-launch greeting for clean view captures.
    if find(dump(), "Tap anywhere to continue") or find(dump(), "Good "):
        if not tap_text("Tap anywhere to continue", timeout=4):
            tap_xy(w // 2, int(h * 0.45))
        time.sleep(0.5)

    shot("03-orbit.png")
    for label, name in [("List", "04-list.png"), ("Month", "05-month.png")]:
        if tap_text(label, timeout=6, exact=True):
            time.sleep(0.7)
            shot(name)
        else:
            print("VIEW SKIP", label, flush=True)
    if tap_text("Orbit", timeout=6, exact=True) and tap_text("Settings", timeout=6):
        time.sleep(0.7)
        shot("06-settings.png")
    else:
        print("SETTINGS SKIP", flush=True)
    back()
    if not tap_text("+", timeout=3, exact=True):
        tap_xy(w - 110, h - 110)
    time.sleep(0.7)
    field = first_edit_text()
    if field:
        tap_xy(*field)
        type_text("Dentist tomorrow 15:00")
        adb("shell", "input", "keyevent", "111", check=False)
        time.sleep(0.8)
    shot("07-editor.png")
    print("SCREEN CAPTURE COMPLETE", flush=True)


if __name__ == "__main__":
    sys.exit(main())
