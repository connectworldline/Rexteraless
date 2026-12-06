#!/usr/bin/env python3
"""Разбор лога неудачной сборки: какие наши функции виноваты.
Вывод (key=value для GITHUB_OUTPUT): ours, remaining (список функций для повторной попытки), core_bad."""
import re, sys

log = open(sys.argv[1], encoding="utf-8", errors="replace").read().splitlines()
ALL = ["font", "neon", "motion", "vinyl", "bubbles", "audio", "season"]
bad, core_bad, ours, privacy_bad = set(), False, False, False
for i, line in enumerate(log):
    if "error:" not in line and "Duplicate class" not in line:
        continue
    ctx = " ".join(log[i:i + 4])
    hit = False
    if re.search(r"crashlytics", ctx, re.I):
        privacy_bad = hit = True
    if re.search(r"ThemeSpec|ThemeFormatException|DesignSystemId", line):
        core_bad = hit = True
    if re.search(r"CustomFont|customFont", ctx) or "AndroidUtilities.java" in line:
        bad.add("font"); hit = True
    if re.search(r"NeonFrame|neonRow", ctx) or "ImageReceiver.java" in line:
        bad.add("neon"); hit = True
    if re.search(r"MotionCues|motionRow", ctx) or "LaunchActivity.java" in line:
        bad.add("motion"); hit = True
    if re.search(r"VinylPlayer|vinylRow", ctx) or re.search(r"(CoverImage|PlayerStyle|PlayerSheet)\.java", line):
        bad.add("vinyl"); hit = True
    if re.search(r"GiftBubbles|bubblesRow", ctx) or "ProfileGiftsView.java" in line:
        bad.add("bubbles"); hit = True
    if re.search(r"AudioEmoji|audioEmojiRow", ctx) or "EmojiAnimationsOverlay.java" in line:
        bad.add("audio"); hit = True
    if re.search(r"SeasonalTheme|seasonRow", ctx):
        bad.add("season"); hit = True
    if "OpenExteraAppearanceActivity" in line and not (set(ALL) & bad):
        bad.update(ALL); hit = True
    ours = ours or hit
# Ошибки Gradle/R8 без "error:" (например, дубликаты классов Crashlytics)
whole = "\n".join(log)
if re.search(r"crashlytics", whole, re.I) and re.search(r"defined multiple times|Duplicate class|crashlytics.*(not found|could not)", whole, re.I):
    privacy_bad = ours = True
remaining = [f for f in ALL if f not in bad]
print("ours=" + ("true" if ours else "false"))
print("remaining=" + ",".join(remaining))
print("core_bad=" + ("true" if core_bad else "false"))
print("privacy=" + ("false" if privacy_bad else "true"))
