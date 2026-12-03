#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
生成 NetworkToolkit 应用图标。

设计：深蓝圆角底 + 网络节点地球 + 工具扳手，体现“网络测试 / API 调试 / 工具箱”本色。
只依赖 Pillow；高分辨率绘制后降采样，输出透明 PNG 与 Windows 多尺寸 ICO。
"""
import struct
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent
OUT = ROOT / "assets"
OUT.mkdir(parents=True, exist_ok=True)

BASE = 1024
SCALE = 2
W = BASE * SCALE


def v(value):
    return round(value * SCALE)


def box(x0, y0, x1, y1):
    return (v(x0), v(y0), v(x1), v(y1))


def rounded(draw, coords, radius, **kwargs):
    draw.rounded_rectangle(box(*coords), radius=v(radius), **kwargs)


def ellipse(draw, coords, **kwargs):
    draw.ellipse(box(*coords), **kwargs)


def line(draw, points, fill, width, joint="curve"):
    draw.line([(v(x), v(y)) for x, y in points], fill=fill, width=v(width), joint=joint)


def paste_clipped(target, layer, mask):
    alpha = ImageChops.multiply(layer.getchannel("A"), mask)
    layer.putalpha(alpha)
    target.alpha_composite(layer)


def make_tile():
    img = Image.new("RGBA", (W, W), (0, 0, 0, 0))

    # 柔和投影，让图标在浅色桌面也有轮廓
    shadow = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.rounded_rectangle(box(44, 58, 992, 1002), radius=v(220), fill=(2, 12, 28, 190))
    shadow = shadow.filter(ImageFilter.GaussianBlur(v(24)))
    img.alpha_composite(shadow)

    # 圆角渐变底板
    tile = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    td = ImageDraw.Draw(tile)
    top = (18, 58, 100)
    bottom = (5, 22, 45)
    for y in range(W):
        t = y / max(1, W - 1)
        color = tuple(round(top[i] * (1 - t) + bottom[i] * t) for i in range(3)) + (255,)
        td.line([(0, y), (W, y)], fill=color)
    mask = Image.new("L", (W, W), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        box(34, 34, 990, 990), radius=v(220), fill=255)
    img.paste(tile, (0, 0), mask)

    d = ImageDraw.Draw(img)
    rounded(d, (34, 34, 990, 990), 220,
            outline=(52, 150, 208, 255), width=v(9))
    rounded(d, (56, 56, 968, 968), 204,
            outline=(36, 105, 156, 120), width=v(4))

    # 左上角高光
    glow = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    ellipse(gd, (-110, -170, 690, 430), fill=(74, 190, 245, 42))
    glow = glow.filter(ImageFilter.GaussianBlur(v(30)))
    paste_clipped(img, glow, mask)

    return img


def make_globe():
    layer = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    cx, cy, radius = 462, 462, 298

    # 球体底色
    ellipse(d, (cx - radius, cy - radius, cx + radius, cy + radius),
            fill=(14, 78, 122, 205), outline=(54, 211, 255, 255), width=v(22))

    # 经纬线，先画在独立层再按圆形裁剪
    wires = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    wd = ImageDraw.Draw(wires)
    for rx in (96, 190):
        ellipse(wd, (cx - rx, cy - radius, cx + rx, cy + radius),
                outline=(44, 158, 218, 180), width=v(10))
    for offset, height in ((-150, 62), (0, 86), (150, 62)):
        ellipse(wd, (cx - radius, cy + offset - height,
                     cx + radius, cy + offset + height),
                outline=(48, 172, 225, 185), width=v(10))
    globe_mask = Image.new("L", (W, W), 0)
    ImageDraw.Draw(globe_mask).ellipse(
        box(cx - radius, cy - radius, cx + radius, cy + radius), fill=255)
    paste_clipped(layer, wires, globe_mask)

    # 网络连线与节点
    nodes = [(286, 350), (565, 300), (662, 570), (360, 672)]
    edges = [(0, 1), (1, 2), (2, 3), (3, 0), (0, 2)]
    for a, b in edges:
        line(d, [nodes[a], nodes[b]], (28, 206, 255, 70), 20)
        line(d, [nodes[a], nodes[b]], (92, 226, 255, 240), 8)

    for i, (x, y) in enumerate(nodes):
        accent = (255, 181, 72, 255) if i in (0, 2) else (116, 235, 255, 255)
        ellipse(d, (x - 29, y - 29, x + 29, y + 29),
                fill=(255, 255, 255, 55))
        ellipse(d, (x - 19, y - 19, x + 19, y + 19), fill=accent,
                outline=(255, 255, 255, 230), width=v(5))
        ellipse(d, (x - 6, y - 6, x + 6, y + 6), fill=(255, 255, 255, 255))

    return layer


def make_wrench():
    size = 430
    layer = Image.new("RGBA", (v(size), v(size)), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)

    # 手柄：深色底 + 亮面
    line(d, [(74, 214), (285, 214)], (150, 91, 18, 255), 72)
    line(d, [(74, 208), (282, 208)], (255, 184, 74, 255), 56)
    line(d, [(92, 190), (270, 190)], (255, 222, 150, 210), 12)

    # 梅花端
    ellipse(d, (34, 162, 122, 250), fill=(255, 184, 74, 255),
            outline=(255, 226, 160, 255), width=v(8))
    ellipse(d, (58, 186, 98, 226), fill=(8, 28, 52, 255))

    # 开口端：右侧留出缺口
    d.arc(box(260, 150, 396, 286), start=55, end=305,
          fill=(150, 91, 18, 255), width=v(74))
    d.arc(box(260, 150, 396, 286), start=55, end=305,
          fill=(255, 184, 74, 255), width=v(56))
    d.arc(box(260, 150, 396, 286), start=72, end=288,
          fill=(255, 226, 160, 220), width=v(12))

    # 旋转后放到右下角，与地球形成组合
    rotated = layer.rotate(-38, resample=Image.Resampling.BICUBIC, expand=True)
    return rotated, (v(500), v(528))


def dib_image(image: Image.Image) -> bytes:
    """生成 32 位 BGRA DIB，避免 PNG 压缩 ICO 在部分资源管理器缓存中不刷新。"""
    rgba = image.convert("RGBA")
    width, height = rgba.size
    pixels = rgba.load()
    xor = bytearray()
    for y in range(height - 1, -1, -1):
        for x in range(width):
            r, g, b, a = pixels[x, y]
            xor += bytes((b, g, r, a))
    mask_stride = ((width + 31) // 32) * 4
    and_mask = bytearray(mask_stride * height)
    header = struct.pack(
        "<IiiHHIIiiII",
        40, width, height * 2, 1, 32, 0,
        len(xor) + len(and_mask), 0, 0, 0, 0)
    return header + bytes(xor) + bytes(and_mask)


def write_ico(path: Path, images: list[Image.Image]) -> None:
    out = bytearray(struct.pack("<HHH", 0, 1, len(images)))
    offset = 6 + 16 * len(images)
    blobs = []
    for image in images:
        width, height = image.size
        data = dib_image(image)
        out += struct.pack(
            "<BBBBHHII",
            width if width < 256 else 0,
            height if height < 256 else 0,
            0, 0, 1, 32, len(data), offset)
        offset += len(data)
        blobs.append(data)
    for blob in blobs:
        out += blob
    path.write_bytes(out)


def build():
    img = make_tile()
    img.alpha_composite(make_globe())
    wrench, pos = make_wrench()
    img.alpha_composite(wrench, pos)

    # 小尺寸下加强主轮廓，避免细节糊成一团
    small = img.resize((BASE, BASE), Image.Resampling.LANCZOS)
    small.save(OUT / "app_icon_1024.png")

    sizes = [(256, 256), (128, 128), (64, 64), (48, 48), (32, 32), (16, 16)]
    ico_frames = []
    for size in sizes:
        ico_frames.append(small.resize(size, Image.Resampling.LANCZOS))
    write_ico(OUT / "app_icon.ico", ico_frames)
    small.resize((256, 256), Image.Resampling.LANCZOS).save(OUT / "app_icon_256.png")

    # 便于人工检查各尺寸在小图标状态下的可辨识度
    preview = Image.new("RGBA", (900, 360), (245, 248, 252, 255))
    pd = ImageDraw.Draw(preview)
    x = 40
    for size in sizes:
        thumb = small.resize(size, Image.Resampling.LANCZOS)
        preview.alpha_composite(thumb, (x, 40))
        pd.text((x, 40 + size[0] + 8), f"{size[0]}x{size[1]}",
                fill=(20, 40, 60, 255))
        x += size[0] + 44
    preview.convert("RGB").save(OUT / "icon_preview.png")
    print(f"生成：{OUT / 'app_icon.ico'}")
    print(f"生成：{OUT / 'app_icon_256.png'}")
    print(f"生成：{OUT / 'app_icon_1024.png'}")
    print(f"生成：{OUT / 'icon_preview.png'}")


if __name__ == "__main__":
    build()
