package com.linkmind.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Color as AColor
import android.appwidget.AppWidgetProviderInfo
import android.os.Build
import android.widget.FrameLayout
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private fun Context.widgetPrefs()=getSharedPreferences("linkmind_widgets",0)
private val providers=listOf(FavoritesWidget::class.java,CategoryWidget::class.java,ActionsWidget::class.java)
class FavoritesWidget:LinkMindWidget()
class CategoryWidget:LinkMindWidget()
class ActionsWidget:LinkMindWidget()
open class LinkMindWidget:AppWidgetProvider() {
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){ids.forEach{renderWidget(context,manager,it)}}
    override fun onAppWidgetOptionsChanged(context:Context,manager:AppWidgetManager,id:Int,newOptions:Bundle){renderWidget(context,manager,id)}
    override fun onDeleted(context:Context,ids:IntArray){
        val prefs=context.widgetPrefs()
        prefs.edit().apply{prefs.all.keys.filter { k->ids.any { k.startsWith("${it}_") } }.forEach { remove(it) }}.apply()
    }
}
internal object WidgetRefresh {
    private val worker=Executors.newSingleThreadScheduledExecutor()
    private var pending:java.util.concurrent.ScheduledFuture<*>?=null
    @Synchronized fun request(context:Context){
        val ctx=context.applicationContext
        pending?.cancel(false)
        pending=worker.schedule({
            runCatching {
                val manager=AppWidgetManager.getInstance(ctx)
                providers.forEach{ cls->manager.getAppWidgetIds(ComponentName(ctx,cls)).forEach{renderWidget(ctx,manager,it)} }
                refreshPickerPreviews(ctx,manager)
            }
        },180,TimeUnit.MILLISECONDS)
    }
}
private fun widgetIntent(ctx:Context,id:Int,slot:Int,clazz:Class<*>,configure:Intent.()->Unit={}):PendingIntent {
    val intent=Intent(ctx,clazz).apply {
        data=Uri.parse("linkmind-widget://widget/$id/$slot")
        configure()
    }
    return PendingIntent.getActivity(ctx,0,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}
private fun openApp(ctx:Context,id:Int,slot:Int,route:String)=widgetIntent(ctx,id,slot,MainActivity::class.java){
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    putExtra("widgetRoute",route)
}
private fun configIntent(ctx:Context,id:Int)=widgetIntent(ctx,id,99,WidgetConfigActivity::class.java){
    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);putExtra("reconfigure",true)
}
private val tiles=intArrayOf(R.id.widget_tile1,R.id.widget_tile2,R.id.widget_tile3,R.id.widget_tile4)
private val badges=intArrayOf(R.id.widget_badge1,R.id.widget_badge2,R.id.widget_badge3,R.id.widget_badge4)
private val labels=intArrayOf(R.id.widget_label1,R.id.widget_label2,R.id.widget_label3,R.id.widget_label4)
private val subtitles=intArrayOf(R.id.widget_sub1,R.id.widget_sub2,R.id.widget_sub3)
private val arrows=intArrayOf(R.id.widget_arrow1,R.id.widget_arrow2,R.id.widget_arrow3)
private val actionIcons=intArrayOf(R.drawable.widget_add,R.drawable.widget_search,R.drawable.widget_later,R.drawable.widget_recent)

private data class WidgetOptions(val theme:String="app",val color:String="#253044",val alpha:Int=100,val material:String="glass",val category:String="全部",val auto:Boolean=true,val selected:List<String> = emptyList())
private fun loadWidgetOptions(ctx:Context,id:Int):WidgetOptions {
    val p=ctx.widgetPrefs()
    return WidgetOptions(p.getString("${id}_theme","app")?:"app",p.getString("${id}_color","#253044")?:"#253044",p.getInt("${id}_alpha",100),p.getString("${id}_material","glass")?:"glass",p.getString("${id}_category","全部")?:"全部",p.getBoolean("${id}_auto",true),p.getString("${id}_selection","").orEmpty().split("\n").filter{it.isNotBlank()})
}
private fun mix(a:Int,b:Int,t:Float):Int=AColor.rgb(
    (AColor.red(a)*(1-t)+AColor.red(b)*t).toInt().coerceIn(0,255),
    (AColor.green(a)*(1-t)+AColor.green(b)*t).toInt().coerceIn(0,255),
    (AColor.blue(a)*(1-t)+AColor.blue(b)*t).toInt().coerceIn(0,255))
