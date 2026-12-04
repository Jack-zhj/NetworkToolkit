# NetworkToolkit 万能网络小工具

面向 Windows 10 / 11 64 位的单文件网络工具箱，保留原 Java Swing 框架，内置裁剪 JRE，无需额外安装环境。

- 当前版本：**5.0.10**
- 可执行文件：`dist_release/NetworkToolkit.exe`
- 作者：夸父逐日小分队
- 技术支持：QQ 1577038926

## 功能

1. Ping 测试
2. Telnet 端口测试
3. Tracert 路由追踪
4. 域名解析（正向 / 反向）
5. CURL HTTP 测试
6. URL 拨测监控
7. API 接口测试（全 HTTP 方法、多种参数类型、样例库与报文预览）
8. IP 地址计算器
9. IP 地址分配规划
10. 调用记录与配置管理

## 使用

双击 `dist_release/NetworkToolkit.exe` 即可运行。程序会在同级目录创建 `NetworkToolkit/`：

- 默认只显示 `history_record/` 与 `NetworkToolkit.exe`
- 运行时依赖与文档均以隐藏 + 系统属性存放
- 历史记录为空，不默认携带任何调用报文或敏感信息

## 源码与构建

目录说明：

- `src/`：Java Swing 源码
- `docs/`：API 接口配置说明与报文样例
- `assets/`：应用图标源文件与多尺寸 ICO/PNG
- `make_icon.py`：生成应用图标
- `build.py`：编译 Java、打 JAR、jpackage 生成 app-image
- `pack_payload.py`：加密压缩 app-image
- `launcher.py`：单文件启动器
- `release.py`：一键构建并发布单文件 exe

构建环境：

- JDK 25（`C:\Program Files\Java\jdk-25`）
- Python 3.13
- Pillow、PyInstaller

构建命令：

```bat
python make_icon.py
python release.py
```

每次 `release.py` 会自动递增 `version.txt`，同步到界面标题、exe 版本资源与使用说明。

## 图标

图标表达「网络节点 + 工具箱」：深蓝圆角底、网络节点地球、橙色扳手。包含 16 / 32 / 48 / 64 / 128 / 256 六种尺寸，并已嵌入外层启动器与内层真实 exe。

预览见 `assets/icon_preview.png`。
