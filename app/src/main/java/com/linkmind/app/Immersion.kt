package com.linkmind.app

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.collect
import kotlin.math.*

/** A small spatial sample of the rendered bitmap; independent of global average brightness. */
class WallpaperSamples(bitmap: ImageBitmap) {
    private val n = 40
    private val sourceWidth = bitmap.width.toFloat()
    private val sourceHeight = bitmap.height.toFloat()
    private val grid = Bitmap.createScaledBitmap(bitmap.asAndroidBitmap(), n, n, true).let { tiny ->
        Array(n * n) { i -> Color(tiny.getPixel(i % n, i / n)) }
    }
    val dark = grid.sumOf { it.luminance().toDouble() } / grid.size < .32
    fun sample(position: Offset, bounds: IntSize, root: IntSize, globalOverlay: Color): Color {
        if (root.width <= 0 || root.height <= 0) return Color.Gray
        val scale = max(root.width / sourceWidth, root.height / sourceHeight)
        val dx = (root.width - sourceWidth * scale) / 2
        val dy = (root.height - sourceHeight * scale) / 2
        var red = 0f; var green = 0f; var blue = 0f; var count = 0
        for (y in 0..4) for (x in 0..4) {
            val sx = ((position.x + bounds.width * (x + .5f) / 5 - dx) / (sourceWidth * scale) * n).toInt().coerceIn(0, n - 1)
            val sy = ((position.y + bounds.height * (y + .5f) / 5 - dy) / (sourceHeight * scale) * n).toInt().coerceIn(0, n - 1)
            val c = grid[sy * n + sx]
            red += c.red; green += c.green; blue += c.blue; count++
        }
        return globalOverlay.compositeOver(Color(red / count, green / count, blue / count))
    }
}
data class ImmersionStyle(
    val samples: WallpaperSamples?, val root: IntSize, val overlay: Color,
    val auto: Boolean, val textMode: String, val protection: String,
    val strength: Float, val localShade: Float
)
val LocalImmersion = staticCompositionLocalOf { ImmersionStyle(null, IntSize.Zero, Color.Transparent, true, "auto", "both", .7f, .25f) }
internal val LocalWallpaperList = staticCompositionLocalOf<LazyListState?> { null }
val LocalInk = compositionLocalOf { Color.Unspecified }
val LocalShadowInk = compositionLocalOf { Color.Unspecified }

fun contrastInk(color: Color): Color = if (color.luminance() > .179f) Color.Black else Color.White
fun ImmersionStyle.ink(background: Color, fallback: Color): Color =
    when (textMode) { "white" -> Color.White; "black" -> Color.Black; else -> if (auto) contrastInk(background) else fallback }

private class RegionContrast(
    private val style: ImmersionStyle,
    private val tint: Color,
    initial: Color,
) {
    var coordinates: LayoutCoordinates? = null
    var ink by mutableStateOf(initial)
        private set

    private var lastCell: IntOffset? = null
    private var lastBounds = IntSize.Zero
    private val step = max(1, style.root.height / 30)

    fun update() {
        val layout = coordinates?.takeIf { it.isAttached } ?: return
        val position = layout.positionInRoot()
        val cell = IntOffset((position.x / step).toInt(), (position.y / step).toInt())
        val bounds = layout.size
        if (cell == lastCell && bounds == lastBounds) return
        lastCell = cell
        lastBounds = bounds
        val background = style.samples!!.sample(position, bounds, style.root, style.overlay)
        ink = contrastInk(tint.compositeOver(background))
    }
}

