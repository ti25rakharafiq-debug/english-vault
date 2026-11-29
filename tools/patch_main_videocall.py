#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Tambal MainActivity.kt secara aman (berbasis anchor, all-or-nothing untuk bagian wajib).
Pemakaian: python3 patch_main.py <MainActivity.kt> <blok_kotlin.txt> [file_backup]
"""
import re
import sys

path, block_path = sys.argv[1], sys.argv[2]
backup = sys.argv[3] if len(sys.argv) > 3 else path + ".bak_videocall"
src = open(path, encoding="utf-8").read()
block = open(block_path, encoding="utf-8").read()

if "EV_VIDEOCALL_PATCH" in src:
    print("[skip] MainActivity.kt sudah memuat patch Video Call.")
    sys.exit(0)

orig = src
failed = []


def once(s, old, new, name, required=True):
    n = s.count(old)
    if n != 1:
        print("[%s] %s: anchor ditemukan %dx (butuh tepat 1x)" % ("GAGAL" if required else "lewati", name, n))
        if required:
            failed.append(name)
        return s
    print("[ok] " + name)
    return s.replace(old, new, 1)


def once_re(s, pattern, repl, name, required=True):
    found = re.findall(pattern, s)
    if len(found) != 1:
        print("[%s] %s: pola ditemukan %dx (butuh tepat 1x)" % ("GAGAL" if required else "lewati", name, len(found)))
        if required:
            failed.append(name)
        return s
    print("[ok] " + name)
    return re.sub(pattern, repl, s, count=1)


# 1. blok fungsi/field (wajib)
src = once(src, "    private fun dp(v: Int): Int = LiquidGlassTheme.dp(this, v)\n",
           block + "    private fun dp(v: Int): Int = LiquidGlassTheme.dp(this, v)\n", "blok Video Call")

# 2. intersep tab 99 di renderScreen (wajib)
src = once(src, "    private fun renderScreen() {\n",
           "    private fun renderScreen() {\n"
           "        if (activeTab == evVideoCallTab) {\n"
           "            activeTab = evPrevTab\n"
           "            rootLayout.post { openMascotVideoCall() }\n"
           "        } else {\n"
           "            evPrevTab = activeTab\n"
           "        }\n", "renderScreen hook")

# 3. tombol di menu shortcut maskot (wajib)
src = once_re(
    src,
    r'(ElephantShortcut\(4,\s*"[^"]*",\s*"Tutor AI",\s*"#8B5CF6"\))',
    lambda m: m.group(1) + ',\n            ElephantShortcut(evVideoCallTab, "\U0001F4DE", "Video Call Maskot Gajah", "#EF4444")',
    "menu shortcut maskot")

# 4. kartu di Tab Belajar (wajib)
src = once(src, "        pageContainer.addView(mascotLessonBtn)\n",
           "        pageContainer.addView(mascotLessonBtn)\n"
           "        pageContainer.addView(spaceH(10))\n"
           "        pageContainer.addView(buildVideoCallCard())\n", "kartu Tab Belajar")

# opsional: kartu di Tab Tutor, cleanup onDestroy, prefer offline
src = once(src, "        pageContainer.addView(answerCard)\n",
           "        pageContainer.addView(answerCard)\n"
           "        pageContainer.addView(spaceH(10))\n"
           "        pageContainer.addView(buildVideoCallCard())\n", "kartu Tab Tutor", required=False)
src = once(src, "    override fun onDestroy() {\n",
           "    override fun onDestroy() {\n"
           "        videoCallDialog?.let {\n"
           "            it.onClosed = null\n"
           "            it.dismiss()\n"
           "        }\n", "cleanup onDestroy", required=False)
src = once(src, "                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)\n",
           "                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)\n"
           "                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)\n", "prefer offline STT", required=False)

if failed:
    print("\nPATCH DIBATALKAN (file tidak diubah). Anchor gagal: " + ", ".join(failed))
    sys.exit(3)

if (src.count("{") - src.count("}")) != (orig.count("{") - orig.count("}")):
    print("PATCH DIBATALKAN: keseimbangan kurung kurawal berubah.")
    sys.exit(4)

open(backup, "w", encoding="utf-8").write(orig)
open(path, "w", encoding="utf-8").write(src)
print("MainActivity.kt berhasil ditambal (backup: %s)" % backup)