private fun withAlpha(color:Int,a:Int)=AColor.argb(a.coerceIn(0,255),AColor.red(color),AColor.green(color),AColor.blue(color))
private data class WidgetPalette(val base:Int,val ink:Int,val muted:Int,val accent:Int,val glass:Boolean,val opacity:Int)
private fun palette(ctx:Context,o:WidgetOptions):WidgetPalette {
    val p=ctx.getSharedPreferences("appearance",0)
    val systemDark=ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val mode=if(o.theme=="app")p.getString("mode","system") else o.theme
    val dark=when(mode){"dark"->true;"light"->false;else->systemDark}
    val base=when(o.theme){
        "custom"->runCatching{AColor.parseColor(o.color)}.getOrDefault(0xff253044.toInt())
        "app"->{val accent=runCatching{AColor.parseColor(p.getString("hex","#4263EB"))}.getOrDefault(0xff4263eb.toInt());mix(if(dark)0xff18212e.toInt() else 0xffedf0f5.toInt(),accent,if(dark).20f else .11f)}
        else->if(dark)0xff202a38.toInt() else 0xffedf2f7.toInt()
    }
    val light=AColor.red(base)*.299+AColor.green(base)*.587+AColor.blue(base)*.114>150
    val ink=if(light)0xff15233b.toInt()else 0xfff4f7fc.toInt()
    return WidgetPalette(base,ink,mix(ink,base,.28f),if(light)0xff345b8d.toInt()else 0xffb3d4ff.toInt(),o.material=="glass",o.alpha.coerceIn(50,100))
}
private fun widgetBackground(w:Int,h:Int,p:WidgetPalette):Bitmap {
    val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(bitmap)
    val alpha=p.opacity*255/100
    val radius=(minOf(w,h)*.18f).coerceAtMost(w*.12f)
    val rect=RectF(1f,1f,w-1f,h-1f)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    if(p.glass){
        paint.shader=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),intArrayOf(withAlpha(mix(p.base,AColor.WHITE,.18f),alpha),withAlpha(p.base,alpha),withAlpha(mix(p.base,0xff101c32.toInt(),.17f),alpha)),floatArrayOf(0f,.49f,1f),Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect,radius,radius,paint)
        paint.shader=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),intArrayOf(0x99ffffff.toInt(),0x10ffffff,0x556f92c8),null,Shader.TileMode.CLAMP)
        paint.strokeWidth=1.5f;paint.style=Paint.Style.STROKE
        canvas.drawRoundRect(rect,radius,radius,paint)
    }else{
        paint.color=withAlpha(p.base,alpha);canvas.drawRoundRect(rect,radius,radius,paint)
    }
    return bitmap
}
private fun widgetType(name:String)=when(name){CategoryWidget::class.java.name->"category";ActionsWidget::class.java.name->"actions";else->"favorites"}
private fun widgetItems(links:List<SavedLink>,type:String,o:WidgetOptions):List<SavedLink> =
    if(type=="category")sortBookmarks(links.filter{o.category=="全部"||o.category in it.categories},"frequent").take(3)
    else if(o.auto)sortBookmarks(links,"frequent").take(4)
    else o.selected.mapNotNull { url->links.find{it.url==url} }.take(4)
