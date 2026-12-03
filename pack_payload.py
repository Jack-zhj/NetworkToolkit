#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
把整个 app-image 目录压缩并加密为单个载荷文件 payload.bin，供启动器内嵌。

加密方案（纯标准库，无第三方依赖）：
  - 先 zlib 压缩整个目录包
  - 用 HMAC-SHA256 以「内置口令 + 随机 salt + 递增计数器」生成密钥流
  - 密钥流与压缩数据逐字节异或（CTR 模式流加密）
  - 文件头：magic(8) + salt(16) + 原始长度(8) + 密文

用途是隐藏/防篡改依赖文件，不是防逆向的强加密；启动器内需同样的口令。
"""
import hashlib
import hmac
import os
import struct
import sys
import zlib
from pathlib import Path

MAGIC = b"NTKPACK1"
PASSPHRASE = b"NetworkToolkit-KuaFuZhuRi-2026-payload-v5"  # 启动器内置同一口令


def keystream(key: bytes, salt: bytes, length: int) -> bytes:
    out = bytearray()
    counter = 0
    while len(out) < length:
        block = hmac.new(key, salt + struct.pack(">Q", counter), hashlib.sha256).digest()
        out.extend(block)
        counter += 1
    return bytes(out[:length])


def encrypt(plain: bytes) -> bytes:
    salt = os.urandom(16)
    key = hashlib.sha256(PASSPHRASE).digest()
    comp = zlib.compress(plain, 6)
    ks = keystream(key, salt, len(comp))
    cipher = bytes(a ^ b for a, b in zip(comp, ks))
    return MAGIC + salt + struct.pack(">Q", len(plain)) + cipher


def pack_dir(src: Path) -> bytes:
    """把目录序列化为: 每条 = 路径长度(2)+路径+数据长度(8)+数据。"""
    out = bytearray()
    files = sorted(p for p in src.rglob("*") if p.is_file())
    for f in files:
        rel = f.relative_to(src).as_posix().encode("utf-8")
        data = f.read_bytes()
        out.extend(struct.pack(">H", len(rel)))
        out.extend(rel)
        out.extend(struct.pack(">Q", len(data)))
        out.extend(data)
    return bytes(out)


def main() -> None:
    src = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("dist/NetworkToolkit")
    dst = Path(sys.argv[2]) if len(sys.argv) > 2 else Path("build/payload.bin")
    raw = pack_dir(src)
    payload = encrypt(raw)
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_bytes(payload)
    print(f"packed {len(list(src.rglob('*')))} entries, raw={len(raw)} bytes, "
          f"encrypted={len(payload)} bytes -> {dst}")


if __name__ == "__main__":
    main()
