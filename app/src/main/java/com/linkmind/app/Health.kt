package com.linkmind.app

import android.app.job.*
import android.content.*
import android.util.JsonReader
import java.io.StringReader
import java.net.*
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import okhttp3.*

const val DAY_MS=86400000L
private const val JOB_ID=1901
private val batchLock = Mutex()
enum class SiteState(val zh:String,val en:String) {
    UNKNOWN("尚未检测","Not checked"),OK("正常响应","Responding"),REDIRECT("网址跳转","Redirect"),
    LIMITED("访问受限","Restricted"),RETRY("待复查","Review pending"),MISSING("疑似失效","Possibly gone"),
    SKIP("已跳过","Skipped"),UNSUPPORTED("不支持检测","Unsupported")
}
data class Check(val state:SiteState=SiteState.UNKNOWN,val time:Long=0,val count:Int=0,val day:Long=0,val code:Int=0) {
    fun encode()="${state.name},$time,$count,$day,$code"
    fun due(now:Long,days:Int)=time==0L || now<time || now-time>=DAY_MS*(if(state==SiteState.RETRY)1 else days)
    fun label(en:Boolean)=(if(en)state.en else state.zh)+(if(code>0)" · $code" else "")+
        (if(time>0)" · "+java.text.DateFormat.getDateInstance().format(java.util.Date(time)) else "")
    fun result(http:Int,now:Long,today:Long):Check {
        val misses=if(http==404 || http==410) (count+if(count==0 || today>day)1 else 0).coerceAtMost(3) else 0
        val next=when(http) {
            -1->SiteState.SKIP
            in 200..299->SiteState.OK
            in 300..399->SiteState.REDIRECT
            401,403,407,429,451->SiteState.LIMITED
            405,501->SiteState.UNSUPPORTED
            404,410->if(misses>=3)SiteState.MISSING else SiteState.RETRY
            else->SiteState.RETRY
        }
        return Check(next,now,misses,if(misses>0)maxOf(day,today) else 0,http)
    }
}
fun decodeCheck(data:String?):Check=runCatching {
    val a=data!!.split(',')
    Check(SiteState.valueOf(a[0]),a[1].toLong(),a[2].toInt(),a[3].toLong(),a[4].toInt())
}.getOrDefault(Check())

