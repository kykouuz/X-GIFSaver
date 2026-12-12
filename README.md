# X-GIFSaver

把 X（Twitter）上的 GIF 保存成真正的 `.gif` 文件的 Android 应用。保持原分辨率、原帧率，不缩放、不压缩体积，所有处理都在手机本地完成。

> 与 X Corp. 无关。媒体版权归原作者所有，请尊重其权利。

## 为什么需要它

X 上看到的"GIF"其实不是 GIF。上传到 X 的 GIF 会被转码成一段无声、循环播放的 H.264 MP4，原始 GIF 文件已经不存在了。所以长按保存只能拿到 MP4，或者根本保存不了。

X-GIFSaver 找到这段 MP4，逐帧解码，再用 [gifski](https://gif.ski)（目前画质最好的 GIF 编码器）以最高质量重新编码成 `.gif`：

| | 本应用 | 常见在线转换 |
|---|---|---|
| 分辨率 | 与原视频一致，不缩放 | 通常缩到 480px 或更小 |
| 帧率 | 保留原始帧时长（最高 50fps） | 常见 10–15fps |
| 调色 | gifski：每帧独立调色板 + 时间抖动 | 全局 256 色 |
| 体积 | 不设上限 | 为了上传限制而压缩 |
| 处理位置 | 手机本地 | 上传到第三方服务器 |

> GIF 格式每帧最多 256 种颜色，所以从 MP4 转成 GIF 不可能完全无损。本应用的目标是在 GIF 格式能做到的范围内最大程度保真，详见 [ADR 0002](docs/adr/0002-gif-only-output.md)。

## 功能

- **三种输入方式**：复制推文链接后回到应用自动识别 · 在 X 里点"分享"选择本应用 · 手动粘贴链接
- **多 GIF 推文**：显示缩略图，默认全选，可取消勾选
- **引用推文**：被引用推文里的 GIF 单独列出，默认不选
- **后台转码**：通知栏显示进度，可取消，多个任务自动排队
- **保存历史**：重复保存同一个 GIF 时会提示"已保存过"
- **检查更新**：启动时查询本仓库的最新 Release（可在设置中关闭）
- **零遥测**：不收集任何统计或崩溃数据

## 安装

1. 到 [Releases](../../releases) 下载最新的 `X-GIFSaver-*.apk`
2. 在手机上打开安装（需要允许"安装未知来源应用"）

要求：Android 10 及以上。

> **中国大陆用户**：手机需要开启 VPN 或代理（建议全局模式），否则无法连接 X 的服务器，会出现"连接超时"之类的错误。

## 使用

1. 在 X 里找到含 GIF 的推文，点"分享"→"复制链接"
2. 打开 X-GIFSaver，链接会被自动识别并解析
3. 勾选要保存的 GIF，点"保存所选"
4. 转码完成后，文件出现在相册的 `Pictures/X-GIFsaver/` 目录

文件名格式：`{作者用户名}_{推文ID}_{序号}.gif`

## 常见问题

**为什么 GIF 比原视频大这么多？**
MP4 是现代视频编码，GIF 是 1987 年的格式，压缩效率差很多。在保持原分辨率和帧率的前提下，GIF 通常比 MP4 大 5–60 倍，这是格式本身决定的。

**为什么不直接保存 MP4？**
MP4 不是 GIF，很多地方（论坛、部分聊天软件、文档）只接受 `.gif`。如果只需要 MP4，通用下载器已经能做到。

**帧率为什么最高 50fps？**
GIF 的帧时长以 1/100 秒为单位，而且大多数播放器会把小于 2/100 秒的帧时长当成 10/100 秒，反而让动画变慢。所以超过 50fps 的源视频会合并相邻帧，总时长保持不变。

**支持锁推或需要登录才能看的推文吗？**
不支持，只支持公开推文。应用不需要也不会要求你登录 X。

## 隐私

应用只会发出以下网络请求：

| 目的 | 地址 | 说明 |
|---|---|---|
| 查询推文 | `cdn.syndication.twimg.com` | X 官方的推文嵌入接口 |
| 查询推文（备用） | `api.fxtwitter.com` | X 接口失败时使用，会把推文 ID 发给这个第三方服务；可在设置中关闭 |
| 下载视频 | `video.twimg.com` | 只允许从 X 的域名下载 |
| 检查更新 | `api.github.com` | 可在设置中关闭 |

所有转码都在手机本地完成，不会上传任何内容。

## 工作原理

```
推文链接
  │  解析推文 ID
  ▼
X 嵌入接口（失败时回退 FxTwitter）──▶ 找出 GIF 对应的 MP4 地址
  │
  ▼
下载 MP4 ──▶ 自研 MP4 解析器 ──▶ MediaCodec 硬件解码 ──▶ YUV 转 RGBA
                                                      │
                                帧时长规划（1/100 秒对齐，≤50fps）
                                                      │
                                                      ▼
                                       gifski（Rust，经 JNI 调用）
                                                      │
                                                      ▼
                                      相册 Pictures/X-GIFsaver/
```

主要设计决定记录在 [`docs/adr/`](docs/adr/)，领域术语见 [`GLOSSARY.md`](GLOSSARY.md)。

## 从源码构建

### 环境

- JDK 17 或更高版本
- Android SDK（compileSdk 35）和 Android NDK
- Rust（[rustup](https://rustup.rs)）和 [cargo-ndk](https://github.com/bbqsrc/cargo-ndk)

```powershell
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk
```

### 构建

```powershell
./native/build.ps1               # 编译 gifski 原生库，输出到 app/src/main/jniLibs/
./gradlew assembleDebug          # 调试版 APK
./gradlew testDebugUnitTest      # 单元测试
```

### 发布版签名

发布版的签名配置从 `~/.gradle/gradle.properties` 读取，不会进入仓库：

```properties
XGIFSAVER_STORE_FILE=/path/to/release.jks
XGIFSAVER_STORE_PASSWORD=...
XGIFSAVER_KEY_ALIAS=...
XGIFSAVER_KEY_PASSWORD=...
```

然后运行 `./gradlew assembleRelease`。

### 项目结构

```
app/src/main/java/io/github/xgifsaver/
├── lookup/    推文链接解析、X 嵌入接口与 FxTwitter 客户端
├── encode/    MP4 解析、硬件解码、帧时长规划、gifski 调用
├── save/      写入相册、保存历史、任务队列与前台服务
└── ui/        Jetpack Compose 界面
native/gifski-jni/   gifski 的 Rust JNI 桥接
docs/adr/            架构决策记录
```

## 许可证

[AGPL-3.0-or-later](LICENSE)。本项目使用了 AGPL 许可的 gifski，所以整个项目采用相同许可证，原因见 [ADR 0001](docs/adr/0001-gifski-and-agpl.md)。
