#!/usr/bin/env python3
"""エミュレータで、キーボードの位置と入力を確かめる（.github/workflows/e2e.yml）。

⌫ と ⏎ の色から実際のキーの位置を画面上で探すので、位置がずれても重なっても気付ける。
"""
import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

from PIL import Image

PACKAGE = "io.github.stmtk1.codekeyboard"
IME = f"{PACKAGE}/.CodeKeyboardService"
APK = "app/build/outputs/apk/debug/app-debug.apk"
OUT = pathlib.Path("test-reports/e2e")
ACCENT = (0xF6, 0xDD, 0xB6)  # KeyboardView.kt の Style.ACCENT（明るい配色）


def adb(*args, binary=False):
    r = subprocess.run(["adb", *args], check=True, capture_output=True)
    return r.stdout if binary else r.stdout.decode()


def shell(command):
    return adb("shell", command)


def screenshot(name):
    path = OUT / f"{name}.png"
    path.write_bytes(adb("exec-out", "screencap", "-p", binary=True))
    return Image.open(path).convert("RGB")


def wait_for(what, check, seconds=60):
    end = time.time() + seconds
    while time.time() < end:
        value = check()
        if value:
            return value
        time.sleep(1)
    screenshot("timeout")
    raise SystemExit(f"::error::時間切れ: {what}")


def accent_keys(image):
    """アクセント色のキー（⌫ と ⏎）の上端・下端・左端・右端を、上から順に返す。"""
    w, h = image.size
    px = image.load()
    x = w - w // 40  # どちらのキーも右端にある
    found, start = [], None
    for y in range(h // 3, h):
        hit = px[x, y] == ACCENT
        if hit and start is None:
            start = y
        if start is not None and (not hit or y == h - 1):
            if y - start > 20:
                found.append((start, y))
            start = None
    return found


def text():
    shell("uiautomator dump /sdcard/ui.xml")
    for node in ET.fromstring(shell("cat /sdcard/ui.xml")).iter("node"):
        if "EditText" in node.get("class"):
            return node.get("text")
    return None


def field():
    shell("uiautomator dump /sdcard/ui.xml")
    for node in ET.fromstring(shell("cat /sdcard/ui.xml")).iter("node"):
        if "EditText" in node.get("class"):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def check(name, overlay):
    shell(f"cmd overlay enable-exclusive --category {overlay}")
    time.sleep(5)
    shell(f"am force-stop {PACKAGE}")
    shell(f"ime enable {IME}")
    shell(f"ime set {IME}")
    shell(f"am start -W -n {PACKAGE}/.SetupActivity")
    x, y = wait_for("入力欄", field)
    shell(f"input tap {x} {y}")

    def keys():
        found = accent_keys(screenshot(name))
        return found if len(found) == 2 else None

    (del_top, del_bottom), (enter_top, enter_bottom) = wait_for(f"{name}: キーボードの表示", keys)
    w, h = Image.open(OUT / f"{name}.png").size
    bar = re.search(r"type=navigationBars[^\n]*?frame=\[\d+,(\d+)\]\[\d+,(\d+)\]", shell("dumpsys window"))
    assert bar, "ナビゲーションバーの位置がわかりません"
    bar_top = int(bar[1])
    print(f"::notice::{name}: 画面 {w}x{h} ⌫ {del_top}-{del_bottom} ⏎ {enter_top}-{enter_bottom} バー {bar_top}-{bar[2]}")
    assert bar_top < h, "ナビゲーションバーが表示されていません"
    assert enter_bottom <= bar_top, f"{name}: 一番下の行がナビゲーションバーと重なっています"
    assert abs((enter_bottom - enter_top) - (del_bottom - del_top)) <= 3, f"{name}: 一番下の行が欠けています"

    # ⌫ と ⏎ の行の間隔から、ほかの行の位置を求める
    row = enter_top - del_top
    bottom = (enter_top + enter_bottom) // 2

    def tap(column, count, up):
        shell(f"input tap {int((column + 0.5) * w / count)} {bottom - up * row}")
        time.sleep(0.2)

    def letters(s):
        for c in s:
            for up, keys_in_row in ((3, "qwertyuiop"), (2, "asdfghjkl;")):
                if c in keys_in_row:
                    tap(keys_in_row.index(c), 10, up)

    letters("if")
    tap(0, 10, 6)  # (
    tap(1, 10, 6)  # )
    tap(8, 10, 6)  # \
    letters("qa")
    shell(f"input tap {int(w * 0.93)} {bottom - row}")  # ⌫
    typed = wait_for("英語の入力", lambda: (t := text()) and t == "if()\\q" and t)
    print(f"::notice::{name}: 入力 {typed}")

    shell(f"input tap {int(w * 0.175)} {bottom}")  # A / あ
    letters("ryuuou")
    time.sleep(1)
    screenshot(f"{name}-japanese")
    shell(f"input tap {int(w * 0.54)} {bottom}")  # 変換
    shell(f"input tap {int(w * 0.91)} {bottom}")  # 確定
    typed = wait_for("日本語の入力", lambda: (t := text()) and len(t) == 8 and t)
    print(f"::notice::{name}: 変換 {typed}")
    assert typed[6:] in ("龍王", "竜王"), typed
    shell(f"input tap {int(w * 0.175)} {bottom}")  # 英語に戻す


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    adb("install", "-r", APK)
    shell("settings put secure show_ime_with_hard_keyboard 1")
    shell("settings put global hide_error_dialogs 1")
    shell("cmd uimode night no")
    check("gesture", "com.android.internal.systemui.navbar.gestural")
    check("buttons", "com.android.internal.systemui.navbar.threebutton")


if __name__ == "__main__":
    try:
        main()
    except (AssertionError, subprocess.CalledProcessError) as e:
        raise SystemExit(f"::error::{e} {getattr(e, 'stderr', b'') or ''}")
