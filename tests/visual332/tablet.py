# SPDX-License-Identifier: GPL-3.0-only
"""Regression checks for a 1200 × 1920 tablet. Use the preview APK only."""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

serial = os.environ.get("ANDROID_SERIAL", "")
if not re.fullmatch(r"emulator-\d+", serial):
    raise SystemExit("Disposable emulator required")
adb = [Path(os.environ["ANDROID_HOME"]) / "platform-tools/adb.exe", "-s", serial]
package = "app.kadraipreview332"


def shell(*args):
    return subprocess.check_output([*adb, "shell", *map(str, args)]).decode().strip()


def ui():
    time.sleep(.6)
    xml = subprocess.check_output([*adb, "exec-out", "uiautomator", "dump", "/dev/tty"])
    root = ET.fromstring(xml[xml.index(b"<?xml"):xml.index(b"</hierarchy>")+12])
    return {n.get("text"): list(map(int, re.findall(r"\d+", n.get("bounds"))))
            for n in root.iter() if n.get("package") == package and n.get("text")}


def tap(label):
    l, t, r, b = ui()[label]
    shell("input", "tap", (l+r)//2, (t+b)//2)


def open_thread(parts, delay):
    shell("am", "start", "-S", "-W", "-n", package+"/.HistoryActivity",
          "--ez", "demo", "true", "--ez", "branch", "true", "--ez", "open", "true",
          "--ei", "parts", parts, "--ei", "delayMs", delay)


def verify():
    for parts, delay in [(1, 0), (1, 700), (5, 350)]:
        open_thread(parts, delay)
        time.sleep(1 + parts * delay / 1000)
        state = ui()
        answer = state["К 17 прибавим 3, затем ещё 5. Получим 25."]
        details = state["Детали и действия"]
        assert answer[3] <= details[1] and details[3]-details[1] >= 84, state
        print("PASS last message and actions visible", parts, delay, flush=True)
    open_thread(5, 1200)
    time.sleep(2)
    shell("input", "swipe", 1250, 260, 1250, 950, 360)
    time.sleep(5)
    state = ui()
    assert "Детали и действия" not in state and any("Исходный снимок" in t for t in state), state
    print("PASS manual scroll retained while previews load", flush=True)
    shell("am", "start", "-S", "-W", "-n", package+"/.OptionsActivity", "--es", "screen", "models")
    tap("Одна модель")
    tap("По предмету и уровню")
    state = ui()
    assert "OpenAI · GPT-5.4 nano / mini" in state and any(t.startswith("Модель для ручного режима") for t in state)
    tap("По предмету и уровню")
    tap("Одна модель")
    state = ui()
    assert any(t.startswith("Основная модель · ") for t in state) and "OpenAI · GPT-5.4 nano / mini" not in state
    print("PASS model role changes before saving", flush=True)


def previous(option):
    v = shell("wm", option)
    return v.split()[-1] if "Override" in v else "reset"


size, density = previous("size"), previous("density")
rotation = shell("wm", "user-rotation").split()
try:
    shell("run-as", package, "rm", "-f", "files/large")
    shell("cmd", "locale", "set-app-locales", package, "--locales", "ru")
    shell("wm", "size", "1200x1920")
    shell("wm", "density", 280)
    shell("wm", "user-rotation", "lock", 1)
    time.sleep(1)
    verify()
finally:
    shell("wm", "user-rotation", *rotation)
    shell("wm", "size", size)
    shell("wm", "density", density)