/** Computes contrast against wallpaper pixels behind each actual region, after blending its own surface. */
@Composable
fun ImmersiveRegion(
    modifier: Modifier = Modifier,
    tint: Color = Color.Transparent,
    radius: Int = 14,
    protect: Boolean = true,
    trackPosition: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalImmersion.current
    val base = MaterialTheme.colorScheme
    val active = style.samples != null
    val tracking = trackPosition && active && style.auto && style.textMode == "auto" && tint.alpha < 1f
    val initial = if (active || tint.alpha > 0f) style.ink(tint.compositeOver(base.background), base.onSurface) else base.onSurface
    val scroll = LocalWallpaperList.current
    val tracker = if (tracking) remember(style, tint, initial) { RegionContrast(style, tint, initial) } else null
    val track = if (tracker == null) Modifier else {
        if (scroll != null) {
            LaunchedEffect(scroll, tracker) {
                snapshotFlow { scroll.isScrollInProgress }.collect { scrolling ->
                    if (!scrolling) tracker.update()
                }
            }
        }
        Modifier.onGloballyPositioned { coordinates ->
            tracker.coordinates = coordinates
            // Keep the previous ink through dragging and fling; sample the final position at rest.
            if (scroll?.isScrollInProgress != true) tracker.update()
        }
    }
    val foreground = tracker?.ink ?: initial
    val counter = if (foreground == Color.White) Color.Black else Color.White
    val shade = if (active && protect && style.protection in listOf("shade", "both")) {
        // Protection is local and fades as a card becomes opaque. Exact card opacity itself is unchanged.
        counter.copy(alpha = (style.localShade * (1f - tint.alpha)).coerceIn(0f, 1f))
    } else Color.Transparent
    val themed = base.copy(onSurface = foreground, onSurfaceVariant = foreground, onBackground = foreground,
        primary = if (active) foreground else base.primary, onPrimary = if (active) counter else base.onPrimary, onSecondaryContainer = foreground,
        outline = foreground.copy(alpha = .60f), outlineVariant = foreground.copy(alpha = .3f))
    val shadowEnabled = active && protect && style.protection in listOf("outline", "both") && style.strength > 0f
    val shape = RoundedCornerShape(radius.dp)
    Box(modifier.then(track).clip(shape)
        .background(shade.compositeOver(tint))) {
        MaterialTheme(colorScheme = themed) {
            CompositionLocalProvider(LocalContentColor provides foreground,
                LocalInk provides foreground, LocalShadowInk provides if (shadowEnabled) counter else Color.Unspecified) {
                val textStyle = LocalTextStyle.current
                if (shadowEnabled) {
                    val shadow = Shadow(counter.copy(alpha = style.strength), Offset(0f, 1f), 1f + style.strength * 2f)
                    ProvideTextStyle(textStyle.copy(shadow = shadow)) { content() }
                } else content()
            }
        }
    }
}

@Composable
fun ImmersiveText(
    text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current,
    maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip, query:String=""
) {
    val ink = LocalInk.current
    val opposing = LocalShadowInk.current
    val strength = LocalImmersion.current.strength
    val outline = opposing != Color.Unspecified
    val px = with(LocalDensity.current) { (0.6f + 1.4f * strength).dp.toPx() }
    val textColor = if (ink == Color.Unspecified) LocalContentColor.current else ink
    val textStyle = if (outline) style.copy(shadow = Shadow(opposing.copy(alpha = strength), Offset.Zero, px)) else style
    if (query.isBlank()) {
        Text(text, modifier = modifier, color = textColor, style = textStyle, maxLines = maxLines, overflow = overflow)
        return
    }
    val highlight=MaterialTheme.colorScheme.primary.copy(alpha=.32f)
    val label=remember(text,query,highlight) {
        androidx.compose.ui.text.buildAnnotatedString {
            append(text)
            for(raw in query.split(" ").take(16)) {
                val q=raw.trimStart('#','@')
                if(q.isEmpty()) continue
                var at=text.indexOf(q,ignoreCase=true)
                while(at>=0) {
                    addStyle(androidx.compose.ui.text.SpanStyle(background=highlight,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold),at,at+q.length)
                    at=text.indexOf(q,at+q.length,ignoreCase=true)
                }
            }
        }
    }
    Text(label, modifier = modifier, color = textColor, style = textStyle,
        maxLines = maxLines, overflow = overflow)
}

data class CropSpec(val zoom: Float = 1f, val centerX: Float = .5f, val centerY: Float = .5f, val rotation: Int = 0)
private data class CropRect(val x: Int, val y: Int, val w: Int, val h: Int)
private fun cropRect(w: Int, h: Int, ratio: Float, spec: CropSpec): CropRect {
    val safeRatio = ratio.coerceIn(.2f, 5f)
    val zoom = spec.zoom.coerceIn(1f, 6f)
    val sw = min(w.toFloat(), h * safeRatio) / zoom
    val sh = sw / safeRatio
    val cw = sw.roundToInt().coerceIn(1, w)
    val ch = sh.roundToInt().coerceIn(1, h)
    val x = (spec.centerX * w - cw / 2f).roundToInt().coerceIn(0, w - cw)
    val y = (spec.centerY * h - ch / 2f).roundToInt().coerceIn(0, h - ch)
    return CropRect(x, y, cw, ch)
}
private fun rotate(source: Bitmap, rotation: Int): Bitmap =
    if (rotation % 360 == 0) source else Bitmap.createBitmap(source, 0, 0, source.width, source.height,
        Matrix().apply { postRotate(rotation.toFloat()) }, true)
