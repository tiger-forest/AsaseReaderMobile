<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" alt="浅濑阅读器 Android 端" />
</p>

# 浅濑阅读器 Android 端（AsaseReaderMobile）

**浅濑阅读器（Asase Reader）的 Android 离线伴侣端。** 基于 Kotlin + Jetpack Compose（Material 3）构建，沿用桌面端的温润纸感配色与数据格式，通过 WebDAV 单向拉取电脑端备份，在手机上离线阅读漫画与视频章节。

> 桌面端仓库：[tiger-forest/AsaseReader](https://github.com/tiger-forest/AsaseReader)（Windows 本地离线漫画阅读器，负责管理书库与上传 WebDAV 备份）
>
> **使用边界**：仅用于个人离线阅读，不做下载、编辑或二次分发。

---

## 功能特性

- **底部三页签结构**：
  - **首页（最近阅读）**：纯本地记录最近阅读的作品、章节与页码/播放进度，支持一键续读；清空记录带二次确认弹窗。
  - **书架**：双列作品封面网格，支持关键词搜索（标题 / 作者 / 标签）、多选标签（「含任一 / 需全部」切换）、作者筛选及排序。
  - **设置**：日间纸感 / 夜间炭黑 / 跟随系统外观切换、默认阅读器风格切换、WebDAV 配置与连接测试、从云端恢复书库。
- **双阅读器风格**：
  - **标准风格**：支持「连续滚动」与「单页翻页（双指缩放 / 双击放大）」，单击画面显隐进度条与上下章切换。
  - **Pixiv 风格**：纵向连续滚动浏览 + 底部常驻小巧半透明胶囊工具条；单击任意图片打开全屏左右滑切图模式，退出后自动同步浏览位置。
  - **横屏支持**：阅读器内一键切换横竖屏，退出阅读自动恢复默认方向。
- **视频章节播放**：基于 Media3 ExoPlayer 原生播放本地视频章节，自动记录播放位置。
- **双书库来源**：
  - **WebDAV 云端同步**：固定访问 WebDAV `.../AsaseReader/` 下的 `latest.json` 与 `asase_backup_*.zip`，支持 Zip Slip 安全解压校验与「清空重拉 / 保留旧书架备份」两种恢复策略。
  - **手机本地目录（适合大书库）**：支持直接选择手机本地存储中的 PC 端 `shelf_dir` 目录（需授权所有文件访问权限并包含 `library.json`），零压缩传输即可高速直读。
- **数据完全互通**：
  - 直接解析桌面端 `library.json`（v2，兼容 v1 只读）与各章节 `meta.json`。

---

## 从电脑端同步书库

1. 在电脑端 **浅濑阅读器** 中配置 WebDAV 并执行一次备份（网盘内会生成 `AsaseReader/latest.json` 与 `asase_backup_*.zip`）。
2. 在手机端打开 **设置**：
   - 填写与电脑端相同的 WebDAV 地址、用户名和密码（密码在本地使用 Android Keystore 加密存储）。
   - 点击 **测试连接**，确认可读取云端最新备份信息。
   - 点击 **从云端恢复**，选择「清空重拉（推荐）」或「覆盖前保留本地备份」，等待下载解压完成即可开始阅读。

---

## 从源码构建

- **环境要求**：Android Studio（建议 Ladybug 及以上）或 JDK 17+、Android SDK（`compileSdk 36`，`minSdk 26`，`targetSdk 35`）。

```bash
# 运行单元测试
./gradlew testDebugUnitTest

# 构建 Debug APK（输出位于 app/build/outputs/apk/debug/app-debug.apk）
./gradlew assembleDebug
```

---

## 许可

[MIT](LICENSE) · Copyright (c) 2026 **浅濑凛 (Asase Rin)**
