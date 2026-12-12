# X GIF 保存器（X-GIFsaver）

一个 Android 应用：把 X（Twitter）公开推文里的 GIF 保存为真正的 `.gif` 文件，并尽可能保持原样。

X 会把上传的 GIF 转码成无声 MP4，原始 GIF 已经不存在。本应用逐帧解码这个 MP4，再用 [gifski](https://gif.ski) 以最高质量重新编码，做到：

- 保持原分辨率，不缩放，不限制文件体积；
- 按原始时间戳安排帧时长（精确到 1/100 秒，总时长不漂移）；源视频超过 50fps 时合并相邻帧；
- 无限循环。

GIF 每帧最多 256 色，所以**这不是无损**（原因见 [ADR 0002](docs/adr/0002-gif-only-output.md)）。

## 使用

1. 在 X 里复制推文链接，回到本应用，链接会被自动识别。也可以从 X 的分享菜单选择本应用，或者手动粘贴链接。
2. 勾选要保存的 GIF：本推文的 GIF 默认全选，引用推文里的 GIF 默认不选。
3. 转码在后台进行，通知栏显示进度。文件保存在 `Pictures/X-GIFsaver/{用户名}_{推文ID}_{序号}.gif`。

仅支持公开推文，需要 Android 10 及以上。

## 构建

```powershell
./native/build.ps1          # 先构建 gifski 原生库（需要 Rust，见 native/README.md）
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

## 隐私

不收集任何统计或崩溃数据。网络请求只有以下几种：查询推文（`cdn.syndication.twimg.com`，失败时可能请求 `api.fxtwitter.com`，可在设置中关闭）、下载 MP4（`video.twimg.com`）、检查更新（`api.github.com`，可关闭）。

## 许可证

AGPL-3.0-or-later，因为使用了 gifski（[ADR 0001](docs/adr/0001-gifski-and-agpl.md)）。与 X Corp. 无关。媒体版权归原作者所有。
