package com.linkmind.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import org.json.*
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

@Composable fun Dial(title:String,v:Float,lo:Float=0f,hi:Float=1f,change:(Float)->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically){
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
        Text(if(hi==1f)"${(v*100).roundToInt()}%" else if(hi==2f)"${(v*10).roundToInt()/10f}×" else "${v.roundToInt()} dp",style=MaterialTheme.typography.labelMedium)
    }
    Slider(v,change,valueRange=lo..hi)
}
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Choices(names:List<String>,choice:Int,pick:(Int)->Unit){
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        names.forEachIndexed { i,name -> FilterChip(choice==i,{pick(i)},{Text(name)}) }
    }
}

@Composable fun Studio(en:Boolean,g:Glass,set:(Glass)->Unit,opacity:Float,alpha:(Float)->Unit,
                       theme:()->JSONObject,apply:(JSONObject)->Unit) {
    fun t(a:String,b:String)=if(en)b else a
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var note by remember {mutableStateOf("")}
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){ uri ->
        if(uri!=null)scope.launch {
            val raw=theme()
            val json=JSONObject().apply {
                listOf("glass","hex","opacity","mode","layout","density","blur","scrim").forEach{put(it,raw.opt(it))}
                put("format","LinkMindTheme")
            }.toString()
            note=if(withContext(Dispatchers.IO){runCatching{ctx.contentResolver.openOutputStream(uri,"wt")!!.use { it.write(json.toByteArray()) }}.isSuccess})
                t("主题已导出，不含壁纸与网址","Exported without wallpaper or links") else t("导出失败","Export failed")
        }
    }
    val open=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){ uri ->
        if(uri!=null)scope.launch {
            val parsed=withContext(Dispatchers.IO){runCatching {
                val b=ByteArray(65537)
                var n=0
                ctx.contentResolver.openInputStream(uri)!!.use { s ->
                    while(n<b.size){val k=s.read(b,n,b.size-n);if(k<=0)break;n+=k}
                }
                require(n<65537)
                JSONObject(String(b,0,n,Charsets.UTF_8)).also { require(it.optString("format")=="LinkMindTheme" && it.has("glass")) }
            }.getOrNull()}
            if(parsed!=null){apply(parsed);note=t("已应用主题","Theme applied")}else note=t("无效的主题文件","Invalid theme file")
        }
    }
    Group(t("流光 · 材质","Liquid · Material"),true) {
        Choices(if(en)listOf("Liquid","Mist","Canvas","Classic")else listOf("液态","薄雾","画布","经典"),g.kind) {
            set(g.preset(it));alpha(listOf(.24f,.48f,.32f,.95f)[it])
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Color(0xff5868b9),Color(0xffcc828d),Color(0xff263660)))).padding(14.dp)){
            ImmersiveRegion(Modifier.fillMaxWidth(),MaterialTheme.colorScheme.surface.copy(alpha=opacity.coerceAtLeast(.18f)),18){
                Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    CatMark(42)
                    Column {ImmersiveText("LinkMind",style=MaterialTheme.typography.titleMedium)
                        ImmersiveText(t("实时预览","Live preview"),style=MaterialTheme.typography.bodySmall)}
                }
            }
        }
        Dial(t("透明度","Transparency"),1-opacity){alpha(1-it)}
        if(g.kind!=3) {
            Dial(t("磨砂","Frost"),g.frost){set(g.copy(frost=it))}
            Dial(t("折射","Refraction"),g.bend){set(g.copy(bend=it))}
            Dial(t("边缘高光","Rim"),g.rim){set(g.copy(rim=it))}
            Dial(t("壁纸色彩融合","Wallpaper tint"),g.blend){set(g.copy(blend=it))}
            FlowSwitch(t("触摸光泽","Touch highlights"),g.shine){set(g.copy(shine=it))}
            FlowSwitch(t("纸张颗粒","Paper grain"),g.paper){set(g.copy(paper=it))}
            TextButton({set(g.preset(g.kind))}){ Text(t("重置材质","Reset material")) }
        }
    }
    Group(t("圆角、间距与布局","Shape & spacing")){
        Dial(t("卡片圆角","Corner radius"),g.radius,6f,32f){set(g.copy(radius=it))}
        Dial(t("列表间距","Card spacing"),g.gap,4f,20f){set(g.copy(gap=it))}
        FlowSwitch(t("滚动收起标题和搜索","Collapse header on scroll"),g.dynamic){set(g.copy(dynamic=it))}
        FlowSwitch(t("精简过长的网站标题","Shorten long titles"),g.concise){set(g.copy(concise=it))}
        Text(t("添加按钮","Add button"))
        Choices(if(en)listOf("Auto","Full","Icon")else listOf("自动收缩","完整","仅图标"),g.fab){set(g.copy(fab=it))}
    }
    Group(t("主题分享","Share a theme")){
        Text(t("仅导出当前样式和交互偏好，不包含网址、图片和其他方案。","Only the current style and interaction preferences. No links, images or other presets."))
        OutlinedButton({save.launch("LinkMind-theme.json")}){Text(t("导出当前主题","Export theme"))}
        TextButton({open.launch(arrayOf("application/json","text/plain"))}){Text(t("导入并应用主题","Import and apply"))}
        if(note.isNotBlank())Text(note)
    }
}
@Composable fun MotionPanel(en:Boolean,g:Glass,set:(Glass)->Unit){
    fun t(a:String,b:String)=if(en)b else a
    Group(t("性能与动效","Performance & motion"),true){
        Choices(if(en)listOf("Auto","Full","Balanced","Lite")else listOf("自动","完整","均衡","轻量"),g.quality){set(g.copy(quality=it))}
        Text(t("自动优先流畅度。完整开启逐卡折射与触摸光泽，均衡共用背景磨砂，轻量跳过磨砂与颗粒。","Full enables per-card refraction and glints. Balanced shares the frost layer. Lite skips frost and grain."),style=MaterialTheme.typography.bodySmall)
        FlowSwitch(t("减少动态效果","Reduce motion"),g.speed==0f){set(g.copy(speed=if(it)0f else 1f))}
        if(g.speed>0){
            Dial(t("过渡速度","Transition speed"),g.speed,.5f,2f){set(g.copy(speed=it))}
            Dial(t("回弹","Bounce"),g.bounce){set(g.copy(bounce=it))}
        }
        FlowSwitch(t("黑猫互动","Cat reactions"),g.cat){set(g.copy(cat=it))}
    }
    Group(t("卡片手势","Card gestures")){
        FlowSwitch(t("启用左右滑动","Enable horizontal swipes"),g.swipe){set(g.copy(swipe=it))}
        if(g.swipe){
            val options=if(en)listOf("Edit","Pin","Details","Off") else listOf("编辑","置顶","详情","关闭")
            Text(t("左滑","Swipe left"));Choices(options,g.left){set(g.copy(left=it))}
            Text(t("右滑","Swipe right"));Choices(options,g.right){set(g.copy(right=it))}
        }
    }
}

