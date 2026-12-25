package com.linkmind.app

import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.content.pm.*
import android.graphics.drawable.Icon
import android.net.Uri
import android.widget.RemoteViews
import android.widget.Toast
import kotlinx.coroutines.*

private fun SavedLink.openWeb():Intent {
    require(url.startsWith("https://",true) || url.startsWith("http://",true))
    return Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
}
fun Context.pinLink(l:SavedLink,en:Boolean) {
    val ok=runCatching {
        val sm=getSystemService(ShortcutManager::class.java)!!
        sm.isRequestPinShortcutSupported && sm.requestPinShortcut(ShortcutInfo.Builder(this,assetName(l.url))
            .setShortLabel(l.title.take(36).ifBlank{"LinkMind"}).setIcon(Icon.createWithResource(this,R.mipmap.ic_launcher))
            .setIntent(l.openWeb()).build(),null)
    }.getOrDefault(false)
    if(!ok)Toast.makeText(this,if(en)"Launcher does not support pinning" else "当前桌面不支持快捷方式",Toast.LENGTH_SHORT).show()
}
private val widgetScope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
class PinWidget:AppWidgetProvider(){
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){
        val pending=goAsync()
        widgetScope.launch {
            try {paint(context,manager,ids,loadLinks(context))}
            finally {pending?.finish()}
        }
    }
    companion object {
        fun refresh(context:Context,links:List<SavedLink>){
            val c=context.applicationContext
            widgetScope.launch{
                val m=AppWidgetManager.getInstance(c)
                val ids=m.getAppWidgetIds(ComponentName(c,PinWidget::class.java))
                if(ids.isNotEmpty())paint(c,m,ids,links)
            }
        }
        private fun paint(c:Context,m:AppWidgetManager,ids:IntArray,links:List<SavedLink>){
            val v=RemoteViews(c.packageName,R.layout.widget)
            val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.wtitle,open)
            val pins=links.asSequence().filter {it.pinned && (it.url.startsWith("https://")||it.url.startsWith("http://"))}.take(3).toList()
            listOf(R.id.w1,R.id.w2,R.id.w3).forEachIndexed {i,id->
                val l=pins.getOrNull(i)
                val empty=if(c.getSharedPreferences("linkmind",0).getString("language","zh")=="en")"Pin links in LinkMind" else "在应用中置顶网址"
                v.setTextViewText(id,l?.title?.take(90)?:if(i==0)empty else "")
                v.setOnClickPendingIntent(id,if(l==null)open else PendingIntent.getActivity(c,i+1,l.openWeb(),PendingIntent.FLAG_IMMUTABLE))
            }
            m.updateAppWidget(ids,v)
        }
    }
}