private fun tintIcon(ctx:Context,view:RemoteViews,id:Int,resource:Int,color:Int){
    val bmp=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
    ctx.getDrawable(resource)?.mutate()?.apply{setTint(color);setBounds(0,0,64,64);draw(Canvas(bmp))}
    view.setImageViewBitmap(id,bmp)
}
private fun buildWidgetViews(ctx:Context,type:String,o:WidgetOptions,links:List<SavedLink>,en:Boolean,width:Int,height:Int,widgetId:Int?=null):RemoteViews {
    val p=palette(ctx,o)
    fun t(a:String,b:String)=if(en)b else a
    val layout=when(type){"category"->R.layout.widget_category;"actions"->R.layout.widget_actions;else->R.layout.widget_favorites}
    val view=RemoteViews(ctx.packageName,layout)
    view.setImageViewBitmap(R.id.widget_background,widgetBackground(width,height,p))
    if(type!="actions"){
        view.setTextColor(R.id.widget_title,p.ink)
        tintIcon(ctx,view,R.id.widget_config,R.drawable.widget_settings,p.accent)
        if(widgetId!=null){view.setOnClickPendingIntent(R.id.widget_config,configIntent(ctx,widgetId));view.setOnClickPendingIntent(R.id.widget_title,openApp(ctx,widgetId,90,"home"))}
    }
    if(type=="actions"){
        val names=listOf(t("添加","Add"),t("搜索","Search"),t("稍后读","Later"),t("最近访问","Recent"))
        val routes=listOf("add","search","later","recent")
        for(i in 0..3){
            view.setTextViewText(labels[i],names[i]);view.setTextColor(labels[i],p.ink);tintIcon(ctx,view,badges[i],actionIcons[i],p.accent)
            if(widgetId!=null)view.setOnClickPendingIntent(tiles[i],openApp(ctx,widgetId,i,routes[i]))
        }
    }else{
        val picked=widgetItems(links,type,o)
        view.setTextViewText(R.id.widget_title,if(type=="category")localized(o.category,en)else t("常用网址","Favorites"))
        for(i in 0 until (if(type=="category")3 else 4)){
            val link=picked.getOrNull(i)
            view.setTextColor(labels[i],p.ink);view.setTextViewText(labels[i],link?.displayName?:t("选择网址","Choose bookmark"))
            val bitmap=link?.let{cachedWidgetFavicon(ctx,it.url)}
            if(bitmap!=null){
                view.setImageViewBitmap(badges[i],bitmap)
            }else tintIcon(ctx,view,badges[i],if(link==null)R.drawable.widget_add else R.drawable.widget_link,p.accent)
            if(type=="category"){
                view.setTextColor(subtitles[i],p.muted);view.setTextViewText(subtitles[i],link?.url?.hostName()?.removePrefix("www.")?:t("轻触设置","Tap to configure"))
                tintIcon(ctx,view,arrows[i],R.drawable.widget_chevron,p.muted)
            }
            if(widgetId!=null){
                val click=if(link==null)configIntent(ctx,widgetId)else widgetIntent(ctx,widgetId,i,WidgetVisitActivity::class.java){putExtra("url",link.url)}
                view.setOnClickPendingIntent(tiles[i],click)
            }
        }
    }
    return view
}
internal fun renderWidget(ctx:Context,manager:AppWidgetManager,id:Int){
    val info=manager.getAppWidgetInfo(id)?:return
    val type=widgetType(info.provider.className)
    val o=loadWidgetOptions(ctx,id)
    val en=ctx.getSharedPreferences("linkmind",0).getString("language","zh")=="en"
    val links=if(type=="actions")emptyList()else runCatching{loadLinks(ctx)}.getOrDefault(mutableListOf())
    val opts=manager.getAppWidgetOptions(id);val density=ctx.resources.displayMetrics.density
    val width=(opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,if(type=="favorites")150 else 280)*density).toInt().coerceIn(64,640)
    val height=(opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,if(type=="actions")70 else 160)*density).toInt().coerceIn(48,400)
    manager.updateAppWidget(id,buildWidgetViews(ctx,type,o,links,en,width,height,id))
}
private fun sampleLinks()=listOf(
    SavedLink("https://example.org/learn","学习资料","",listOf("学习")),
    SavedLink("https://example.net/docs","参考文档","",listOf("学习")),
    SavedLink("https://example.com","常用网站","",listOf("学习")),
    SavedLink("https://example.edu","阅读收藏","",listOf("学习")))
