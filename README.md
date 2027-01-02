<div align="center">
<img src="docs/images/logo.png" width="104" alt="LinkMind 黑猫书签">

# LinkMind

**把网页分享到 LinkMind，按自己的习惯整理收藏。**

Save links from any Android app, organize them with your own rules and find them again.

[![Release](https://img.shields.io/github/v/release/xudinggen985-ops/LinkMind?color=ba5048)](https://github.com/xudinggen985-ops/LinkMind/releases/latest)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-247052)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-65549a)

**[下载 V2.0.9 APK](https://github.com/xudinggen985-ops/LinkMind/releases/download/v2.0.9-scroll-first/LinkMind-V2.0.9.apk)** · [源码 ZIP](https://github.com/xudinggen985-ops/LinkMind/releases/download/v2.0.9-scroll-first/LinkMind-V2.0.9-source.zip) · [SHA-256](https://github.com/xudinggen985-ops/LinkMind/releases/download/v2.0.9-scroll-first/LinkMind-V2.0.9-SHA256SUMS.txt) · [全部版本](https://github.com/xudinggen985-ops/LinkMind/releases)

</div>

## V1.9.0 · Clarity

新版把设置按用途分组，支持搜索使用说明。收藏页可以切换紧凑卡片，网址管理支持自动检查链接，单词时光内置 600 个离线词条。

| 收藏与分类 · Bookmarks | 设置与单词时光 · Settings |
| :---: | :---: |
| <img src="docs/images/bookmarks.webp" width="300" alt="按分类筛选收藏，查看网址标签"> | <img src="docs/images/settings.webp" width="300" alt="单词卡片和分组设置"> |

## 从收藏到查找

1. **添加网址**　在浏览器里点「分享」并选择 LinkMind，也可以粘贴多行网址，或导入浏览器导出的 Netscape Bookmark HTML 文件。
2. **设定分类**　为分类添加关键词。比如给「开发」添加 ★★★ GitHub，给「学习」添加 ★★ 教程。一篇 GitHub 教程可以同时归入两个分类。匹配结果可手动调整。
3. **找回收藏**　用搜索和分类筛选缩小范围，长按置顶常用网站。在网址管理中查看重复项和链接检测结果。检测失败也可能是网络或网站访问限制导致的。
4. **调整外观**　在两种首页布局间切换，裁剪壁纸，调整卡片透明度、文字保护和深浅色。应用支持中文和英文。

### English quick start

Share a page to LinkMind, paste several URLs or import a browser bookmark HTML file. Assign weighted keywords to categories and review the matches. A link can belong to several categories. Search, filter or pin bookmarks, check links and customize the layout. V1.9.0 adds grouped settings, searchable help and 600 offline vocabulary entries.

## 安装与备份 · Installation

发布页提供 Android 8.0 及以上版本使用的调试 APK。不同版本的签名可能不同，换版本前请先导出备份并妥善保管。若无法覆盖安装，请先确认备份可用再考虑卸载。旧版可能无法读取新版备份。

These are debug builds. Export a backup before switching versions. Signing keys may differ, and uninstalling removes local data. Backups can contain private URLs.

网页信息读取和链接检测会向目标网站发起网络请求。遇到需要登录或无法读取的网页，可以手动填写标题与分类。

## V2.0.0
- 壁纸缓存与单层显示、减少列表重绘；交互与界面层次优化。
- 本地学习证据优先考虑域名与置信度，仍保留用户确认。
- 网址正常响应显示绿点；新增使用时分批检查，遵守网络设置。
- 应用图标使用原有蜡笔黑猫书签，旧功能和数据格式保留。

## V2.0.1
- 启动时在后台准备自定义壁纸和亮度分析，首页首次绘制直接使用用户壁纸。没有壁纸或图片损坏时使用默认背景，不延迟第二次加载。
- 使用独立黑猫图标资源及位图回退，启动入口显式指定新图标。
- 不迁移或删除收藏、设置及壁纸。 

## V2.0.2
- 首页快速滑动期间保留已有的壁纸文字配色，列表停稳后按卡片位置重新计算对比度。
- 悬浮添加按钮在列表停稳后才改变尺寸。GitHub Actions 产出使用原有签名配置的非调试 APK。

## V2.0.3 · Image recognition
- 点击添加网址 → 从图片识别网址，离线读取图片文字并提取网址，支持修改、删除、确认后批量去重与分类。仅确认后读取网页，不上传图片。
- 新触摸可停止惯性滑动，精简卡片绘制，添加按钮使用固定不透明背景；分类切换为横向单行。
- 紧凑模式只显示确认正常的绿色网址状态点，详细状态仍在网址管理中可见；手动检测允许重试待复查项目。

## V2.0.4 · Unified materials
- 首页恢复 Compose 原生滚动，关闭端点弹性拉伸；移除额外拖动拦截、逐条壁纸取色、文字阴影和按压缩放。
- 首页与设置共用静态中性材质、圆角和配色；背景模糊预先生成，不参与滚动实时渲染。壁纸和已有偏好保留。
- 图片网址识别扩展到常见 OCR 空格、断行、全角标点、缺失协议符号；不猜测缺失域名，确认后导入。

## V2.0.5 · Fluid motion
- 设置首页、子页及返回使用短距离方向性滑入滑出与淡入淡出。
- 首页固定标题与添加按钮随滚动状态轻微收束、停稳后回弹，按钮与设置箭头使用原生按压交互。
- 不改动原生列表滑动、布局、卡片数据和静态材质；不对滚动中的列表项逐个执行动画。

## V2.0.8 · Native stretch
- 以已确认跟手的 V2.0.5 为基础，恢复旧版 Compose/Android 原生列表端点拉伸与回弹。
- 不使用 V2.0.6/V2.0.7 的自制卡片缩放与传播波，不恢复手势拦截或实时壁纸计算。
- Android 12+ 的原生拉伸效果随设备系统实现；旧系统可能采用边缘光效。其他数据、OCR、材质与转场不变。

## V2.0.9 · Scroll first
- 升级 Compose 至 1.8.3，以使用公开的原生 OverscrollEffect。
- 首页继续使用系统边缘拉伸渲染器；列表优先接收全部滑动位移与惯性速度，剩余量才交给边界效果。
- 反向移动时原生拉伸可以独立复位，不再先从列表位移中扣除复位量。没有自制缩放或触摸拦截。

## 开发历程 · Release history

- **[v2.0.3](https://github.com/xudinggen985-ops/LinkMind/releases/tag/v2.0.3)**　列表停稳后加载缺失图标，同站点共用缓存，失败请求短暂冷却。详细卡片展开时计算匹配依据。 / Load missing icons at rest, reuse origin-level results and compute match details on expansion.

- **v2.0.2**　减少快速滑动时的壁纸对比度计算和按钮布局变化 / Reduce wallpaper contrast and button layout work during fast scrolling.

- **v2.0.1**　壁纸首帧加载与桌面图标兼容性修复 / First-frame wallpaper and launcher icon compatibility.

- **v2.0.0**　性能、动效、布局、分类推荐、网址状态与黑猫图标 / Performance, motion, layout, learned suggestions, link health and cat icon.

- **v1.9.1 · Performance**　优化壁纸冷启动解码，按设备显示分辨率采样，降低大图首次加载的内存与解码压力 / Display-aware wallpaper decoding for faster cold starts.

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

- 探索更多黑猫书签图标和空收藏页设计。
- 改进备份兼容性提示，方便跨版本迁移。

## 构建与发布 · Development

使用 JDK 17、Android SDK 35 和 Gradle 8.10.2，在项目根目录运行

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
```

[GitHub Actions](https://github.com/xudinggen985-ops/LinkMind/actions/workflows/android.yml) 会运行单元测试、构建并验证调试 APK。若需保持签名一致，在 Actions Secrets 中配置 `LINKMIND_DEBUG_KEYSTORE_B64`，使用标准 Android 调试密钥配置。请勿提交密钥文件。

发布前核对源码版本与标签，验证 APK，上传安装包、源码和校验文件，更新首页及开发历程，并将验证后的版本同步到 `main`。

**开发者 · Developers**　LoneRanger_X & ChatGPT



### V2.1 — 网站名称与简介

- 自动清理网页标题中的常见分隔后缀，过长标题进行简写，缺失标题时显示域名。
- 编辑网址或确认分类时可填写备注名称与自定义简介。备注名称优先显示，清空后恢复自动简写名称。
- 原始网页标题、网页简介及分类依据不变；备注名称与简介可以搜索，并随收藏备份与恢复。
- 保留 V2.0.9 的原生滚动、边缘拉伸和滑动优先机制。


### V2.2 — 高效收藏管理

- 批量移动、添加分类及删除；可撤销最近 15 次管理操作。
- 访问频率、最近访问及收藏时间排序，分类内搜索，稍后阅读。
- 分类合并、网址替换、长期未访问候选清理、HTML 书签导出。
- 三种安卓原生桌面小组件：常用网址 2×2、分类收藏 4×2、快捷操作 4×1。长按桌面空白处→小组件→LinkMind→选择样式→配置→保存。支持主题和自定义背景，不定时联网刷新。

### V2.3 — 材质与桌面体验

- 可选经典哑光与轻透玻璃；使用缓存静态渐变、边缘高光，不进行实时折射与模糊。
- 重做三种桌面小组件，支持主题、HSV 与 HEX 自定义颜色、透明度、真实配置预览；为系统提供动态、布局和图片三种预览兼容方式。
- 首页搜索上移；帮助页搜索优先，全部条目默认折叠，新功能纳入统一索引。

### V2.4 — Bookmark · 书签

- 原创叠页书签导航，首页无固定标题；书签顶部圆角，前方圆角书页覆盖直边、默认齐平。
- 极简列表、旧卡片样式仍可切换；原生滚动与手势优先机制保留。
- 新增纸感材质、壁纸取色、分类排序、星图入口与添加网址底部面板。
- 帮助按功能分组、默认折叠；桌面小组件采用原生 dp 圆角轮廓而非缩放位图圆角。
