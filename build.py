#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
NetworkToolkit 统一构建脚本。

每次运行自动递增修订版本号（version.txt），并把同一版本同步到：
  1. Version.NUMBER        —— 界面标题 / API 测试器标题 / UA
  2. jpackage --app-version —— exe 的 ProductVersion / FileVersion
  3. 使用说明.txt 的版本行

用法：
  python build.py            # 递增修订号并构建（默认）
  python build.py --no-bump  # 用当前版本重新构建，不递增
  python build.py --set 5.1.0  # 显式设定版本（下一步构建使用）

构建步骤：javac → jar → （复用/生成 jlink runtime）→ jpackage app-image → 恢复资源。
"""
import argparse
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SRC = ROOT / "src"
BUILD = ROOT / "build"
CLASSES = BUILD / "classes"
INPUT = BUILD / "input"
RUNTIME = BUILD / "runtime"
DIST = ROOT / "dist"
APP = DIST / "NetworkToolkit"
VERSION_FILE = ROOT / "version.txt"
VERSION_JAVA = SRC / "Version.java"
README = ROOT / "使用说明.txt"
ASSETS = ROOT / "assets"
ICON = ASSETS / "app_icon.ico"
ICON_PNG = ASSETS / "app_icon_256.png"

JDK = Path(r"C:\Program Files\Java\jdk-25")
JAVAC = JDK / "bin" / "javac.exe"
JAR = JDK / "bin" / "jar.exe"
JLINK = JDK / "bin" / "jlink.exe"
JPACKAGE = JDK / "bin" / "jpackage.exe"
JMODULES = "java.desktop,java.logging,java.prefs,java.net.http,jdk.crypto.cryptoki"

# 交付包里需原样保留的资源目录（使用说明由源码根同步，不从此备份恢复）
KEEP_DIRS = ["docs"]
KEEP_FILES = []


def read_version() -> str:
    return VERSION_FILE.read_text(encoding="utf-8").strip()


def write_version(v: str) -> None:
    VERSION_FILE.write_text(v + "\n", encoding="utf-8")


def bump_patch(v: str) -> str:
    m = re.fullmatch(r"(\d+)\.(\d+)\.(\d+)", v)
    if not m:
        raise SystemExit(f"版本号格式须为 主.次.修订（如 5.0.0），当前：{v}")
    a, b, c = m.groups()
    return f"{a}.{b}.{int(c) + 1}"


def sync_version(v: str) -> None:
    """把版本写进 Version.java 常量与使用说明标题行。"""
    text = VERSION_JAVA.read_text(encoding="utf-8")
    text2 = re.sub(r'(static final String NUMBER = \")[^\"]+(\";)',
                   lambda m: m.group(1) + v + m.group(2), text)
    if not re.search(r'static final String NUMBER = \"' + re.escape(v) + r'\";', text2):
        raise SystemExit("未能更新 Version.java 的 NUMBER 常量，请检查文件格式")
    if text2 != text:
        VERSION_JAVA.write_text(text2, encoding="utf-8")

    if README.exists():
        r = README.read_text(encoding="utf-8")
        r2 = re.sub(r'(万能网络小工具 v)[\d.]+', lambda m: m.group(1) + v, r, count=1)
        README.write_text(r2, encoding="utf-8")


def run(cmd: list[str], cwd: Path | None = None) -> None:
    print("  >", " ".join(str(x) for x in cmd), f"(cwd={cwd})" if cwd else "")
    subprocess.run([str(x) for x in cmd], check=True, cwd=str(cwd) if cwd else None)


def snapshot_resources(tmp: Path) -> None:
    """打包前备份需保留的资源（打包会重建整个 APP 目录）。"""
    tmp.mkdir(parents=True, exist_ok=True)
    for d in KEEP_DIRS:
        src = APP / d
        if src.exists():
            shutil.copytree(src, tmp / d, dirs_exist_ok=True)
    for f in KEEP_FILES:
        src = APP / f
        if src.exists():
            shutil.copy2(src, tmp / f)


def restore_resources(tmp: Path) -> None:
    for d in KEEP_DIRS:
        if (tmp / d).exists():
            shutil.copytree(tmp / d, APP / d, dirs_exist_ok=True)
    for f in KEEP_FILES:
        if (tmp / f).exists():
            shutil.copy2(tmp / f, APP / f)
    # 使用说明从源码根同步（含最新版本号），避免旧备份覆盖
    if README.exists():
        shutil.copy2(README, APP / "使用说明.txt")
    # 历史配置目录保持存在但为空——不默认自带任何调用报文
    (APP / "history_record").mkdir(parents=True, exist_ok=True)
    cfg = APP / "history_record"
    for p in cfg.glob("*.cfg"):
        p.unlink()


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--no-bump", action="store_true", help="不递增版本，用当前版本构建")
    ap.add_argument("--set", dest="set_ver", help="显式设定版本号")
    args = ap.parse_args()

    if args.set_ver:
        write_version(args.set_ver)
        v = args.set_ver
        print(f"[版本] 显式设定为 {v}（本次构建使用该版本）")
    else:
        cur = read_version()
        v = cur if args.no_bump else bump_patch(cur)
        if not args.no_bump:
            write_version(v)
        print(f"[版本] {'保持' if args.no_bump else '递增'} → {v}")

    sync_version(v)

    for icon in (ICON, ICON_PNG):
        if not icon.exists():
            raise SystemExit(f"缺少图标资源：{icon}，请先运行 make_icon.py")

    print("[1/5] 备份交付资源")
    tmp = BUILD / "_keep"
    if tmp.exists():
        shutil.rmtree(tmp)
    snapshot_resources(tmp)

    print("[2/5] 编译源码")
    if CLASSES.exists():
        shutil.rmtree(CLASSES)
    CLASSES.mkdir(parents=True, exist_ok=True)
    run([JAVAC, "-encoding", "UTF-8", "-Xlint:all", "-d", CLASSES] + sorted(SRC.glob("*.java")))

    print("[3/5] 生成 JAR")
    shutil.copy2(ICON_PNG, CLASSES / "app_icon.png")
    INPUT.mkdir(parents=True, exist_ok=True)
    jar_path = INPUT / "NetworkToolkit.jar"
    if jar_path.exists():
        jar_path.unlink()
    run([JAR, "--create", "--file", jar_path, "--main-class", "NetworkToolkitGUI", "."],
        cwd=CLASSES)

    print("[4/5] 生成裁剪运行时（如不存在）")
    if not (RUNTIME / "bin" / "java.exe").exists():
        if RUNTIME.exists():
            shutil.rmtree(RUNTIME)
        run([JLINK, "--add-modules", JMODULES, "--strip-debug", "--no-header-files",
             "--no-man-pages", "--compress=2", "--output", RUNTIME])

    print("[5/5] jpackage 打包 + 恢复资源")
    if APP.exists():
        shutil.rmtree(APP)
    run([JPACKAGE, "--type", "app-image", "--name", "NetworkToolkit",
         "--app-version", v, "--vendor", "夸父逐日小分队",
         "--copyright", f"版权所有 (C) 2026 夸父逐日小分队",
         "--icon", ICON,
         "--input", INPUT, "--main-jar", "NetworkToolkit.jar",
         "--main-class", "NetworkToolkitGUI", "--runtime-image", RUNTIME,
         "--dest", DIST])
    restore_resources(tmp)

    print(f"\n完成：版本 {v} → {APP}")
    print(f"  exe: {APP / 'NetworkToolkit.exe'}")
    print(f"  界面版本 / exe 版本均为 {v}")


if __name__ == "__main__":
    main()
