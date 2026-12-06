#!/usr/bin/env python3
"""Приватность: убирает Firebase Crashlytics из сборки целиком (плагин, зависимость), выключает логику отправки,
скрывает мёртвый переключатель. Идемпотентно; неуникальный якорь = файл не меняется."""
import sys

def edit(path, edits, mark):
    src = open(path, encoding="utf-8").read()
    if mark in src:
        print(f"[privacy] {path}: already patched")
        return True
    for old, new in edits:
        if src.count(old) != 1:
            print(f"[privacy] {path}: anchor count={src.count(old)} for {old[:60]!r} -> SKIPPED")
            return False
        src = src.replace(old, new)
    open(path, "w", encoding="utf-8").write(src)
    print(f"[privacy] {path}: patched")
    return True

ok = True
# Gradle: без плагина и библиотеки Crashlytics
ok &= edit("TMessagesProj/build.gradle", [
    ("    id 'com.google.firebase.crashlytics'\n", "    // FORK_PRIVACY: crashlytics removed\n"),
    ("    implementation 'com.google.firebase:firebase-crashlytics'\n", ""),
], "FORK_PRIVACY")
ok &= edit("build.gradle", [
    ("    id 'com.google.firebase.crashlytics' version '3.0.8' apply false\n", "    // FORK_PRIVACY: crashlytics removed\n"),
], "FORK_PRIVACY")
# Логика: отправка краш-отчётов невозможна ни при каких настройках
ok &= edit("TMessagesProj/src/main/java/tw/nekomimi/nekogram/utils/AndroidUtil.java", [
    ("        return !BuildConfig.DEBUG\n                && app.exteraless.general.GeneralConfig.crashReports();",
     "        return false; // FORK_PRIVACY: crash reports are never sent"),
], "FORK_PRIVACY")
# UI: убрать переключатель, который теперь ничего не делает
ok &= edit("TMessagesProj/src/main/java/app/exteraless/settings/OpenExteraOtherActivity.java", [
    ('        crashReportsRow = addRow("crashReports");\n', "        crashReportsRow = -1; // FORK_PRIVACY\n"),
], "FORK_PRIVACY")

# Crashlytics мог прийти транзитивно (R8: "defined multiple times"). Исключаем библиотеку из ВСЕХ конфигураций.
GRADLE = "TMessagesProj/build.gradle"
EXCLUDE = """
// FORK_PRIVACY_EXCLUDE: Crashlytics must never be on the classpath (telemetry-free build)
configurations.configureEach {
    exclude group: 'com.google.firebase', module: 'firebase-crashlytics'
    exclude group: 'com.google.firebase', module: 'firebase-crashlytics-ndk'
    exclude group: 'com.google.firebase', module: 'firebase-crashlytics-buildtools'
}
"""
g = open(GRADLE, encoding="utf-8").read()
if "FORK_PRIVACY_EXCLUDE" in g:
    print(f"[privacy] {GRADLE}: exclude already present")
else:
    open(GRADLE, "w", encoding="utf-8").write(g.rstrip("\n") + "\n" + EXCLUDE)
    print(f"[privacy] {GRADLE}: crashlytics excluded from all configurations")

sys.exit(0 if ok else 1)
