# ReadingMaster

[下载 Android 版](https://github.com/wyz0903/ReadingMaster/releases/latest) · [界面预览与文件校验](https://wyz0903.github.io/tools/readingmaster/) · [English overview](https://wyz0903.github.io/en/tools/readingmaster/) · [MIT License](LICENSE)

在 Android 8.0 及以上设备离线阅读本地 TXT，按书名或作者找书，调整排版，复制带出处的摘录。无广告、无数据采集，无需授予所有文件访问权限。

<a href="https://wyz0903.github.io/tools/readingmaster/"><img src="https://wyz0903.github.io/previews/readingmaster/shelf.webp" width="31%" alt="书架和阅读进度"> <img src="https://wyz0903.github.io/previews/readingmaster/type.webp" width="31%" alt="字号、纸色和段落设置"> <img src="https://wyz0903.github.io/previews/readingmaster/night.webp" width="31%" alt="夜间阅读"></a>

## 安装与升级

下载并运行已签名的 `ReadingMaster-<version>-android.apk`。升级时直接覆盖安装，保留书架、进度、书签和设置。请勿先卸载或清除应用数据，这会移除书籍副本和阅读记录。原始 TXT 不受影响。

日常阅读无需网络。仅在设置中主动检查更新时，应用才会使用 `INTERNET` 权限查询 [GitHub Releases](https://github.com/wyz0903/ReadingMaster/releases)。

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

## 从源码构建

应用没有第三方运行时依赖。构建使用 Java 17、Android SDK 36、AGP 8.13.0、Gradle 8.14.3。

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
