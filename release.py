#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
NetworkToolkit 统一发布脚本（一键完成全部步骤）。

每次运行自动递增版本，并同步到：
  - version.txt（唯一版本源）
  - Version.java（界面标题 / API 测试器标题 / UA）
  - jpackage app-image 的 ProductVersion / FileVersion
  - 最终单文件 exe 的 Windows 版本资源
  - 使用说明.txt

步骤：
  1. 递增版本
  2. build.py --no-bump  → 编译 + jpackage app-image
  3. pack_payload.py     → 加密打包整个 app-image 为 payload.bin
  4. PyInstaller         → 启动器 + 载荷 → 单文件 NetworkToolkit.exe

用法：
  python release.py              # 递增版本并发布
  python release.py --no-bump    # 用当前版本重新发布
  python release.py --set 5.1.0  # 显式设版本
"""
import argparse
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
VERSION_FILE = ROOT / "version.txt"
DIST_APP = ROOT / "dist" / "NetworkToolkit"
DIST_SINGLE = ROOT / "dist_release"
PAYLOAD = ROOT / "build" / "payload.bin"
VERSION_RC = ROOT / "build" / "version_rc.txt"
ICON = ROOT / "assets" / "app_icon.ico"
PY = sys.executable


def read_version() -> str:
    return VERSION_FILE.read_text(encoding="utf-8").strip()


def write_version(v: str) -> None:
    VERSION_FILE.write_text(v + "\n", encoding="utf-8")


def bump(v: str) -> str:
    m = re.fullmatch(r"(\d+)\.(\d+)\.(\d+)", v)
    if not m:
        raise SystemExit(f"版本号格式错误: {v}")
    a, b, c = m.groups()
    return f"{a}.{b}.{int(c) + 1}"


def run(cmd: list[str], cwd: Path | None = None) -> None:
    print("  >", " ".join(str(x) for x in cmd))
    subprocess.run([str(x) for x in cmd], check=True,
                   cwd=str(cwd) if cwd else None)


def write_version_resource(v: str) -> None:
    """生成 PyInstaller Windows 版本资源文件（中文用 unicode 转义）。"""
    parts = [int(x) for x in v.split(".")]
    while len(parts) < 4:
        parts.append(0)
    fv = tuple(parts[:4])
    company = "夸父逐日小分队"
    desc = "万能网络小工具"
    copy = "版权所有 (C) 2026 夸父逐日小分队"
    q = lambda s: "u'" + s.replace("\\", "\\\\").replace("'", "\\'").encode("unicode_escape").decode("ascii") + "'"
    content = f"""VSVersionInfo(
  ffi=FixedFileInfo(
    filevers={fv}, prodvers={fv}, mask=0x3f, flags=0x0,
    OS=0x40004, fileType=0x1, subtype=0x0, date=(0, 0)),
  kids=[
    StringFileInfo([StringTable('040904B0', [
      StringStruct(u'CompanyName', {q(company)}),
      StringStruct(u'FileDescription', {q(desc)}),
      StringStruct(u'FileVersion', u'{v}'),
      StringStruct(u'InternalName', u'NetworkToolkit'),
      StringStruct(u'LegalCopyright', {q(copy)}),
      StringStruct(u'OriginalFilename', u'NetworkToolkit.exe'),
      StringStruct(u'ProductName', {q(desc)}),
      StringStruct(u'ProductVersion', u'{v}')])]),
    VarFileInfo([VarStruct(u'Translation', [1033, 1200])])
  ])
"""
    VERSION_RC.parent.mkdir(parents=True, exist_ok=True)
    VERSION_RC.write_text(content, encoding="utf-8")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--no-bump", action="store_true")
    ap.add_argument("--set", dest="set_ver")
    args = ap.parse_args()

    cur = read_version()
    if args.set_ver:
        v = args.set_ver
        write_version(v)
    elif args.no_bump:
        v = cur
    else:
        v = bump(cur)
        write_version(v)
    print(f"[版本] {v}")

    if not ICON.exists():
        raise SystemExit(f"缺少图标资源：{ICON}，请先运行 make_icon.py")

    print("[1/4] 构建 app-image")
    run([PY, str(ROOT / "build.py"), "--no-bump"], cwd=ROOT)

    print("[2/4] 加密打包载荷")
    run([PY, str(ROOT / "pack_payload.py"), str(DIST_APP), str(PAYLOAD)], cwd=ROOT)

    print("[3/4] 生成版本资源")
    write_version_resource(v)

    print("[4/4] PyInstaller 单文件启动器")
    if DIST_SINGLE.exists():
        shutil.rmtree(DIST_SINGLE)
    launcher_build = ROOT / "build_launcher"
    if launcher_build.exists():
        shutil.rmtree(launcher_build)
    run([PY, "-m", "PyInstaller", "--onefile", "--noconsole",
         "--name", "NetworkToolkit",
         "--distpath", str(DIST_SINGLE),
         "--workpath", str(launcher_build),
         "--specpath", str(ROOT / "build"),
         "--version-file", str(VERSION_RC),
         "--icon", str(ICON),
         "--add-data", f"{PAYLOAD};.",
         str(ROOT / "launcher.py")], cwd=ROOT)

    exe = DIST_SINGLE / "NetworkToolkit.exe"
    print(f"\n完成：版本 {v}")
    print(f"  单文件：{exe}  ({exe.stat().st_size / 1024 / 1024:.1f} MB)")
    print(f"  双击后解压到同级 NetworkToolkit/ 目录，仅显示 history_record 与 NetworkToolkit.exe")


if __name__ == "__main__":
    main()
