#!/usr/bin/env python3
"""Разбор лога неудачной сборки: какие наши функции виноваты.
Вывод (key=value для GITHUB_OUTPUT): ours, remaining (список функций для повторной попытки), core_bad."""
import re, sys

log = open(sys.argv[1], encoding="utf-8", errors="replace").read().splitlines()
ALL = ["font", "neon"]
bad, core_bad, ours = set(), False, False
for i, line in enumerate(log):
    if "error:" not in line:
        continue
    ctx = " ".join(log[i:i + 4])
    hit = False
    if re.search(r"ThemeSpec|ThemeFormatException|DesignSystemId", line):
        core_bad = hit = True
    if re.search(r"CustomFont|customFont", ctx) or "AndroidUtilities.java" in line:
        bad.add("font"); hit = True
    if re.search(r"NeonFrame|neonRow", ctx) or "ImageReceiver.java" in line:
        bad.add("neon"); hit = True
    if "OpenExteraAppearanceActivity" in line and not ({"font", "neon"} & bad):
        bad.update(ALL); hit = True
    ours = ours or hit
remaining = [f for f in ALL if f not in bad]
print("ours=" + ("true" if ours else "false"))
print("remaining=" + ",".join(remaining))
print("core_bad=" + ("true" if core_bad else "false"))