private var publishedPreviewKey:String?=null
private fun refreshPickerPreviews(ctx:Context,manager:AppWidgetManager){
    if(Build.VERSION.SDK_INT<35)return
    val appearance=ctx.getSharedPreferences("appearance",0)
    val en=ctx.getSharedPreferences("linkmind",0).getString("language","zh")=="en"
    val key=listOf(en,appearance.getString("mode","system"),appearance.getString("hex","#4263EB"),ctx.resources.configuration.uiMode).joinToString("|")
    if(key==publishedPreviewKey)return
    val samples=if(en)sampleLinks().mapIndexed{i,l->l.copy(title=listOf("Study resources","Reference docs","Useful site","Reading list")[i],categories=listOf("Study"))}else sampleLinks()
    var ok=true
    providers.forEach { cls->
        val type=widgetType(cls.name)
        val o=WidgetOptions(category=if(en)"Study" else "学习")
        val view=buildWidgetViews(ctx,type,o,samples,en,if(type=="favorites")280 else 520,if(type=="actions")116 else 260)
        ok=runCatching{manager.setWidgetPreview(ComponentName(ctx,cls),AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,view)}.getOrDefault(false)&&ok
    }
    if(ok)publishedPreviewKey=key
}
class WidgetVisitActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        val url=intent.getStringExtra("url")
        val links=loadLinks(this)
        val target=links.firstOrNull{it.url==url}
        if(target!=null && validBookmarkUrl(target.url)!=null){
            runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(target.url)))}.onSuccess{
                saveLinks(this,links.map{if(it.url==target.url)it.copy(lastVisit=System.currentTimeMillis(),visits=(it.visits.toLong()+1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())else it})
            }
        }
        finish()
    }
}
@OptIn(ExperimentalLayoutApi::class)
class WidgetConfigActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val id=intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID)
        val manager=AppWidgetManager.getInstance(this)
        val info=manager.getAppWidgetInfo(id)
        if(id==AppWidgetManager.INVALID_APPWIDGET_ID||info==null||info.provider.packageName!=packageName){finish();return}
        val type=when(info.provider.className){CategoryWidget::class.java.name->"category";ActionsWidget::class.java.name->"actions";else->"favorites"}
        val prefs=widgetPrefs()
        val en=getSharedPreferences("linkmind",0).getString("language","zh")=="en"
        fun t(a:String,b:String)=if(en)b else a
        val links=loadLinks(this)
        val cats=loadCategories(this)
        setContent{
            MaterialTheme(colorScheme=linkMindScheme(isSystemInDarkTheme(),Color(runCatching{AColor.parseColor(getSharedPreferences("appearance",0).getString("hex","#4263EB"))}.getOrDefault(0xff4263eb.toInt()))),shapes=LinkMindShapes){
                var auto by remember{mutableStateOf(prefs.getBoolean("${id}_auto",true))}
                var selected by remember{mutableStateOf(prefs.getString("${id}_selection","").orEmpty().split("\n").filter{it.isNotBlank()}.take(4))}
                var category by remember{mutableStateOf(prefs.getString("${id}_category","全部")?:"全部")}
                var theme by remember{mutableStateOf(prefs.getString("${id}_theme","app")?:"app")}
                var color by remember{mutableStateOf(prefs.getString("${id}_color","#253044")?:"#253044")}
                var material by remember{mutableStateOf(prefs.getString("${id}_material","glass")?:"glass")}
                var alpha by remember{mutableIntStateOf(prefs.getInt("${id}_alpha",100))}
                var search by remember{mutableStateOf("")}
                val filtered=remember(search){searchLinks(links,search,"全部")}
                Surface(Modifier.fillMaxSize()){
                    Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)){
                        Text(t("设置桌面小组件","Configure widget"),style=MaterialTheme.typography.headlineSmall)
                        Text(t("实时预览","Live preview"),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        val options=WidgetOptions(theme,color,alpha,material,category,auto,selected)
                        val previewDensity=LocalDensity.current
                        Box(Modifier.fillMaxWidth().padding(vertical=10.dp).clip(RoundedCornerShape(18.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xff354960),Color(0xffbdcad7),Color(0xff7485a5)))).padding(12.dp),contentAlignment=Alignment.Center){
                            val previewWidth=if(type=="favorites")160.dp else 302.dp
                            val previewHeight=if(type=="actions")64.dp else 148.dp
                            val pxW=with(previewDensity){previewWidth.roundToPx()}.coerceIn(64,640)
                            val pxH=with(previewDensity){previewHeight.roundToPx()}.coerceIn(48,400)
                            val views=remember(options,links,pxW,pxH){buildWidgetViews(this@WidgetConfigActivity,type,options,links,en,pxW,pxH)}
                            AndroidView(factory={FrameLayout(it)},modifier=Modifier.widthIn(max=previewWidth).fillMaxWidth().height(previewHeight),update={frame->
                                runCatching{
                                    if(frame.childCount==0){frame.addView(views.apply(frame.context,frame),FrameLayout.LayoutParams(-1,-1))}
                                    else views.reapply(frame.context,frame.getChildAt(0))
                                }.onFailure{frame.removeAllViews();runCatching{frame.addView(views.apply(frame.context,frame),FrameLayout.LayoutParams(-1,-1))}}
                            })
                        }
                        HorizontalDivider()
                        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(vertical=10.dp)){
                            item{
                                Text(t("主题","Theme"),style=MaterialTheme.typography.titleMedium)
                                FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                    listOf("app" to t("应用","App"),"system" to t("系统","System"),"light" to t("浅色","Light"),"dark" to t("深色","Dark"),"custom" to t("自定义","Custom")).forEach{(key,label)->FilterChip(theme==key,{theme=key},{Text(label)})}
                                }
                                if(theme=="custom"){
                                    Text(t("背景配色","Background color"),style=MaterialTheme.typography.labelLarge)
                                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        listOf("#253044","#19232D","#E4EAF2","#D8C8B8","#647D9F","#3D685D","#624C76","#C58E89").forEach{shade->
                                            FilterChip(color.equals(shade,true),{color=shade},{
                                                Box(Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(Color(AColor.parseColor(shade))))
                                            })
                                        }
                                    }
                                    HsvPicker(color,{color=it},en)
                                    OutlinedTextField(color,{color=it},Modifier.fillMaxWidth(),label={Text(t("十六进制颜色","Hex color"))},singleLine=true,isError=!Regex("#[0-9a-fA-F]{6}").matches(color))
                                }
                                Text(t("卡片材质","Material"),style=MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    FilterChip(material=="glass",{material="glass"},{Text(t("轻透玻璃","Light glass"))})
                                    FilterChip(material=="matte",{material="matte"},{Text(t("经典哑光","Matte"))})
                                }
                                Text(t("不透明度","Opacity")+" $alpha%")
                                Slider(alpha.toFloat(),{alpha=it.toInt()},valueRange=50f..100f)
                            }
                            if(type=="category")item{
                                Text(t("绑定分类","Choose category"),style=MaterialTheme.typography.titleMedium)
                                FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                    (listOf("全部")+cats.map{it.name}+listOf("未分类")).distinct().forEach{c->FilterChip(category==c,{category=c},{Text(localized(c,en))})}
                                }
                            }
                            if(type=="favorites"){
                                item{
                                    Row(verticalAlignment=Alignment.CenterVertically){Text(t("自动显示常用网址","Automatic frequent bookmarks"),Modifier.weight(1f));Switch(auto,{auto=it})}
                                    if(!auto){
                                        Text(t("手动选择最多四个网址","Choose up to four bookmarks")+" · ${selected.size}/4")
                                        OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),singleLine=true,label={Text(t("搜索网址","Search bookmarks"))})
                                    }
                                }
                                if(!auto)items(filtered,key={it.url}){l->Row(verticalAlignment=Alignment.CenterVertically){
                                    Checkbox(l.url in selected,{v->selected=if(v)selected+l.url else selected-l.url},enabled=l.url in selected||selected.size<4)
                                    Text(l.displayName,maxLines=1,overflow=TextOverflow.Ellipsis)
                                }}
                            }
                        }
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){
                            TextButton({finish()}){Text(t("取消","Cancel"))}
                            Button(onClick={
                                prefs.edit().putBoolean("${id}_auto",auto).putString("${id}_selection",selected.joinToString("\n")).putString("${id}_category",category).putString("${id}_theme",theme).putString("${id}_color",color).putString("${id}_material",material).putInt("${id}_alpha",alpha).apply()
                                renderWidget(this@WidgetConfigActivity,manager,id)
                                WidgetRefresh.request(this@WidgetConfigActivity)
                                setResult(RESULT_OK,Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));finish()
                            },enabled=theme!="custom"||Regex("#[0-9a-fA-F]{6}").matches(color)){Text(t("保存","Save"))}
                        }
                    }
                }
            }
        }
    }
}
