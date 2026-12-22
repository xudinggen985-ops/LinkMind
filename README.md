# LinkMind
一个帮忙分类网站资源的软件


## Android V1.5

一个原生 Android / Jetpack Compose 的智能网址收藏分类原型。

## 已实现
- 输入网址并尝试读取网页标题、description 和正文摘要
- 使用自定义关键词对标题、描述和 URL 进行匹配分类
- 自定义分类及关键词
- 本地保存收藏数据
- 搜索、按分类筛选、打开和删除网址
- 重复网址检查
- 网页读取失败时弹出手动添加窗口，可编辑网址、标题、备注并选择分类
- 支持每行一个网址的批量导入（逐条分析）
- 支持通过 Android 文件选择器导入通用 Netscape Bookmark HTML 书签文件，自动提取网址和标题并按现有规则分类

## 构建
1. 使用 Android Studio（建议较新版本）打开项目根目录。
2. 安装 JDK 17 与 Android SDK 35。
3. 等待 Gradle Sync。
4. Build > Build Bundle(s) / APK(s) > Build APK(s)。

## 当前版本限制
- 网页读取依赖目标网站允许常规 HTTP 请求；登录墙、反爬、证书异常或网络限制可能导致读取失败。
- 读取失败时会退化为按 URL 关键词分类。
- 数据目前保存在应用本地偏好设置中；卸载应用可能导致数据丢失。
- 当前为可构建源码原型，不是已签名发布 APK。
- 对于未提供 HTML 导出功能的浏览器，可先使用浏览器自带的分享/导出功能，或将书签整理为通用 HTML 文件；尚未实现各浏览器厂商的专有云同步接口。批量导入当前逐条处理，网络请求会依次发起。


## 浏览器兼容说明
LinkMind 不依赖某个浏览器品牌的专用接口，而是读取用户主动选择的通用 HTML 书签导出文件（Netscape Bookmark HTML 格式）。因此，凡是能够导出此类 HTML 文件的浏览器或书签管理工具，原则上都可以导入。不同浏览器的导出入口和文件格式可能不同；不支持导出 HTML 的浏览器，需要先通过其书签管理/导出功能转换，或使用 LinkMind 的手动添加与批量网址粘贴功能。不会在后台自动读取浏览器私有收藏数据库。


## V1.3 多分类
- 每个网址可同时匹配多个分类关键词。
- 分类筛选按“包含该分类”显示网址。
- 手动添加/读取失败后的补充表单支持多选分类。
- 旧版本保存的单分类数据会在读取时兼容，写入时升级为 categories 数组。


## V1.4 中文 / English 与分类管理
- 主界面支持中文和 English 切换，选择保存在本机。
- 分类可新增、编辑名称、编辑关键词和删除。
- 修改分类名称时同步更新收藏网址上的标签。
- 删除分类时移除关联标签；没有其他标签的网址会归入“未分类”。
- 已有网址可以单独编辑分类，支持多选。
- 默认分类关键词补充部分中英文词汇。

## V1.5
- Keyword prefixes ★, ★★, ★★★ (or *, **, ***) score 1, 3, 5. Existing keywords score 1. Each distinct keyword counts once per category; all positive matches are retained, sorted by score.
- Cards display current matching scores and fields (Title, Description, URL); manual categories are not overwritten.
- Appearance: system/light/dark, three color presets, custom #RRGGBB, full background or top cover, opacity and blur (Android 12+), reset independent of bookmarks.
- Build with Android Studio, JDK 17, SDK 35 and Gradle 8.10.2, or run the included GitHub Actions workflow. Debug APK is not release-signed. Existing installation updates require the same signing key.
- Matching logic tested with standalone Kotlin test (tests/MatchTest.kt); full Android compilation and device UI testing not performed in this environment.


## V1.6
- Adaptive launcher icon; automatic image luminance-based theme adaptation, optional manual white/black text, adjustable overlay, eight presets and RGB/hex customization.
- Interactive 1–3 star keyword editor; existing stored keyword prefixes remain readable and scores are unchanged.
- Wrapping category filters, animated item changes and section expansion, press feedback and background transitions.
- Dedicated bilingual Settings with guide, developers and version.
- The package name and preference keys are unchanged. Debug builds from fresh CI runners may use different signing keys. Verify signing certificates before attempting an in-place upgrade; do not uninstall an old installation just to install a differently signed APK.


## V1.7 · Refinement (精雕细琢)
- A/B home layout, independent Add URL and Category dialogs, animated settings navigation.
- HSV picker preserves exact chosen theme color; automatic text contrast is optional. Card opacity is 0–100%.
- Website icons (opt-out), category icons and colors, haptic feedback (opt-out), card styles, long-press actions, undo deletion, saved appearance presets, development history.
- JSON backup and merge restore includes links, categories, keyword weights, appearance and the current background image. Backups contain private URLs; keep them private.
- To make future CI APK updates use a stable key, securely configure repository Actions secret `LINKMIND_DEBUG_KEYSTORE_B64` with the base64 of an Android-compatible debug keystore (alias androiddebugkey, standard debug passwords). Never commit the keystore to the public repository. Without the secret the workflow warns and uses the runner debug key. The previous runner's private signing key is not available, so a new stable key cannot retroactively make older signed builds upgradeable. Do not uninstall while data is needed.


## V1.7.1 · Immersion (沉浸)
- Compact full-bleed wallpaper navigation, status-bar contrast, unified opacity for resource panels, search, category wall, bookmarks, statistics and floating Add button. Dialog opacity and local text protection are independently adjustable.
- Local wallpaper color sampling, adjustable outlined text/shadow and local shade. Background overlay and blur remain independent.
- Non-destructive wallpaper framing with drag, pinch, zoom, rotation, reset and simplified UI preview. Current cropped image and retained source are included in backup.
- Pin/unpin bookmarks from long-press or More menu; pins sort first in filtered results and are persisted in backup. Older backups default to unpinned.
- Full bilingual user guide and development history.

## V1.7.2 · Word Moments
- Offline word card in Settings with expandable usage and a refresh button. Original sample set: 30 words, approximate exam-group selections, not a comprehensive or official list.
- Bilingual version easter egg and commemorative card.
