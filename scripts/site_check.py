#!/usr/bin/env python3
"""Render every Meridian web page at 360px and 1440px with headless Chrome.

Run on GitHub Actions (ubuntu-latest ships Chrome). Saves captures under
docs/assets/screens/web/ and prints browser console errors to ci-site.log.
"""
import os
import subprocess
import sys
import threading
import time

PAGES = ["index", "features", "design", "download"]
VIEWPORTS = [(1440, 900), (360, 800)]
OUT = "docs/assets/screens/web"
PORT = 8137


def serve():
    subprocess.run(
        [sys.executable, "-m", "http.server", str(PORT), "--bind", "127.0.0.1"],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=True
    )


def main():
    os.makedirs(OUT, exist_ok=True)
    threading.Thread(target=serve, daemon=True).start()
    time.sleep(0.8)
    chrome = "google-chrome"
    if subprocess.run(["which", chrome], capture_output=True).returncode != 0:
        chrome = "chromium"
    errors = []
    for width, height in VIEWPORTS:
        for page in PAGES:
            dest = os.path.join(OUT, "%s-%d.png" % (page, width))
            cmd = [
                chrome, "--headless=new", "--no-sandbox", "--disable-gpu",
                "--hide-scrollbars", "--virtual-time-budget=5000",
                "--enable-logging=stderr", "--log-level=0",
                "--window-size=%d,%d" % (width, height),
                "--screenshot=" + os.path.abspath(dest),
                "http://127.0.0.1:%d/%s.html" % (PORT, page),
            ]
            r = subprocess.run(cmd, capture_output=True, text=True, timeout=90)
            for line in (r.stderr or "").splitlines():
                if "CONSOLE" in line or "Uncaught" in line:
                    errors.append(line.strip())
            if os.path.exists(dest):
                print("WEB CAPTURED", dest, os.path.getsize(dest), "bytes", flush=True)
            else:
                print("WEB FAILED", dest, (r.stderr or "")[-400:], flush=True)
    if errors:
        print("BROWSER CONSOLE MESSAGES:", flush=True)
        for e in errors[:30]:
            print(" ", e, flush=True)
    else:
        print("BROWSER CONSOLE CLEAN", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
