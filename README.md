# ReadingMaster · 本地 TXT 阅读器

轻量、专注的 Android 本地 TXT 阅读器，支持 Android 8.0 及以上，零第三方运行时依赖。

- **离线优先**：阅读、书架、书签、搜索与排版全程在本地完成，无广告、无数据采集，无需“所有文件访问权限”。
- **按需检查更新**：应用仅声明 `INTERNET` 权限用于用户在“设置 → 检查更新”中**手动**查询 [GitHub Releases](https://github.com/wyz0903/ReadingMaster/releases)，日常阅读不发起任何网络请求。

## 主要功能

| 功能 | 说明 |
| --- | --- |
| 本地导入 | 在系统文件选择器中单选或多选 TXT，按内容去重。单本直接打开，多本导入后汇总成功、重复与失败数量。支持其他应用的“打开方式 / 分享”，单个文件上限 24 MiB。 |
| 书架整理 | 网格与列表仅渲染可见行。点排序文字可按未读、在读、已读完筛选，按最近阅读、书名或进度排序。搜索可匹配书名与作者，兼容全角和半角输入。 |
| 编码识别 | 自动识别 UTF-8、GB18030（含 GBK）、Big5、UTF-16LE 与 UTF-16BE，遇歧义时可在导入面板手动指定编码。 |
| 智能分章与题记 | 自动识别中文章、卷、节、回、数字标题及常见英文标题；支持章节开头的署名题记与正文分色（可在设置中关闭）。 |
| 细腻排版 | 内置黑体、宋体并支持导入本地 TTF / OTF / TTC 字体（最大 48 MiB）；支持五种日间纸色与夜间模式，以及字号（13–36）、行距、段距、边距、加粗、首行缩进调节。 |
| 个人默认设置 | 在“设置 → 我的默认设置”中保存或恢复个人常用排版与操作偏好；排版面板支持单独恢复排版默认。 |
| 翻页与手势 | 轻点两侧、滑动、音量键、方向键、Page Up / Down 或空格键翻页。支持翻页动画、独立亮度与常亮，切换纸色保留分页。 |
| 目录、书签与搜索 | 按标题筛选章节，长按正文增删书签。在全书或本章精确查找，高亮结果，支持上一处、下一处和跳回原处。 |
| 摘录 | 从阅读菜单进入本页摘录，长按选字或复制整页，可附上书名、作者与章节。 |
| 手动检查更新 | 在书架或阅读设置中点击“检查更新”，查询最新正式版本并一键打开 APK 下载链接或发布页。 |

## 安装与升级

1. 前往 [GitHub Releases](https://github.com/wyz0903/ReadingMaster/releases) 下载最新版已签名的 Android APK（`ReadingMaster-<version>-android.apk`）并安装。
2. 已有旧版的用户可直接覆盖安装同一签名发布包，书架书籍、阅读进度、书签及个人设置会自动保留。

> 书籍副本、阅读进度、设置和书签仅保存在应用私有目录中，卸载或清除应用数据会移除这些记录，手机中的原始 TXT 文件不受影响。

## 从源码构建

项目使用 Java 17、Android SDK 36、AGP 8.13.0、Gradle 8.14.3，不依赖额外三方运行时库。

```bash
# 构建调试包
./gradlew :app:assembleDebug

# 运行单元测试与 Lint 检查
./gradlew :app:testDebugUnitTest :app:lintRelease

# 发布版会使用 R8 缩减代码和资源
./gradlew :app:assembleRelease
```

在 Windows PowerShell 中可使用 `.\gradlew.bat` 替代 `./gradlew`。

### 发布签名配置（可选）

如需构建带签名的发布包（`:app:assembleRelease`），请在项目根目录创建本地 `signing.properties`（已被 `.gitignore` 忽略，请勿提交到版本库）：

```properties
storeFile=your-keystore.jks
keyAlias=your-alias
password=your-password
```

## 开源协议

本项目基于 [MIT License](LICENSE) 开源。
