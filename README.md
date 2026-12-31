<div align="center">

<img src="https://raw.githubusercontent.com/shitianyaa/NagramXVideoTimerLSP/main/module/res/drawable-nodpi/ic_launcher_artwork.png" width="120" alt="TG后台听视频图标">

# TG后台听视频

**为 Telegram、Nagram、NagramX 提供后台听视频与音视频定时关闭（Telegram 实验性支持）。**

[![LSPosed](https://img.shields.io/badge/Powered_by-LSPosed-E87DA6?style=flat-square&logo=android&logoColor=white)](#兼容范围)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#兼容范围)
[![libxposed API 102](https://img.shields.io/badge/libxposed_API-102-blueviolet?style=flat-square&logo=openjdk&logoColor=white)](#兼容范围)
[![Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-green?style=flat-square&logo=opensourceinitiative&logoColor=white)](LICENSE)

[![最新发布](https://img.shields.io/github/v/release/Xposed-Modules-Repo/com.shitianyaa.nagramx.videotimer?style=flat-square&color=E87DA6&logo=github&logoColor=white)](https://github.com/Xposed-Modules-Repo/com.shitianyaa.nagramx.videotimer/releases/latest)
[![下载量](https://img.shields.io/github/downloads/Xposed-Modules-Repo/com.shitianyaa.nagramx.videotimer/total?style=flat-square&color=orange&logo=github&logoColor=white&label=Downloads)](https://github.com/Xposed-Modules-Repo/com.shitianyaa.nagramx.videotimer/releases)

</div>

---

## 安装

1. 按下方的版本说明选择模块 APK 并安装。[LSPosed 模块下载](https://github.com/Xposed-Modules-Repo/com.shitianyaa.nagramx.videotimer/releases/latest)
2. 在 LSPosed 中启用「TG后台听视频」，勾选正在使用的宿主应用。
3. 强制停止宿主应用，再重新打开。

模块通过 LSPosed 管理，播放和定时都在宿主应用内操作。

**1.3.5（10305）** 支持官网分发的 Nagram 和 NagramX，并实验性支持原版 Telegram（Play 与官网包名）。使用 NiagramX 的用户可继续安装 [1.3.1（10301）](https://github.com/Xposed-Modules-Repo/com.shitianyaa.nagramx.videotimer/releases/tag/10301-1.3.1)。

1.3.2 移除了模块热重载入口和配置。更新模块后，请强制停止并重新打开宿主应用。

模块仓库正式包从 1.1.1 起可直接覆盖升级；1.0.0 至 1.1.0 的旧包不能直接覆盖。自建 Debug 包与正式包签名不同，不能覆盖。遇到签名不匹配，请保留现有安装，改用测试设备或独立测试环境。

## 功能入口

| 想做什么 | 在哪点 |
| --- | --- |
| 后台听视频 | 打开普通视频 → 设置菜单 → **听视频** |
| 给视频设定时 | 听视频页右上角的定时按钮 |
| 给音乐或音频文件设定时 | 开始播放 → 点顶部播放栏展开播放器 → 右下角 **⋮** → 第一项 **定时关闭** |
| 修改或取消定时 | 回到同一个定时入口。音频菜单会显示剩余时间，点进去可以改时长或取消 |

### 听视频

点「听视频」后会以圆角浮动卡片形式从当前进度继续播。页面支持调倍速、拖进度、切换上一条或下一条，右下角列表按钮能打开当前聊天的共享视频（自动居中定位并高亮当前条）。点卡片上方暗色区域、左上角向下箭头、系统返回键或顶部下拉都能离开并继续后台收听，点聊天顶部播放栏就能回来；想接着看画面，点封面或「返回画面」。

列表底部出现「加载更多视频」时，点击可继续加载当前会话的视频。列表只包含视频，条数可能少于 Telegram「媒体」页里图片和视频的合计。宿主有清晰缩略图时，列表会用它替换低清预览。

点右上角的定时按钮，可以选时长，也可以选「当前视频播放结束后」。如果设的是时长，切换视频后会接着倒计时。宿主有内置视频定时时，听视频页会使用宿主的定时功能。

<p align="center"><img src="https://raw.githubusercontent.com/shitianyaa/NagramXVideoTimerLSP/main/assets/screenshots/listen-video-timer.png" width="460" alt="听视频页右上角的定时按钮及剩余时间"></p>

### 音乐与音频文件

展开音乐播放器，点右下角「⋮」的第一项「定时关闭」。点预设时长直接启用，或者调好小时和分钟后点「应用」。两个定时面板都提供 15、30、45、60、90 分钟，自定义范围为 1 分钟到 23 小时 59 分钟。小时选 0 时，分钟从 1 开始。

比如设了 30 分钟，暂停、下载和缓冲的时间都不算。同一账号换歌也能接着计时。累计播够 30 分钟后，播放器会暂停并保留进度。

定时适用于音乐和音频文件。切到语音、视频或另一个播放账号时，定时会取消。关掉播放器或重启宿主应用也会清除定时。

只想听完这一首时，可以用宿主的「播放一次」，位于播放器左下角的循环／随机播放菜单。

<div align="center">
<img src="https://raw.githubusercontent.com/shitianyaa/NagramXVideoTimerLSP/main/assets/screenshots/audio-timer-menu.png" width="180" alt="音乐播放器右下角更多菜单的第一项为定时关闭">
<img src="https://raw.githubusercontent.com/shitianyaa/NagramXVideoTimerLSP/main/assets/screenshots/audio-timer-panel.png" width="265" alt="音乐定时面板的预设、自定义时长、应用和取消按钮">
</div>

以上是发布 1.3.1 时记录的 Niagram 13.2.2 真机截图，仅用于说明入口。

## 兼容范围

模块要求 **Android 8.0 或以上**，以及支持 **libxposed API 102** 的 LSPosed。模块包名为 `com.shitianyaa.nagramx.videotimer`。

| 宿主 | 真机版本 | 验证内容 |
| --- | --- | --- |
| Nagram（`xyz.nextalone.nagram`） | `13.4.6`（1267） | 实测听视频列表分页和封面预览。 |
| Nagram（`xyz.nextalone.nagram`） | `13.4.4`（1266） | 较早的 Debug 构建验证了后台听视频及页内、系统媒体切换。 |
| NagramX（`nu.gpu.nagram`） | `12.9.2-4335a2e`（1260） | 公开版 1.3.1 记录了视频切换、跨视频定时、顶部播放栏、系统媒体控制和返回画面。 |

1.3.4 扩展了原版 Telegram Android 的实验性适配，支持 `org.telegram.messenger` 与官网版 `org.telegram.messenger.web`，兼容 13.4.6（74211）与 13.5.0（74949），并支持读取分包安装的 DEX 指纹。使用时请确认 LSPosed 的模块作用域中已勾选对应宿主，再强制停止并重新打开应用。首次启动或解析规则更新后，模块会显示兼容性检测结果。

兼容检查可通过下方的 JVM 回归命令运行。

听视频时，系统媒体卡片只显示队列里有视频可切的方向。卡片上找不到切换按钮时，也可以从「听视频」页切换。

## 构建与反馈

本地构建建议使用与 CI 一致的 **JDK 21**。Android SDK 默认使用 `platforms;android-37.0` 和 `build-tools;37.0.0`。可用 `JAVA_HOME` 指定 JDK，用 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT` 指定 SDK。[构建版本配置](https://github.com/shitianyaa/NagramXVideoTimerLSP/blob/main/module.properties)

首次构建会下载并校验 DexKit 依赖。构建脚本直接调用 JDK 和 Android SDK 工具完成编译、16 KB 页对齐与签名校验。[依赖清单](https://github.com/shitianyaa/NagramXVideoTimerLSP/blob/main/module/deps.manifest) · [构建工具](https://github.com/shitianyaa/NagramXVideoTimerLSP/blob/main/module/tools/ModuleBuild.java)

```powershell
.\build.ps1
.\build.ps1 -Release
.\module\test\run_test.ps1
```

```bash
bash build.sh
bash build.sh --release
bash module/test/run_test.sh
```

默认构建输出 `build/NagramTimer-v<版本>-debug.apk`，指定 `-Release` 或 `--release` 时输出 `build/NagramTimer-v<版本>-release.apk`。设置 `REQUIRE_RELEASE_SIGNING=true` 可要求 Release 构建使用配置的正式签名。[签名配置示例](https://github.com/shitianyaa/NagramXVideoTimerLSP/blob/main/keystore.properties.example)

发布标签采用 `versionCode-versionName`，如 `10305-1.3.5`。推送标签后，CI 会自动构建正式签名包、从更新日志提取版本说明，并使用同份 APK 发布到源码仓，同时在配置 `OFFICIAL_REPO_TOKEN` 后同步 `README.md` 与 Release 到 LSPosed 模块仓库。

在 GitHub Issues 反馈时，请附上宿主版本、构建号、LSPosed 版本和模块日志。

[更新日志](https://github.com/shitianyaa/NagramXVideoTimerLSP/blob/main/CHANGELOG.md) · [GitHub Issues](https://github.com/shitianyaa/NagramXVideoTimerLSP/issues) · [Apache License 2.0](https://github.com/shitianyaa/NagramXVideoTimerLSP/blob/main/LICENSE)