fun cropBitmap(source: Bitmap, ratio: Float, spec: CropSpec): Bitmap {
    val rotated = rotate(source, spec.rotation)
    val r = cropRect(rotated.width, rotated.height, ratio, spec)
    val result = Bitmap.createBitmap(rotated, r.x, r.y, r.w, r.h)
    val factor = min(1f, 2048f / max(result.width, result.height))
    return if (factor < 1f) Bitmap.createScaledBitmap(result, (result.width * factor).roundToInt().coerceAtLeast(1), (result.height * factor).roundToInt().coerceAtLeast(1), true) else result
}

@Composable
fun CropEditor(source: Bitmap, ratio: Float, initial: CropSpec, en: Boolean,
    accent: Color, opacity: Float, dialogOpacity: Float, layout: String, cover: Boolean, onCancel: () -> Unit, onApply: (CropSpec) -> Unit) {
    var spec by remember(source, ratio) { mutableStateOf(initial) }
    var preview by remember { mutableStateOf(false) }
    val rotated = remember(source, spec.rotation) { rotate(source, spec.rotation) }
    val image = remember(rotated) { rotated.asImageBitmap() }
    fun t(zh: String, english: String) = if (en) english else zh
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(.95f).heightIn(max = 760.dp), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = dialogOpacity)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t("调整背景构图", "Adjust wallpaper crop"), style = MaterialTheme.typography.titleLarge)
                Text(if (cover) t("顶部封面比例", "Cover ratio") else t("手机全屏比例", "Full-screen ratio"), style = MaterialTheme.typography.bodySmall)
                BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max = 430.dp), contentAlignment = Alignment.Center) {
                    val targetWidth = minOf(maxWidth, 430.dp * ratio)
                    Box(Modifier.width(targetWidth).aspectRatio(ratio).clip(RoundedCornerShape(12.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))) {
                        Canvas(Modifier.fillMaxSize().pointerInput(rotated, ratio) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val current = cropRect(rotated.width, rotated.height, ratio, spec)
                                val nextZoom = (spec.zoom * zoom).coerceIn(1f, 6f)
                                val cx = ((current.x + current.w / 2f) / rotated.width - pan.x / size.width * current.w / rotated.width)
                                val cy = ((current.y + current.h / 2f) / rotated.height - pan.y / size.height * current.h / rotated.height)
                                val candidate = spec.copy(zoom = nextZoom, centerX = cx, centerY = cy)
                                val next = cropRect(rotated.width, rotated.height, ratio, candidate)
                                spec = candidate.copy(centerX = (next.x + next.w / 2f) / rotated.width, centerY = (next.y + next.h / 2f) / rotated.height)
                            }
                        }) {
                            val r = cropRect(rotated.width, rotated.height, ratio, spec)
                            drawImage(image, srcOffset = IntOffset(r.x, r.y), srcSize = IntSize(r.w, r.h),
                                dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)))
                            if (!preview) for (i in 1..2) {
                                drawLine(Color.White.copy(alpha = .65f), Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), 1f)
                                drawLine(Color.White.copy(alpha = .65f), Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), 1f)
                            }
                        }
                        if (preview && !cover) Column(Modifier.fillMaxSize().padding(7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("LinkMind", color = Color.White, style = MaterialTheme.typography.labelMedium.copy(shadow = Shadow(Color.Black, Offset.Zero, 5f)))
                            if (layout == "B") Box(Modifier.fillMaxWidth().weight(.22f).background(accent.copy(alpha = opacity), RoundedCornerShape(8.dp)))
                            Box(Modifier.fillMaxWidth().height(20.dp).background(Color.White.copy(alpha = opacity), RoundedCornerShape(6.dp)))
                            Box(Modifier.fillMaxWidth().height(34.dp).background(Color.White.copy(alpha = opacity), RoundedCornerShape(6.dp)))
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Text(t("双指缩放、拖动选区；也可使用滑块。", "Pinch to zoom and drag, or use the slider."), style = MaterialTheme.typography.bodySmall)
                Slider(spec.zoom, { spec = spec.copy(zoom = it) }, valueRange = 1f..6f)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { spec = CropSpec(rotation = (spec.rotation + 90) % 360) }) { Text(t("旋转", "Rotate")) }
                    TextButton(onClick = { spec = CropSpec() }) { Text(t("重置", "Reset")) }
                    FilterChip(preview, { preview = !preview }, { Text(t("预览", "Preview")) })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onCancel) { Text(t("取消", "Cancel")) }
                    Button(onClick = { onApply(spec) }) { Text(t("应用裁剪", "Apply crop")) }
                }
            }
        }
    }
}