// Avoid background visits to credential links, account actions, local hosts and nonstandard ports.
private val sensitive=Regex("(?i)(logout|log-out|signout|unsubscribe|delete|remove|confirm|reset|verify|activate|token|password|secret|oauth|magic.link|session|signature|api.key|[?&](code|key|auth|sig|access|ticket)=)")
fun allowedCheck(url:String):Boolean=runCatching {
    val u=URI(url)
    val host=u.host.lowercase()
    u.scheme.equals("https",true) && u.port in listOf(-1,443) && u.userInfo==null &&
        '.' in host && ':' !in host && !host.last().isDigit() && !host.endsWith(".local") &&
        !host.endsWith(".internal") && !sensitive.containsMatchIn(u.path+"?"+u.query.orEmpty())
}.getOrDefault(false)
fun publicAddress(a:InetAddress):Boolean {
    if(a.isSiteLocalAddress || a.isLinkLocalAddress || a.isLoopbackAddress || a.isAnyLocalAddress || a.isMulticastAddress)return false
    val bytes=a.address
    val x=bytes[0].toInt() and 255
    val y=bytes[1].toInt() and 255
    return if(bytes.size==4) x in 1..223 && !(x==100 && y in 64..127) && !(x==198 && y in 18..19)
        else x in 32..63 && !(x==32 && y==2)
}
fun Context.healthPrefs()=getSharedPreferences("siteChecks",0)
fun scheduleHealth(ctx:Context,replace:Boolean=false):Boolean=runCatching {
    val manager=ctx.getSystemService(JobScheduler::class.java)!!
    val prefs=ctx.flowPrefs()
    if(!prefs.getBoolean("check",true)){manager.cancel(JOB_ID);return true}
    if(!replace && manager.getPendingJob(JOB_ID)!=null)return true
    val info=JobInfo.Builder(JOB_ID,ComponentName(ctx,HealthService::class.java))
        .setPeriodic(12*3600000L).setPersisted(true).setRequiresDeviceIdle(true)
        .setRequiresBatteryNotLow(true).setRequiresCharging(prefs.getBoolean("charge",true))
        .setRequiredNetworkType(if(prefs.getBoolean("unmetered",true))JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
        .build()
    manager.schedule(info)==JobScheduler.RESULT_SUCCESS
}.getOrDefault(false)

class HealthService:JobService(){
    private var task:Job?=null
    @Volatile private var request:Call?=null
    override fun onStartJob(params:JobParameters):Boolean {
        task=CoroutineScope(Dispatchers.Main).launch {
            try { withContext(Dispatchers.IO){ batchLock.withLock { runBatch() } } }
            catch(e:CancellationException){throw e}
            catch(_:Exception){ /* Leave saved data untouched on an unreadable list. */ }
            if(isActive)jobFinished(params,false)
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean {
        task?.cancel();request?.cancel();return false
    }
    override fun onDestroy(){task?.cancel();request?.cancel();super.onDestroy()}
    private suspend fun runBatch(){
        val settings=flowPrefs()
        if(!settings.getBoolean("check",true))return
        val cache=healthPrefs()
        val now=System.currentTimeMillis()
        val interval=settings.getInt("interval",7)
        val all=linkedSetOf<String>()
        val raw=getSharedPreferences("linkmind",0).getString("links","[]")?:"[]"
        JsonReader(StringReader(raw)).use { reader->
            reader.beginArray()
            while(reader.hasNext()){
                currentCoroutineContext().ensureActive()
                reader.beginObject()
                while(reader.hasNext()){
                    if(reader.nextName()=="url")all.add(reader.nextString()) else reader.skipValue()
                }
                reader.endObject()
            }
            reader.endArray()
        }
        val editor=cache.edit()
        cache.all.keys.filterNot { it in all }.forEach {editor.remove(it)}
        val due=all.mapNotNull { url->
            val old=decodeCheck(cache.getString(url,null))
            if(old.due(now,interval))url to old else null
        }.sortedBy { it.second.time }.take(50)
        val client=healthClient()
        val limited=mutableSetOf<String>()
        try {
            for((url,old) in due){
                currentCoroutineContext().ensureActive()
                if(!settings.getBoolean("check",true))break
                if(url.hostName() in limited)continue
                val code=if(!allowedCheck(url)) -1 else try {
                    val call=client.newCall(Request.Builder().url(url).head().build())
                    request=call
                    currentCoroutineContext().ensureActive()
                    call.execute().use { it.code }
                } catch(e:CancellationException){throw e}
                  catch(_:Exception){0} finally {request=null}
                currentCoroutineContext().ensureActive()
                if(code==429)limited.add(url.hostName())
                editor.putString(url,old.result(code,System.currentTimeMillis(),LocalDate.now().toEpochDay()).encode())
                delay(300)
            }
        } finally {editor.apply();client.connectionPool.evictAll()}
    }
}


private fun healthClient() = OkHttpClient.Builder().proxy(Proxy.NO_PROXY).followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false).callTimeout(6,TimeUnit.SECONDS)
            .dns(object:Dns{
                override fun lookup(hostname:String):List<InetAddress> {
                    val ips=Dns.SYSTEM.lookup(hostname).filter(::publicAddress)
                    if(ips.isEmpty()) throw UnknownHostException()
                    return ips
                }
            }).build()
    
/** A small foreground batch, with the same URL and DNS safeguards as scheduled checks. */
suspend fun runForegroundChecks(context:Context, urls:List<String>, includePending:Boolean = false) = withContext(Dispatchers.IO) {
    val settings=context.flowPrefs()
    if (!settings.getBoolean("check",true) || !settings.getBoolean("foregroundCheck",true)) return@withContext
    val connectivity=context.getSystemService(ConnectivityManager::class.java) ?: return@withContext
    fun networkAllowed():Boolean {
        val caps=connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
            (!settings.getBoolean("unmetered",true) || caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
    }
    if(!networkAllowed()) return@withContext
    batchLock.withLock {
        val cache=context.healthPrefs()
        val now=System.currentTimeMillis()
        val due=urls.distinct().mapNotNull { url ->
            val previous=decodeCheck(cache.getString(url,null))
            if(previous.due(now,settings.getInt("interval",7)) || (includePending && previous.state in setOf(SiteState.RETRY,SiteState.LIMITED,SiteState.UNSUPPORTED))) url to previous else null
        }.sortedBy { it.second.time }.take(20)
        val client=healthClient()
        val limited=mutableSetOf<String>()
        try {
            for((url,previous) in due) {
                currentCoroutineContext().ensureActive()
                if(!settings.getBoolean("check",true) || !settings.getBoolean("foregroundCheck",true) || !networkAllowed()) break
                if(url.hostName() in limited) continue
                val http=if(!allowedCheck(url)) -1 else try {
                    client.newCall(Request.Builder().url(url).head().build()).execute().use { it.code }
                } catch(e:CancellationException) { throw e } catch(_:Exception) { 0 }
                currentCoroutineContext().ensureActive()
                if(http==429) limited.add(url.hostName())
                cache.edit().putString(url,previous.result(http,System.currentTimeMillis(),LocalDate.now().toEpochDay()).encode()).apply()
                delay(350)
            }
        } finally { client.connectionPool.evictAll() }
    }
}
