<div align="center">
<img src="docs/images/logo.png" width="104" alt="LinkMind 黑猫书签">

# LinkMind

**把网页分享到 LinkMind，按自己的习惯整理收藏。**

Save links from any Android app, organize them with your own rules and find them again.

[![Release](https://img.shields.io/github/v/release/xudinggen985-ops/LinkMind?color=ba5048)](https://github.com/xudinggen985-ops/LinkMind/releases/latest)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-247052)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-65549a)

**[下载 V2.0.0 APK](https://github.com/xudinggen985-ops/LinkMind/releases/download/v2.0.0/LinkMind-V2.0.0.apk)** · [源码 ZIP](https://github.com/xudinggen985-ops/LinkMind/releases/download/v2.0.0/LinkMind-V2.0.0-source.zip) · [SHA-256](https://github.com/xudinggen985-ops/LinkMind/releases/download/v2.0.0/LinkMind-V2.0.0-SHA256SUMS.txt) · [全部版本](https://github.com/xudinggen985-ops/LinkMind/releases)

</div>

## V2.0.0 · Sketch

长按收藏加入**稍后读**，点勾即可移出待读列表，原收藏仍会保留。用**已置顶**快速查看常用网址，或从当前结果里**随机一条**，先预览再打开。恢复备份前可以看到预计新增和合并的数量。

以下为 V1.9.0 界面，V2.0.0 新增筛选栏与手绘黑猫图标。

| 收藏与分类 · Bookmarks | 设置与单词时光 · Settings |
| :---: | :---: |
| <img src="docs/images/bookmarks.webp" width="300" alt="按分类筛选收藏，查看网址标签"> | <img src="docs/images/settings.webp" width="300" alt="单词卡片和分组设置"> |

## 从收藏到查找

1. **添加网址**　在浏览器里点「分享」并选择 LinkMind，也可以粘贴多行网址，或导入浏览器导出的 Netscape Bookmark HTML 文件。
2. **设定分类**　为分类添加关键词。比如给「开发」添加 ★★★ GitHub，给「学习」添加 ★★ 教程。一篇 GitHub 教程可以同时归入两个分类。匹配结果可手动调整。
3. **找回收藏**　用搜索和分类筛选缩小范围，长按置顶常用网站。在网址管理中查看重复项和链接检测结果。检测失败也可能是网络或网站访问限制导致的。
4. **调整外观**　在两种首页布局间切换，裁剪壁纸，调整卡片透明度、文字保护和深浅色。应用支持中文和英文。

### English quick start

Share a page to LinkMind, paste several URLs or import a browser bookmark HTML file. Assign weighted keywords to categories and review the matches. A link can belong to several categories. Search, filter or pin bookmarks, check links and customize the layout. Hold a bookmark to add it to Later. Check it off to keep the bookmark but clear its reading status. Shuffle previews a filtered result. Review new and duplicate counts before restoring.

## 安装与备份 · Installation

发布页提供 Android 8.0 及以上版本使用的调试 APK。不同版本的签名可能不同，换版本前请先导出备份并妥善保管。若无法覆盖安装，请先确认备份可用再考虑卸载。旧版可能无法读取新版备份。

These are debug builds. Export a backup before switching versions. Signing keys may differ, and uninstalling removes local data. Backups can contain private URLs.

网页信息读取和链接检测会向目标网站发起网络请求。遇到需要登录或无法读取的网页，可以手动填写标题与分类。

## 开发历程 · Release history

- **[v2.0.0](https://github.com/xudinggen985-ops/LinkMind/releases/tag/v2.0.0)**　手绘黑猫、稍后读、置顶筛选、随机重温与备份预览 / Sketch, read later, pinned filter, shuffle and merge preview
- **[v1.9.0](https://github.com/xudinggen985-ops/LinkMind/releases/tag/v1.9.0)**　设置重构、600 词离线库与网址健康检测 / Grouped settings, 600 offline words and link checks
- **[v1.8.0](https://github.com/xudinggen985-ops/LinkMind/releases/tag/v1.8.0)**　分享收藏、智能搜索与自学习分类 / Share to save, search and local learning
- **[v1.7.3](https://github.com/xudinggen985-ops/LinkMind/releases/tag/v1.7.3)**　流畅度优化、联网词包与分类确认 / Smoother scrolling, word packs and review
- **[v1.7.2](https://github.com/xudinggen985-ops/LinkMind/releases/tag/v1.7.2)**　单词时光与纪念彩蛋 / Word Moments and anniversary card
- **[v1.7.1](https://github.com/xudinggen985-ops/LinkMind/releases/tag/v1.7.1)**　沉浸式壁纸、背景裁剪与文字保护 / Wallpaper cropping and contrast
- **[v1.7](https://github.com/xudinggen985-ops/LinkMind/releases/tag/v1.7)**　双布局、交互动效与数据备份 / Dual layouts, motion and backups
- **[v1.6](https://github.com/xudinggen985-ops/LinkMind/releases/tag/v1.6)**　应用图标、分类布局和文字对比度 / App icon and category layout
- **[v1.5](https://github.com/xudinggen985-ops/LinkMind/releases/tag/v1.5)**　星级关键词、自定义主题与壁纸 / Weighted keywords and themes
- **v1.4**　中英文切换与分类管理 / Bilingual interface and category management
- **v1.3**　单个网址支持多个分类 / Multiple categories per link
- **早期原型**　网址录入、网页信息读取、关键词匹配与本地收藏 / Local bookmarks and keyword matching

## 后续计划 · Roadmap

- 探索更多黑猫书签图标。
- 改进备份兼容性提示，方便跨版本迁移。

## 构建与发布 · Development

使用 JDK 17、Android SDK 35 和 Gradle 8.10.2，在项目根目录运行

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
```

[GitHub Actions](https://github.com/xudinggen985-ops/LinkMind/actions/workflows/android.yml) 会运行单元测试、构建并验证调试 APK。若需保持签名一致，在 Actions Secrets 中配置 `LINKMIND_DEBUG_KEYSTORE_B64`，使用标准 Android 调试密钥配置。请勿提交密钥文件。

发布前核对源码版本与标签，验证 APK，上传安装包、源码和校验文件，更新首页及开发历程，并将验证后的版本同步到 `main`。

**开发者 · Developers**　LoneRanger_X & ChatGPT
