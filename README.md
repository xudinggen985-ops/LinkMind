<div align="center">
<img src="docs/images/logo.png" width="104" alt="LinkMind 黑猫书签">

# LinkMind

**把网页分享到 LinkMind，按自己的习惯整理收藏。**

Save links from any Android app, organize them with your own rules and find them again.

[![Release](https://img.shields.io/github/v/release/xudinggen985-ops/LinkMind?color=ba5048)](https://github.com/xudinggen985-ops/LinkMind/releases/latest)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-247052)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-65549a)

**[V2.0.0 共存版 APK](https://github.com/xudinggen985-ops/LinkMind/releases/download/v2.0.0/LinkMind-V2.0.0-alongside.apk)** · [标准 APK](https://github.com/xudinggen985-ops/LinkMind/releases/download/v2.0.0/LinkMind-V2.0.0.apk) · [源码 ZIP](https://github.com/xudinggen985-ops/LinkMind/releases/download/v2.0.0/LinkMind-V2.0.0-source.zip) · [校验文件](https://github.com/xudinggen985-ops/LinkMind/releases/download/v2.0.0/LinkMind-V2.0.0-SHA256SUMS.txt) · [历代版本](https://github.com/xudinggen985-ops/LinkMind/releases)

</div>

## V2.0.0 · Liquid 流光

首页保留搜索、分类和收藏。点左上角的星图探索自己的收藏，点右上角的清单整理网址。

| 入口 | 可以做什么 |
| --- | --- |
| 左上角 · 收藏星图 | 搜索、拖动、双指缩放、双击复位。星点代表网址，光晕标出置顶。可切换星空与星座视图，导出当前画面。 |
| 星图 → 时光回溯 | 随机重温、按月查找、回顾历史上的今天和最初收藏。导入的旧网址可能显示导入日期。 |
| 星图 → 收藏统计 | 查看近 91 天热力图、半年趋势、分类和域名分布。访问次数需手动开启，仅在本机记录从应用内打开的链接。 |
| 右上角 · 整理收藏 | 多选、加分类、置顶、分享、导出或删除。拖动手柄调整分类和置顶顺序，回收站保留 30 天。 |
| 收藏卡片 | 默认左滑编辑，右滑置顶。点图标查看最后检测、重新检测、更换图标或添加桌面快捷方式。 |
| 分类管理 | 点分类左侧的图标设置封面或分享标题和网址。分享前请检查私人链接。 |
| 设置 → 外观与布局 | 液态、薄雾、画布、经典四种外观，可预览、保存和导入导出样式。主题文件不含壁纸或网址。 |
| 设置 → 个性化与交互 | 调整动效、手势和性能档位。轻量模式跳过玻璃折射与纸张颗粒。 |
| 设置 → 数据与备份 | 预览新增与重复数量，按需合并、保留本地或优先使用备份。 |
| Android 桌面小组件 | 添加 LinkMind 组件后展示前三条置顶网址，点标题回到应用。 |

**状态点**　🟢 最近一次响应正常　🟡 跳转、受限或待复查　🔴 疑似失效　⚪ 未检测、已跳过或不支持。自动检测分批运行，状态可能滞后。应用不会自动删除网址。

**升级建议**　从旧版导出备份到应用外的文件夹。共存版（`com.linkmind.app.liquid`，桌面名 LinkMind 2）拥有独立数据，可导入旧备份并保留原应用。标准版（`com.linkmind.app`）沿用旧包名，签名不同会导致覆盖安装失败。请勿在确认数据完整前卸载旧应用。

## 从收藏到查找

1. **添加网址**　在浏览器里点「分享」并选择 LinkMind，也可以粘贴多行网址，或导入浏览器导出的 Netscape Bookmark HTML 文件。
2. **设定分类**　为分类添加关键词。比如给「开发」添加 ★★★ GitHub，给「学习」添加 ★★ 教程。一篇 GitHub 教程可以同时归入两个分类。匹配结果可手动调整。
3. **找回收藏**　用搜索和分类筛选缩小范围，长按置顶常用网站。在网址管理中查看重复项和链接检测结果。检测失败也可能是网络或网站访问限制导致的。
4. **调整外观**　在两种首页布局间切换，裁剪壁纸，调整卡片透明度、文字保护和深浅色。应用支持中文和英文。

### English quick start

Share a page to LinkMind, paste several URLs or import a browser bookmark HTML file. Assign weighted keywords to categories and review the matches. A link can belong to several categories. Search, filter or pin bookmarks, check links and customize the layout. Open Galaxy at the top left for the star map, Rewind and Insights. Use the checklist on the right for batch actions, ordering and the bin. Tap a site icon for status, a custom icon or a shortcut. Swipe left to edit and right to pin. Visit counts are opt-in.

The alongside APK installs as **LinkMind 2** in a separate data space. Export from your old app, then import the backup into LinkMind 2. Keep the old installation until you confirm your bookmarks and settings.

## 安装与备份 · Installation

发布页提供 Android 8.0 及以上版本使用的调试 APK。不同版本的签名可能不同，换版本前请先导出备份并妥善保管。若无法覆盖安装，请先确认备份可用再考虑卸载。旧版可能无法读取新版备份。

These are debug builds. Export a backup before switching versions. Signing keys may differ, and uninstalling removes local data. Backups can contain private URLs.

网页信息读取和链接检测会向目标网站发起网络请求。遇到需要登录或无法读取的网页，可以手动填写标题与分类。

## 开发历程 · Release history

- **[v2.0.0](https://github.com/xudinggen985-ops/LinkMind/releases/tag/v2.0.0)**　流光主题、星图、回溯、统计、批量操作、桌面组件与备份预览 / Liquid, Galaxy, Rewind, Insights, batch actions, widgets and merge preview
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

## 界面与性能

壁纸在后台解码，先载入缓存预览。玻璃面板共用同一份降采样的背景，通过局部放大、渐变和边缘高光近似折射。星图和统计按需计算。性能随设备、壁纸和收藏数量而变化。

## 构建与发布 · Development

使用 JDK 17、Android SDK 35 和 Gradle 8.10.2，在项目根目录运行

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
# 可选的共存版 / Optional alongside build
gradle -Palongside=true :app:assembleDebug
```

[GitHub Actions](https://github.com/xudinggen985-ops/LinkMind/actions/workflows/android.yml) 会运行单元测试、构建并验证调试 APK。若需保持签名一致，在 Actions Secrets 中配置 `LINKMIND_DEBUG_KEYSTORE_B64`，使用标准 Android 调试密钥配置。请勿提交密钥文件。

发布前核对源码版本与标签，验证 APK，上传安装包、源码和校验文件，更新首页及开发历程，并将验证后的版本同步到 `main`。

**开发者 · Developers**　LoneRanger_X & ChatGPT
