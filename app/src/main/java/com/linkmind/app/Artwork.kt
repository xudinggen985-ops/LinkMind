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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.layout.ContentScale
import android.util.Base64
import java.util.UUID
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

fun assetName(key:String)=UUID.nameUUIDFromBytes(key.toByteArray()).toString()
private fun Context.thumb(key:String)=File(filesDir,"pic-"+assetName(key))
private val revision=mutableIntStateOf(0)
private var existing by mutableStateOf<Set<String>>(emptySet())
fun Context.scanArt(){existing=filesDir.list()?.filter{it.startsWith("pic-")}?.toSet().orEmpty()}
private val pics=android.util.LruCache<String,ImageBitmap>(24)
private fun Context.setPicture(key:String,uri:Uri){
    val bounds=BitmapFactory.Options().apply {inJustDecodeBounds=true}
    contentResolver.openInputStream(uri)!!.use {BitmapFactory.decodeStream(it,null,bounds)}
    val limit=if(key.startsWith("cover:"))480 else 144
    var sample=1
    while(max(bounds.outWidth,bounds.outHeight)/sample>limit*2)sample*=2
    val b=contentResolver.openInputStream(uri)!!.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}!!
    val scale=min(1f,limit.toFloat()/max(b.width,b.height))
    val out=Bitmap.createScaledBitmap(b,max(1,(b.width*scale).toInt()),max(1,(b.height*scale).toInt()),true)
    val tmp=File.createTempFile("icon","tmp",cacheDir)
    tmp.outputStream().use{check(out.compress(Bitmap.CompressFormat.PNG,100,it))}
    check(tmp.renameTo(thumb(key)))
    pics.remove(key)
}
fun Context.movePicture(from:String,to:String){
    val file=thumb(from)
    if(file.exists()){file.renameTo(thumb(to));pics.remove(from);pics.remove(to);scanArt();revision.intValue++}
}
@Composable fun Picture(key:String,modifier:Modifier,empty:@Composable ()->Unit={}){
    val c=LocalContext.current
    val hasPictures=existing
    if(hasPictures.isEmpty() || remember(key){c.thumb(key).name} !in hasPictures){empty();return}
    val bitmap by produceState<ImageBitmap?>(pics.get(key),key,revision.intValue){
        value=pics.get(key)?:withContext(Dispatchers.IO){
            val f=c.thumb(key)
            if(f.exists())BitmapFactory.decodeFile(f.path)?.asImageBitmap()?.also{pics.put(key,it)} else null
        }
    }
    val b=bitmap
    if(b==null)empty()else Image(b,null,modifier,contentScale=ContentScale.Crop)
}
@Composable fun PictureTools(key:String,en:Boolean,cover:Boolean=false){
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)scope.launch {
            val ok=withContext(Dispatchers.IO){runCatching { c.setPicture(key,uri) }.isSuccess}
            c.scanArt();revision.intValue++
            if(!ok)android.widget.Toast.makeText(c,if(en)"Can't read image" else "图片无法读取",0).show()
        }
    }
    Row(verticalAlignment=Alignment.CenterVertically){
        TextButton({picker.launch(arrayOf("image/*"))}){ Text(if(cover){if(en)"Set cover" else "设置封面"}else if(en)"Custom icon" else "自定义图标") }
        Picture(key,Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)))
        TextButton({c.thumb(key).delete();pics.remove(key);c.scanArt();revision.intValue++}){Text(if(en)"Reset" else "重置")}
    }
}
fun Context.packArt(links:List<SavedLink>,groups:List<Category>):JSONObject {
    val known=(links.map{it.url}+groups.map{"cover:"+it.name}).map{assetName(it)}.toSet()
    val art=JSONObject()
    var bytes=0L
    filesDir.listFiles()?.filter {it.name.startsWith("pic-") && it.name.removePrefix("pic-") in known}?.forEach {f->
        bytes+=f.length();require(bytes<20000000)
        art.put(f.name,Base64.encodeToString(f.readBytes(),Base64.NO_WRAP))
    }
    return art
}
fun Context.loadArt(data:JSONObject,links:List<SavedLink>,groups:List<Category>){
    val art=data.optJSONObject("art")?:return
    val keys=links.map{it.url}+groups.map{"cover:"+it.name}
    for(key in keys){
        val dest=thumb(key)
        if(!art.has(dest.name)||dest.exists())continue
        runCatching {
            val bytes=Base64.decode(art.getString(dest.name),Base64.DEFAULT)
            val opt=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,opt)
            require(opt.outWidth in 1..480 && opt.outHeight in 1..480 && opt.outMimeType=="image/png")
            dest.writeBytes(bytes)
        }
    }
    scanArt();revision.intValue++
}
val fetchLimit=Semaphore(3)
private val failed=android.util.LruCache<String,Long>(120)
suspend fun pickIcon(key:String,fetch:(String)->ImageBitmap?):ImageBitmap? =fetchLimit.withPermit {
    if((failed.get(key)?:0)>android.os.SystemClock.elapsedRealtime())return@withPermit null
    val result=fetch(key.replace("/favicon.ico","/apple-touch-icon.png"))?:fetch(key)
    if(result==null)failed.put(key,android.os.SystemClock.elapsedRealtime()+600000)
    result
}

