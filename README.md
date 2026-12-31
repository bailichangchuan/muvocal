# MuVocal

MuVocal 是一款本地优先的音乐播放器，同时支持接入酷狗账号在线播放个人歌单，提供 **Android（手机 / 平板 / 电视 / 墨水屏）** 与 **Windows 桌面端** 两个版本，两端共享同一套核心逻辑（`:shared` 模块）。

> 本项目为个人自用工具，代码完全原创，仅供学习交流使用，与酷狗官方无关，详见文末[免责声明](#免责声明)。

## 功能特性

### 播放与曲库
- 本地音乐扫描与播放：支持 MP3 / FLAC / WAV / AIFF，自动读取同目录同名歌词文件（`.lrc` / `.krc` 等）
- 酷狗账号接入：扫码登录（支持酷狗音乐 / 酷狗概念版两种身份）、个人歌单、最近播放、在线搜索
- 音质策略：无损 FLAC 优先，自动降级 320K → 128K；严格校验返回音频的 hash、时长与音质，过滤试听片段与错配音源
- 音频缓存：支持自定义缓存目录与容量上限，按音频 hash 精确匹配，切换存储位置自动迁移已有缓存
- 播放控制：倍速播放（0.75x–2.0x）、循环 / 单曲 / 随机模式、均衡器增强、Seek、音量控制

### 歌词系统
- 统一时间轴模型，支持 KRC / LRC / YRC / TTML 逐字歌词，翻译与音译显示
- 已播放歌词使用主题色高亮，逐字进度采用羽化渐变扫色
- 歌词繁简转换（基于字库 + 词组优先消歧，逐字歌词整句转换）
- 歌词偏移调整、多行歌词显示、全屏歌词页

### 界面与体验
- HyperOS 风格设计：浅灰底 + 大圆角细描边卡片、胶囊组件、液态玻璃悬浮导航
- 主题色跟随封面自动提取并同步到歌词高亮、焦点边框、选中态
- 多种播放器样式：现代、iPod 经典（支持转盘调节进度）、磁带机（强制横屏）
- 屏保模式：黑胶经典、律动歌词、留声机、音乐壁纸等
- 平板横竖屏多栏自适应、电视大屏模式（遥控器焦点导航）、墨水屏模式（自动识别、纯黑白高对比、整页翻页）
- HyperOS 媒体通知歌词（通知栏 / 锁屏 / 超级岛），支持悬浮歌词兜底与桌面歌词小组件
- 设置备份导出 / 导入（仅包含偏好设置，不含 Token、歌单与音频缓存）
- 版本更新检查：启动时自动比对 GitHub Releases 最新版本（24 小时一次），发现新版本弹窗提醒；设置页「关于」可手动检查更新，支持「忽略此版本」

### Windows 桌面端
- Compose Desktop 实现，与 Android 端保持一致的视觉风格与交互
- 基于 Java Sound 的音频引擎，原生支持 MP3 / FLAC / WAV，兼容倍速、均衡器、Seek、音量
- 桌面悬浮歌词：透明置顶、逐字高亮、常驻控制按钮、独立设置窗口（字号 / 不透明度 / 译文 / 繁简 / 偏移 / 鼠标穿透锁定）
- 系统托盘、SMTC 系统媒体控制、屏保、应用内卸载入口
- 所有数据（配置、缓存、歌词、歌曲）默认保存在安装目录的 `data` 子目录，不写入系统盘默认目录

## 项目结构

```
MuVocal/
├── app/            # Android 应用（Jetpack Compose + Media3）
├── tv/             # Android TV 精简版（独立包名 com.muvocal.tv，含网页遥控器）
├── shared/         # 跨平台核心：酷狗接口、歌词解析、缓存、设置模型
├── desktop/        # Windows 桌面端（Compose Multiplatform）
├── assets/         # 品牌图标等静态资源
├── gradle/         # Gradle Wrapper 与版本目录（libs.versions.toml）
└── README.md
```

## 技术栈

| 领域 | 选型 |
| --- | --- |
| 语言 / 构建 | Kotlin 2.0、Gradle 8.9（Kotlin DSL） |
| Android UI | Jetpack Compose、Material 3、Media3（ExoPlayer / MediaSession） |
| Windows UI | Compose Multiplatform、Java Sound、JNA |
| 网络 | OkHttp |
| 本地存储 | SharedPreferences / JSON 键值存储 |
| Token 安全 | Android Keystore（AES-GCM）/ Windows DPAPI |

## 下载安装

安装包见 [Releases](../../releases) 页面：

- **Android**：`MuVocal-android-*.apk`（Release 精简包，开启混淆与资源压缩，体积约 5MB），支持 Android 11（API 30）及以上
- **Android TV**：`MuVocal-tv-*.apk`（电视端精简版，独立包名 `com.muvocal.tv`，内置网页遥控器）
- **Windows**：`MuVocal-windows-*-setup.exe`，双击安装即可，支持安装时选择目录，支持应用内卸载

> Windows 安装包未做代码签名，SmartScreen 可能提示「未知发布者」，选择「仍要运行」即可。静默安装参数为 `/quiet`。

## 版本维护与更新检查

版本号统一由 **GitHub Releases** 维护，发版即发布新版本，无需额外维护版本清单文件。

### 版本号约定

| 平台 | Release tag | 安装包命名 | 本地版本号来源 |
| --- | --- | --- | --- |
| Android | `android-vX.Y.Z`（如 `android-v0.9.1`） | `MuVocal-android-X.Y.Z.apk` | `app/build.gradle.kts` 的 `versionCode` / `versionName` |
| Android TV | `android-vX.Y.Z`（与 Android 共用 tag） | `MuVocal-tv-X.Y.Z.apk` | `tv/build.gradle.kts` 的 `versionCode` / `versionName` |
| Windows | `windows-vX.Y.Z`（如 `windows-v1.1.0`） | `MuVocal-windows-X.Y.Z-setup.exe` | `desktop/build.gradle.kts` 的 `packageVersion` 与 `DesktopAppInfo.VERSION` |

### 应用内检测逻辑

- 公共实现位于 `shared/.../data/UpdateChecker.kt`：调用 GitHub 公开接口 `GET /repos/bailichangchuan/muvocal/releases`（不携带任何 Token），按平台 tag 前缀筛选非草稿、非预发布的 Release，取最高语义化版本与当前版本比较
- 有新版本时弹窗展示版本号与 Release 说明，「前往下载」跳转对应平台安装包下载地址；「忽略此版本」会记录到本地设置，该版本不再自动弹窗（手动检查仍会提示）
- 启动时自动检查，24 小时内最多自动检查一次；设置页「关于 → 检查更新」可随时手动检查
- GitHub 未登录 API 限流为每小时 60 次（按 IP），应用已做自动检查限频

### 发布新版本流程

1. 修改版本号：Android 更新 `app/build.gradle.kts` 的 `versionCode` / `versionName`；TV 精简版同步更新 `tv/build.gradle.kts`；Windows 同步更新 `desktop/build.gradle.kts` 的 `packageVersion` 与 `desktop/.../DesktopAppInfo.kt`
2. 构建安装包：`./gradlew :app:assembleRelease`、`./gradlew :tv:assembleRelease`（产物为 unsigned，需用 `apksigner` 签名）与 `./gradlew :desktop:packageExe`；Android 端发布统一使用 Release 精简包，不再使用 Debug 包体
3. 在 GitHub 创建 Release，tag 使用上表前缀格式，上传对应命名的安装包即可；应用端会在下一次检查时感知到新版本

## 从源码构建

### 环境要求
- JDK 17
- Android SDK（编译 Android 端需要，`compileSdk = 35`）
- Windows 端打包 EXE 需要 WiX 3.11（Compose 插件会按需下载，也可手动放置到 `~/.gradle/compose-jb/wix311.zip`）

### 配置本地签名参数

酷狗请求签名所需的盐与 RSA 公钥不包含在仓库中，需要在项目根目录创建 `local.properties`（该文件已被 `.gitignore` 忽略）：

```properties
# Android SDK 路径（Android 构建必需）
sdk.dir=/path/to/android-sdk

# 酷狗请求签名参数（在线功能必需；未配置时项目仍可编译，但在线接口签名会失败）
muvocal.kugou.android_salt_lite=
muvocal.kugou.android_salt_standard=
muvocal.kugou.web_salt=
muvocal.kugou.sign_key_salt_lite=
muvocal.kugou.sign_key_salt_standard=
muvocal.kugou.lite_rsa_public_key=
```

### 构建命令

```bash
# 运行全部单元测试
./gradlew :shared:test :desktop:test :app:testDebugUnitTest

# 构建 Android / TV 精简包（Release，开启混淆与资源压缩）
./gradlew :app:assembleRelease
./gradlew :tv:assembleRelease

# 对 unsigned 安装包签名（示例使用本机 debug 密钥，也可替换为自有密钥）
apksigner sign --ks ~/.android/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias androiddebugkey --out MuVocal-android-0.9.1.apk \
  app/build/outputs/apk/release/app-release-unsigned.apk

# 构建 Windows 可执行程序 / EXE 安装包
./gradlew :desktop:createDistributable
./gradlew :desktop:packageExe
```

## 隐私与安全

- 账号登录仅支持二维码扫码，不收集、不保存用户密码
- Token 加密后存储：Android 端使用 Android Keystore（AES-GCM），Windows 端使用系统 DPAPI，禁止明文落盘
- 不接入广告与统计 SDK，不向任何第三方服务器上传用户数据
- 不提供音频下载、导出功能，不绕过平台付费与版权限制；受限曲目会明确提示
- 应用关闭了系统自动备份，退出登录会彻底清除本地登录态

## 已知限制

- 在线功能依赖酷狗接口与账号状态，接口变动或登录失效时在线曲库不可用，本地音乐播放不受影响
- 仅支持无损 FLAC 及以下音质，不请求 Hi-Res 音质
- 酷狗加密音频格式（mgg / mflac 等）仅做识别排除，不做解密播放
- 桌面端目前仅提供 Windows 版本

## 免责声明

- 本项目为个人自用、学习交流性质的开源项目，**与酷狗音乐官方无关**，未获得任何官方授权
- 所有在线音频与歌词内容版权归原权利人所有，本项目不存储、不分发任何受版权保护的内容
- 请勿将本项目用于商业用途或任何违反平台服务协议、法律法规的场景；由此产生的一切后果由使用者自行承担
- 如果本项目侵犯了您的权益，请联系删除
