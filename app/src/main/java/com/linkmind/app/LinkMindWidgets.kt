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
internal fun renderWidget(ctx:Context,manager:AppWidgetManager,id:Int){
    val info=manager.getAppWidgetInfo(id)?:return
    val type=when(info.provider.className){CategoryWidget::class.java.name->"category";ActionsWidget::class.java.name->"actions";else->"favorites"}
    val prefs=ctx.widgetPrefs()
    val en=ctx.getSharedPreferences("linkmind",0).getString("language","zh")=="en"
    fun t(a:String,b:String)=if(en)b else a
    val appearance=ctx.getSharedPreferences("appearance",0)
    val theme=prefs.getString("${id}_theme","app")?:"app"
    val systemDark=ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val mode=if(theme=="app")appearance.getString("mode","system") else theme
    val dark=when(mode){"dark"->true;"light"->false;else->systemDark}
    val defaultColor=if(dark)0xff252a27.toInt() else 0xffe8eae4.toInt()
    val bg=if(theme=="custom")runCatching{android.graphics.Color.parseColor(prefs.getString("${id}_color","#E8EAE4"))}.getOrDefault(defaultColor)else defaultColor
    val ink=if(android.graphics.Color.red(bg)*.299+android.graphics.Color.green(bg)*.587+android.graphics.Color.blue(bg)*.114>145)0xff1b201d.toInt()else 0xfff1f4ef.toInt()
    val opacityPercent=prefs.getInt("${id}_alpha",100).coerceIn(65,100)
    val opts=manager.getAppWidgetOptions(id)
    val density=ctx.resources.displayMetrics.density
    val width=(opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,if(type=="favorites")150 else 280)*density).toInt().coerceIn(64,800)
    val height=(opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,if(type=="actions")70 else 160)*density).toInt().coerceIn(48,600)
    val bmp=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=bg;this.alpha=(opacityPercent*255/100)}
    Canvas(bmp).drawRoundRect(RectF(0f,0f,width.toFloat(),height.toFloat()),20*density,20*density,paint)
    val layout=when(type){"category"->R.layout.widget_category;"actions"->R.layout.widget_actions;else->R.layout.widget_favorites}
    val view=RemoteViews(ctx.packageName,layout)
    view.setImageViewBitmap(R.id.widget_background,bmp)
    if(type!="actions"){
        view.setTextColor(R.id.widget_title,ink);view.setTextColor(R.id.widget_config,ink)
        view.setOnClickPendingIntent(R.id.widget_config,configIntent(ctx,id))
        view.setOnClickPendingIntent(R.id.widget_title,openApp(ctx,id,90,"home"))
    }
    if(type=="actions"){
        val names=listOf(t("添加网址","Add"),t("搜索","Search"),t("稍后阅读","Read later"),t("最近访问","Recent"))
        val icons=listOf("+","⌕","◷","↗")
        val routes=listOf("add","search","later","recent")
        for(i in 0..3){view.setTextViewText(labels[i],names[i]);view.setTextViewText(badges[i],icons[i]);view.setTextColor(labels[i],ink);view.setTextColor(badges[i],ink);view.setOnClickPendingIntent(tiles[i],openApp(ctx,id,i,routes[i]))}
    }else{
        val links=runCatching{loadLinks(ctx)}.getOrDefault(mutableListOf())
        val category=prefs.getString("${id}_category","全部")?:"全部"
        val manual=prefs.getString("${id}_selection","").orEmpty().split("\n").filter{it.isNotBlank()}
        val auto=prefs.getBoolean("${id}_auto",true)
        val picked=if(type=="category"){
            sortBookmarks(links.filter{category=="全部"||category in it.categories},"frequent").take(3)
        }else if(auto)sortBookmarks(links,"frequent").take(4)else manual.mapNotNull{url->links.find{it.url==url}}.take(4)
        view.setTextViewText(R.id.widget_title,if(type=="category")localized(category,en)else "LinkMind")
        for(i in 0 until (if(type=="category")3 else 4)){
            val link=picked.getOrNull(i)
            view.setTextColor(labels[i],ink);view.setTextColor(badges[i],ink)
            view.setTextViewText(labels[i],link?.displayName?:t("选择网址","Choose"))
            view.setTextViewText(badges[i],link?.displayName?.take(1)?.uppercase()?: "+")
            val click=if(link==null)configIntent(ctx,id)else widgetIntent(ctx,id,i,WidgetVisitActivity::class.java){putExtra("url",link.url)}
            view.setOnClickPendingIntent(tiles[i],click)
        }
    }
    manager.updateAppWidget(id,view)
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
            MaterialTheme(colorScheme=if(isSystemInDarkTheme())darkColorScheme()else lightColorScheme()){
                var auto by remember{mutableStateOf(prefs.getBoolean("${id}_auto",true))}
                var selected by remember{mutableStateOf(prefs.getString("${id}_selection","").orEmpty().split("\n").filter{it.isNotBlank()}.take(4))}
                var category by remember{mutableStateOf(prefs.getString("${id}_category","全部")?:"全部")}
                var theme by remember{mutableStateOf(prefs.getString("${id}_theme","app")?:"app")}
                var color by remember{mutableStateOf(prefs.getString("${id}_color","#E8EAE4")?:"#E8EAE4")}
                var alpha by remember{mutableIntStateOf(prefs.getInt("${id}_alpha",100))}
                var search by remember{mutableStateOf("")}
                val filtered=remember(search){searchLinks(links,search,"全部")}
                Surface(Modifier.fillMaxSize()){
                    Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)){
                        Text(t("设置桌面小组件","Configure widget"),style=MaterialTheme.typography.headlineSmall)
                        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
                            item{
                                Text(t("主题","Theme"),style=MaterialTheme.typography.titleMedium)
                                FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                    listOf("app" to t("应用","App"),"system" to t("系统","System"),"light" to t("浅色","Light"),"dark" to t("深色","Dark"),"custom" to t("自定义","Custom")).forEach{(key,label)->FilterChip(theme==key,{theme=key},{Text(label)})}
                                }
                                if(theme=="custom")OutlinedTextField(color,{color=it},label={Text(t("背景颜色（#RRGGBB）","Background (#RRGGBB)"))},singleLine=true)
                                Text(t("不透明度","Opacity")+" $alpha%")
                                Slider(alpha.toFloat(),{alpha=it.toInt()},valueRange=65f..100f)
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
                                prefs.edit().putBoolean("${id}_auto",auto).putString("${id}_selection",selected.joinToString("\n")).putString("${id}_category",category).putString("${id}_theme",theme).putString("${id}_color",color).putInt("${id}_alpha",alpha).apply()
                                renderWidget(this@WidgetConfigActivity,manager,id)
                                setResult(RESULT_OK,Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));finish()
                            },enabled=theme!="custom"||Regex("#[0-9a-fA-F]{6}").matches(color)){Text(t("保存","Save"))}
                        }
                    }
                }
            }
        }
    }
}
