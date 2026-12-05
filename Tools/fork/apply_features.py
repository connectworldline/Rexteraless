#!/usr/bin/env python3
"""Подключает фичи форка к исходникам Exteraless точечными заменами по якорям.
FORK_FEATURES=font,neon (по умолчанию все). Идемпотентно; не найденный или неуникальный якорь = файл не меняется."""
import os, sys

ROOT = "TMessagesProj/src/main/java/"
APPEARANCE = ROOT + "app/exteraless/settings/OpenExteraAppearanceActivity.java"
ANDROID_UTILS = ROOT + "org/telegram/messenger/AndroidUtilities.java"
IMAGE_RECEIVER = ROOT + "org/telegram/messenger/ImageReceiver.java"

def patch(path, edits, mark):
    src = open(path, encoding="utf-8").read()
    if mark in src:
        print(f"[{mark}] {path}: already patched")
        return True
    for old, new in edits:
        if src.count(old) != 1:
            print(f"[{mark}] {path}: anchor count={src.count(old)} for {old[:70]!r} -> SKIPPED (file untouched)")
            return False
        src = src.replace(old, new)
    open(path, "w", encoding="utf-8").write(src)
    print(f"[{mark}] {path}: patched")
    return True

def font():
    M = "FORK_CUSTOM_FONT"
    ok = patch(ANDROID_UTILS, [
        ("        return typefaceCache.computeIfAbsent(assetPath, path -> {\n            try {",
         "        return typefaceCache.computeIfAbsent(assetPath, path -> {\n"
         "            // " + M + "\n"
         "            Typeface forkFont = app.exteraless.design.CustomFont.forAsset(path);\n"
         "            if (forkFont != null) {\n                return forkFont;\n            }\n            try {"),
        ("            if (SharedConfig.useSystemBoldFont && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {",
         "            if (SharedConfig.useSystemBoldFont && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P\n"
         "                    && !app.exteraless.design.CustomFont.isEnabled()) {"),
    ], M)
    ok &= patch(APPEARANCE, [
        ("    private int fabShapeRow;\n",
         "    private int fabShapeRow;\n    private int customFontRow; // " + M + "\n"),
        ('        useSystemFontsRow = addRow("useSystemFonts");\n',
         '        useSystemFontsRow = addRow("useSystemFonts");\n        customFontRow = addRow("customFont");\n'),
        ("    protected void onItemClick(View view, int position, float x, float y) {\n",
         "    protected void onItemClick(View view, int position, float x, float y) {\n"
         "        if (position == customFontRow) {\n"
         "            app.exteraless.design.CustomFont.showDialog(this);\n"
         "            return;\n"
         "        }\n"),
        ("                    || position == emojiSetsRow || position == pillStackRow || position == playerStyleRow || position == hidingRow) {\n                return TYPE_DETAIL_SETTINGS;",
         "                    || position == emojiSetsRow || position == pillStackRow || position == playerStyleRow || position == hidingRow\n"
         "                    || position == customFontRow) {\n                return TYPE_DETAIL_SETTINGS;"),
        ("                    if (position == appNavigationRow) {\n                        cell.setTextAndValueAndIcon(getString(R.string.OEAppearanceNavigation)",
         "                    if (position == customFontRow) {\n"
         "                        cell.setTextAndValueAndIcon(\"Свой шрифт\", app.exteraless.design.CustomFont.describe(), R.drawable.msg_sticker, true);\n"
         "                    } else if (position == appNavigationRow) {\n                        cell.setTextAndValueAndIcon(getString(R.string.OEAppearanceNavigation)"),
        ("    protected void onItemClick(View view, int position, float x, float y) {\n        if (position == customFontRow) {",
         "    public void onActivityResultFragment(int requestCode, int resultCode, android.content.Intent data) {\n"
         "        if (app.exteraless.design.CustomFont.handleResult(requestCode, resultCode, data)) {\n"
         "            if (listAdapter != null) {\n                listAdapter.notifyDataSetChanged();\n            }\n            return;\n        }\n"
         "        super.onActivityResultFragment(requestCode, resultCode, data);\n    }\n\n"
         "    @Override\n    protected void onItemClick(View view, int position, float x, float y) {\n        if (position == customFontRow) {"),
    ], M)
    return ok

def neon():
    M = "FORK_NEON"
    ok = patch(IMAGE_RECEIVER, [
        ("    public boolean draw(Canvas canvas, BackgroundThreadDrawHolder backgroundThreadDrawHolder) {\n        boolean result = false;\n",
         "    public boolean draw(Canvas canvas, BackgroundThreadDrawHolder backgroundThreadDrawHolder) {\n        boolean result = false;\n"
         "        // " + M + "\n"
         "        if (oeIsAvatar && backgroundThreadDrawHolder == null) {\n"
         "            app.exteraless.design.NeonFrame.draw(canvas, imageX, imageY, imageW, imageH, roundRadius[0]);\n"
         "        }\n"),
    ], M)
    ok &= patch(APPEARANCE, [
        ("    private int fabShapeRow;\n",
         "    private int fabShapeRow;\n    private int neonRow; // " + M + "\n"),
        ('        useSystemFontsRow = addRow("useSystemFonts");\n',
         '        useSystemFontsRow = addRow("useSystemFonts");\n        neonRow = addRow("neonFrame");\n'),
        ("    protected void onItemClick(View view, int position, float x, float y) {\n",
         "    protected void onItemClick(View view, int position, float x, float y) {\n"
         "        if (position == neonRow) {\n"
         "            app.exteraless.design.NeonFrame.showDialog(this);\n"
         "            return;\n"
         "        }\n"),
        ("            } else if (position == fabShapeRow) {\n                return TYPE_FAB_SHAPE;\n",
         "            } else if (position == neonRow) {\n                return TYPE_DETAIL_SETTINGS;\n"
         "            } else if (position == fabShapeRow) {\n                return TYPE_FAB_SHAPE;\n"),
        ("                    TextDetailSettingsCell cell = (TextDetailSettingsCell) holder.itemView;\n",
         "                    TextDetailSettingsCell cell = (TextDetailSettingsCell) holder.itemView;\n"
         "                    if (position == neonRow) {\n"
         "                        cell.setTextAndValueAndIcon(\"Неоновая рамка аватарок\", app.exteraless.design.NeonFrame.describe(), R.drawable.msg_sticker, true);\n"
         "                        break;\n"
         "                    }\n"),
    ], M)
    return ok

FEATURES = {"font": font, "neon": neon}
wanted = [f.strip() for f in os.environ.get("FORK_FEATURES", "font,neon").split(",") if f.strip()]
ok = True
for name in wanted:
    if name in FEATURES:
        ok &= FEATURES[name]()
sys.exit(0 if ok else 1)