@Composable
fun HelpPage(en:Boolean) {
    fun t(a:String,b:String)=if(en)b else a
    var query by remember {mutableStateOf("")}
    OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text(t("搜索问题或功能","Search topics"))},singleLine=true)
    val chapters=listOf(
        t("快速入门", "Getting started") to t(
            "在首页点添加网址，输入完整 URL 或域名，点分析并添加。LinkMind 读取网页标题、简介等信息，按关键词自动归类。读取失败时可手动填写标题、备注与分类。批量导入可每行输入一个网址，也可选择浏览器导出的 HTML 收藏夹。",
            "Tap Add URL, enter a URL or domain, then Analyze & Add. LinkMind reads the page title and description and matches category keywords. If reading fails, enter details and choose categories manually. Batch import accepts one URL per line; browser bookmark HTML files are also supported."),
        t("分类与星级关键词", "Categories and keyword stars") to t(
            "点管理分类打开独立窗口。填写分类名，选择图标与颜色，添加关键词。左侧三颗星分别代表 1、3、5 分；点击第几颗即可设定权重。网址可同时匹配多个分类。编辑分类名称会同步更新收藏标签；删除分类不会删除网址。",
            "Open Manage categories. Enter a name, choose an icon and color, and add keywords. Tap one, two or three stars for 1, 3 or 5 points. A URL can belong to multiple categories. Renaming categories updates bookmark tags; deleting categories does not delete bookmarks."),
        t("收藏与置顶", "Bookmarks and pinning") to t(
            "通过搜索框与分类标签筛选收藏。长按任意收藏卡片，或点右上角更多菜单，可打开网址、复制网址、编辑分类、置顶或删除。已置顶网址优先显示，图钉标识表示置顶状态，再点取消置顶即可恢复普通排序。删除网址后可通过撤销按钮恢复。",
            "Search and filter using category chips. Long-press a bookmark or open its More menu to open, copy, edit categories, pin or delete. Pinned bookmarks appear first in the current results and display a pin icon. Unpin from the same menu. Undo restores a recently deleted bookmark."),
        t("双布局与卡片样式", "Layouts and card styles") to t(
            "设置 → 外观与布局 → 首页与卡片：A 极简风使用独立悬浮添加按钮；B 科技风显示资源库统计及快捷入口。极简列表、紧凑、标准、详细卡片控制简介和匹配依据显示量。详细模式点匹配依据可展开评分。两种布局共享所有收藏数据。",
            "Settings > Appearance > Home and cards: A uses a minimal design and a separate Add button; B displays statistics and quick actions. Compact, Standard and Detailed change the amount of description and match details. Tap Match details in detailed mode. Both layouts share the same bookmarks."),
        t("主题模式与取色", "Theme and custom colors") to t(
            "设置 → 外观与布局 → 主题与外观，可选跟随系统、浅色、深色，以及八种预设主题。使用 HSV 取色器调整色相、饱和度和明度，也可以直接输入 #RRGGBB。预览色块显示所选颜色。输入方案名称即可保存配色及布局，点方案名称恢复；背景图片独立管理。",
            "Settings > Appearance > Theme & appearance: choose system, light or dark plus eight presets. HSV sliders control hue, saturation and brightness; you can also enter #RRGGBB. The swatch previews the chosen color. Name and save an appearance preset and tap its name to restore; wallpapers are managed separately."),
        t("背景图片与构图", "Wallpaper and composition") to t(
            "外观中先选全屏背景或顶部封面，再选择图片并裁剪。编辑器按对应宽高比显示选区；双指缩放，拖动改变显示位置，也可拖动缩放滑块。旋转按钮每次旋转 90°，重置恢复初始位置。预览查看构图及简化界面，应用后才保存。重新调整构图可使用留存的原始图片，改变背景模式后也可重新裁剪。",
            "Choose Full background or Top cover, then select and crop an image. The crop frame follows the chosen aspect ratio. Pinch or use the zoom slider, drag to reframe, rotate in 90-degree increments, or reset. Preview shows composition with simplified UI; Apply saves it. Reframe reuses the retained image. Recrop after changing background modes."),
        t("透明度与文字可读性", "Opacity and readability") to t(
            "全局组件不透明度影响首页资源库、搜索框、分类框及收藏卡片，0% 只保留独立保护效果，100% 为实色。添加按钮保持清晰的实色，设置页使用同色系实色卡片。弹窗透明度单独控制。自动文字适配使用全图亮度和统一黑白文字，文字保护混入单层卡片颜色，不增加逐条阴影。背景模糊在调整后预先生成静态图片。",
            "Global opacity affects the library panel, search, categories and bookmarks. At 0% only independent protection remains; 100% is a solid panel. The Add button stays opaque and settings use solid panels of the same palette. Dialog opacity is separate. Auto contrast uses overall wallpaper brightness and consistent ink. Text protection blends into a single panel color; wallpaper blur is pre-rendered."),
        t("其他设置", "Other settings") to t(
            "设置可切换中英文、关闭触觉反馈、关闭网站图标自动访问。网站图标只尝试访问该网站域名，加载失败显示默认图标。背景模糊在 Android 12 及以上支持。",
            "Switch Chinese/English, turn haptics off or disable website icons in Settings. Icons are requested from the website origin; failed requests show a fallback icon. Wallpaper blur is pre-rendered as a fixed image."),
        t("备份、恢复与升级", "Backup, restore and upgrades") to t(
            "设置 → 数据与备份 → 导出备份，选择安全的位置保存 JSON。包含网址、分类、关键词、置顶状态、外观和背景图片。导入会合并网址和标签，不删除现有收藏，并应用备份外观。备份可能含私人网址，请勿公开分享。升级前先导出，签名冲突时不要直接卸载旧版。",
            "Settings > Backup & restore > Export backup, then save the JSON somewhere private. It contains URLs, categories, keywords, pins, appearance and wallpaper. Import merges bookmarks and tags without deleting existing bookmarks and applies backed-up appearance. Keep backups private. Export before upgrading; do not uninstall on a signing conflict."),
        t("如何打开、查看或编辑收藏？","Open, inspect or edit a bookmark") to t("极简列表和紧凑模式点按打开，长按后选网站详情或编辑。标准模式点图标或标题打开，点卡片其他区域展开备注。详细模式点匹配依据查看评分。","In minimal and compact modes tap to open and hold for details or editing. In standard mode tap the title to visit and the rest to expand. Detailed cards let you expand match scores."),
        t("如何搜索备注和标签？","How do I search notes and tags?") to t("输入标题片段或备注，可用空格组合不同字段。#开发 搜索标签，@工具 搜索分类。短词优先精确匹配，较长的英文标题允许轻微拼写错误。","Use fragments or combine terms with spaces. #design searches tags and @tools searches collections. Longer English terms tolerate small typos."),
        t("如何批量整理、排序和撤销？","Batch edit, sort and undo") to t("长按网址可加入稍后阅读、编辑或替换链接。分类栏旁的更多菜单支持批量编辑、智能清理、撤销。分类管理可合并分类。排序支持访问频率和最近访问。设置→数据与备份可导出 HTML 书签。","Long-press bookmarks to read later, edit or replace a URL. The collection menu has batch edit, inactivity review and undo. Manage categories to merge, sort by visits or recency, and export HTML from Backups."),
        t("如何添加桌面小组件？","How to add home-screen widgets?") to t("长按手机桌面空白处（或双指捏合），选择小组件或窗口小工具，搜索 LinkMind。选择常用网址 2×2、分类收藏 4×2 或快捷操作 4×1，拖到桌面。在配置页预览组件，选择内容、材质、颜色与透明度，点保存。组件右上角设置可重新配置；快捷操作也可通过支持的桌面重配置入口编辑。不同桌面支持的预览方式和尺寸略有差异。","Long-press an empty home-screen area, find Widgets, then LinkMind. Place Favorites (2×2), Category (4×2), or Actions (4×1). Preview, choose content, material, color and opacity, then Save. Use the gear or launcher reconfigure option when supported. Launcher previews and sizes vary."),
        t("如何切换卡片材质？","How to switch card material?") to t("设置 → 外观与布局 → 主题与外观 → 卡片材质。可选哑光、纸感极简或轻透玻璃；玻璃使用静态渐变和边缘高光，不实时折射或模糊。可通过背景模糊调节整张壁纸的柔和度。","Settings → Appearance → Theme & appearance → Card material. Matte, paper or light glass. Glass uses fixed gradients and edge highlights rather than live refraction or blur. Use wallpaper blur for a softer background."),
        t("为什么网址还没检测？","Why are checks pending?") to t("网址管理 → 自动检测。系统在设备空闲、电量充足且满足所选网络和充电条件时调度，不保证立即运行。仅检查公开 HTTPS，跳过部分敏感链接。只发送 HEAD，不读取正文。三天分别收到 404 或 410 才标记疑似失效。橙点待复查，黄点受限，红点疑似失效。","Link health → Automatic checks. Idle, battery and selected charging and network conditions must be met. Android sets the time. Only public HTTPS pages are eligible. HEAD requests skip page bodies. Three 404 or 410 responses on separate dates trigger a red warning. Amber means retry, yellow means restricted."),
        t("如何找回单词卡片？","Where is the word card?") to t("设置 → 单词时光，开启单词卡片。点击词库名切换级别，点击单词展开短语和例句。清缓存只删除下载的词包。","Open Word moments and enable the card. Tap the deck name to switch, or the word for examples. Clearing cache only removes downloads."),
        t("如何使用系统分享和本地学习？","How to share and use local learning?") to t("浏览器点分享，选 LinkMind。极速模式遇到重复、失败或需要确认的推荐会暂停。搜索支持片段、拼写容错、空格组合、#标签和 @分类。编辑收藏时可添加备注和标签。手动分类将作为本机学习样本，设置里可暂停或清空。备份时可分别选择收藏、外观和进度。每日快照仅保存在应用内，卸载前请导出。","Share a web link to LinkMind. Fast saving pauses for duplicates, failures or uncertain suggestions. Search by fragments, typos, space-separated terms, #tag or @category. Edit a bookmark to add notes and tags. Manual choices train local suggestions. Pause or clear training in Settings. Choose links, theme or progress when exporting. Local snapshots disappear on uninstall."),
    )

    val dock=t("如何使用书签导航？","How to use bookmark navigation?") to t("首页没有选中书签。底部可进入分类管理、星图、稍后阅读和设置；返回首页后书签恢复平齐。设置 → 外观与布局 可关闭书签导航、关闭滚动自动隐藏或启用主题配色。","The home screen has no selected bookmark. Open categories, stars, reading list or settings from the dock. Return to home to align all tabs. Appearance lets you disable the dock, auto-hide or use theme colors.")
    val groups=listOf(
        t("收藏与分类","Bookmarks and categories") to listOf(chapters[0],chapters[9],chapters[2],chapters[10],chapters[1],chapters[11],chapters[16]),
        t("外观与个性化","Appearance and personalization") to listOf(dock,chapters[3],chapters[4],chapters[5],chapters[6],chapters[13],chapters[12]),
        t("数据与其他功能","Data and other functions") to listOf(chapters[8],chapters[14],chapters[15],chapters[7])
    )
    var count=0
    groups.forEach{(title,entries)->
        val shown=entries.filter{(a,b)->query.trim().split(" ").all{(a+" "+b).contains(it,true)}}
        if(shown.isNotEmpty()){
            count+=shown.size
            Text(title,style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=6.dp,start=4.dp))
            shown.forEach{(topic,body)->key(topic,query.isBlank()){Group(topic,false){Text(body)}}}
        }
    }
    if(count==0)Text(t("没有找到，试试更短的关键词。","No results. Try a shorter term."))

}


/** One weakly held, already-decoded wallpaper for warm Activity recreation. */
object WallpaperMemory {
    private var key: String? = null
    private var image: java.lang.ref.WeakReference<ImageBitmap>? = null
    private fun fingerprint(file: java.io.File) = "${file.absolutePath}:${file.lastModified()}:${file.length()}"
    @Synchronized fun get(file: java.io.File): ImageBitmap? =
        if (file.isFile && key == fingerprint(file)) image?.get() else null
    @Synchronized fun put(file: java.io.File, value: ImageBitmap) {
        key = fingerprint(file)
        image = java.lang.ref.WeakReference(value)
    }
    @Synchronized fun clear() { key = null; image = null }
}
