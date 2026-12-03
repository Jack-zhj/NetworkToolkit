#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
NetworkToolkit 单文件启动器。

双击后：
  1. 在 exe 同级目录创建 NetworkToolkit/
  2. 首次运行（或版本变化）解密内嵌载荷并释放全部依赖
  3. 把除 history_record 与真正 exe 外的所有项设为「隐藏 + 系统」属性
  4. 启动真正的 NetworkToolkit/NetworkToolkit.exe

仅依赖 Python 标准库；由 PyInstaller 打成单个 exe。
"""
import ctypes
import hashlib
import hmac
import os
import struct
import subprocess
import sys
import zlib
from pathlib import Path

MAGIC = b"NTKPACK1"
PASSPHRASE = b"NetworkToolkit-KuaFuZhuRi-2026-payload-v5"

# 解压后对外可见的顶层项（其余隐藏）
VISIBLE = {"history_record", "networktoolkit.exe"}
# Windows 文件属性
FILE_ATTRIBUTE_HIDDEN = 0x2
FILE_ATTRIBUTE_SYSTEM = 0x4
FILE_ATTRIBUTE_DIRECTORY = 0x10
FILE_ATTRIBUTE_NORMAL = 0x80


def is_windows() -> bool:
    return os.name == "nt"


def payload_path() -> Path:
    """PyInstaller onefile 把附加数据放到 _MEIPASS。"""
    base = getattr(sys, "_MEIPASS", None)
    if base:
        candidate = Path(base) / "payload.bin"
        if candidate.exists():
            return candidate
    return Path(__file__).resolve().parent / "payload.bin"


def keystream(key: bytes, salt: bytes, length: int) -> bytes:
    out = bytearray()
    counter = 0
    while len(out) < length:
        out.extend(hmac.new(key, salt + struct.pack(">Q", counter), hashlib.sha256).digest())
        counter += 1
    return bytes(out[:length])


def decrypt(payload: bytes) -> bytes:
    if payload[:8] != MAGIC:
        raise ValueError("载荷格式无效")
    salt = payload[8:24]
    expected_len = struct.unpack(">Q", payload[24:32])[0]
    cipher = payload[32:]
    key = hashlib.sha256(PASSPHRASE).digest()
    ks = keystream(key, salt, len(cipher))
    comp = bytes(a ^ b for a, b in zip(cipher, ks))
    raw = zlib.decompress(comp)
    if len(raw) != expected_len:
        raise ValueError("载荷长度校验失败")
    return raw


def unpack(raw: bytes, target: Path) -> None:
    pos = 0
    n = len(raw)
    while pos < n:
        (path_len,) = struct.unpack(">H", raw[pos:pos + 2])
        pos += 2
        rel = raw[pos:pos + path_len].decode("utf-8")
        pos += path_len
        (data_len,) = struct.unpack(">Q", raw[pos:pos + 8])
        pos += 8
        data = raw[pos:pos + data_len]
        pos += data_len
        dest = target / rel
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(data)


def set_attrs(path: Path, hidden: bool) -> None:
    if not is_windows():
        return
    try:
        attrs = ctypes.windll.kernel32.GetFileAttributesW(str(path))
        if attrs == 0xFFFFFFFF:
            return
        is_dir = bool(attrs & FILE_ATTRIBUTE_DIRECTORY)
        base = FILE_ATTRIBUTE_DIRECTORY if is_dir else FILE_ATTRIBUTE_NORMAL
        if hidden:
            ctypes.windll.kernel32.SetFileAttributesW(
                str(path), base | FILE_ATTRIBUTE_HIDDEN | FILE_ATTRIBUTE_SYSTEM)
        else:
            ctypes.windll.kernel32.SetFileAttributesW(str(path), base)
    except Exception:
        pass


def hide_dependencies(target: Path) -> None:
    """顶层除 history_record 与 NetworkToolkit.exe 外，全部隐藏。"""
    for item in target.iterdir():
        set_attrs(item, hidden=item.name.lower() not in VISIBLE)


def marker_ok(target: Path, payload: bytes) -> bool:
    """用载荷指纹判断是否需要重新释放（版本更新后自动重解）。"""
    marker = target / ".ntver"
    digest = hashlib.sha256(payload).hexdigest()
    if marker.exists() and marker.read_text(encoding="ascii").strip() == digest:
        return True
    marker.write_text(digest, encoding="ascii")
    set_attrs(marker, hidden=True)
    return False


def main() -> None:
    launcher_exe = Path(sys.executable).resolve()
    base = launcher_exe.parent
    target = base / "NetworkToolkit"
    real_exe = target / "NetworkToolkit.exe"

    try:
        payload = payload_path().read_bytes()
    except Exception as exc:
        sys.stderr.write(f"读取内嵌载荷失败: {exc}\n")
        sys.exit(1)

    target.mkdir(parents=True, exist_ok=True)

    if not marker_ok(target, payload) or not real_exe.exists():
        try:
            raw = decrypt(payload)
            unpack(raw, target)
        except Exception as exc:
            sys.stderr.write(f"解密/释放失败: {exc}\n")
            sys.exit(1)

    hide_dependencies(target)
    # history_record 必须可见且为空由程序自行管理；确保目录存在
    (target / "history_record").mkdir(exist_ok=True)
    set_attrs(target / "history_record", hidden=False)
    set_attrs(real_exe, hidden=False)

    if not real_exe.exists():
        sys.stderr.write("真正的程序文件缺失\n")
        sys.exit(1)

    subprocess.Popen([str(real_exe)], cwd=str(target))


if __name__ == "__main__":
    main()
