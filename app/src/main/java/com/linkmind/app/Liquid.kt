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
import androidx.compose.ui.draw.blur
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

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Context
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.painterResource

// Only the short-lived preview is retained on disk. Never modify the user's source image.
fun File.previewFile(context:Context) = File(context.cacheDir,"wall-${lastModified()}-${length()}.jpg")
fun File.cachePreview(context:Context, bitmap:Bitmap) = runCatching {
    val file=previewFile(context)
    val ratio=min(1f,420f/max(bitmap.width,bitmap.height))
    val small=Bitmap.createScaledBitmap(bitmap,max(1,(bitmap.width*ratio).toInt()),max(1,(bitmap.height*ratio).toInt()),true)
    val temp=File.createTempFile("wall-",".tmp",context.cacheDir)
    temp.outputStream().use { check(small.compress(Bitmap.CompressFormat.JPEG,86,it)) }
    temp.renameTo(file)
    context.cacheDir.listFiles()?.filter { it.name.startsWith("wall-") && it.extension=="jpg" && it!=file }?.forEach { it.delete() }
}
fun readPreview(c:Context): ImageBitmap? = runCatching {
    val f=File(c.filesDir,"background.jpg")
    if(!f.exists()) return null
    val cache=f.previewFile(c)
    (BitmapFactory.decodeFile(cache.path) ?: BitmapFactory.decodeFile(f.path,BitmapFactory.Options().apply { inSampleSize=4 }))?.asImageBitmap()
}.getOrNull()

data class Glass(val kind:Int=0,val frost:Float=.25f,val bend:Float=.8f,val rim:Float=.85f,
    val blend:Float=.2f,val radius:Float=20f,val gap:Float=10f,val speed:Float=1f,val bounce:Float=.7f,
    val quality:Int=0,val swipe:Boolean=true,val cat:Boolean=true,val fab:Int=0,val dynamic:Boolean=true,
    val shine:Boolean=true,val concise:Boolean=true,val dot:Float=10f,val leftDot:Boolean=false,
    val paper:Boolean=false,val left:Int=0,val right:Int=1) {
    fun json()=JSONObject().put("kind",kind).put("frost",frost).put("bend",bend).put("rim",rim)
        .put("blend",blend).put("radius",radius).put("gap",gap).put("speed",speed).put("bounce",bounce)
        .put("quality",quality).put("swipe",swipe).put("cat",cat).put("fab",fab).put("dynamic",dynamic)
        .put("shine",shine).put("concise",concise).put("dot",dot).put("leftDot",leftDot)
        .put("paper",paper).put("left",left).put("right",right)
    fun ms(n:Int)=if(speed==0f) 0 else (n/speed).roundToInt()
}
fun glassFrom(o:JSONObject):Glass {
    fun n(k:String,d:Float,lo:Float=0f,hi:Float=1f)=o.optDouble(k,d.toDouble()).toFloat().takeIf{it.isFinite()}?.coerceIn(lo,hi) ?: d
    return Glass(o.optInt("kind").coerceIn(0,3),n("frost",.25f),n("bend",.8f),n("rim",.85f),
        n("blend",.2f),n("radius",20f,6f,32f),n("gap",10f,4f,20f),n("speed",1f,0f,2f).let{if(it<.4f)0f else it},n("bounce",.7f),
        o.optInt("quality").coerceIn(0,3),o.optBoolean("swipe",true),o.optBoolean("cat",true),
        o.optInt("fab").coerceIn(0,2),o.optBoolean("dynamic",true),o.optBoolean("shine",true),
        o.optBoolean("concise",true),n("dot",10f,7f,15f),o.optBoolean("leftDot"),o.optBoolean("paper"),
        o.optInt("left").coerceIn(0,3),o.optInt("right",1).coerceIn(0,3))
}
fun Glass.preset(i:Int)=when(i){
    0->copy(kind=0,frost=.25f,bend=.8f,rim=.85f,blend=.2f,paper=false)
    1->copy(kind=1,frost=.65f,bend=.2f,rim=.3f,blend=.1f,paper=false)
    2->copy(kind=2,frost=.4f,bend=.45f,rim=.5f,blend=.75f,paper=true)
    else->copy(kind=3,paper=false)
}
val LocalGlass=staticCompositionLocalOf {Glass()}
val LocalFrost=staticCompositionLocalOf<ImageBitmap?> {null}
@Composable fun frostLayer(image:ImageBitmap?,g:Glass):ImageBitmap? {
    val strength=(g.frost*12).roundToInt()
    val enabled=g.kind!=3 && g.quality!=3 && strength>0
    val layer by produceState<ImageBitmap?>(null,image,strength,enabled) {
        if(image==null || !enabled){value=null;return@produceState}
        delay(85)
        value=withContext(Dispatchers.Default){
            val k=min(1f,(480f/(1f+strength*.78f))/max(image.width,image.height))
            Bitmap.createScaledBitmap(image.asAndroidBitmap(),max(1,(image.width*k).toInt()),max(1,(image.height*k).toInt()),true).asImageBitmap()
        }
    }
    return if(enabled && image!=null)layer else null
}

// One low-resolution, bilinearly filtered surface for the entire screen.
// Draw the matching slice magnified around each panel's center. Position changes only invalidate drawing.
@Composable fun Modifier.glaze(g:Glass,root:IntSize,corner:Float): Modifier {
    if(g.kind==3)return this
    val layer=LocalFrost.current
    val pos=remember { mutableStateOf(Offset.Zero) }
    val focus=remember { mutableStateOf<Offset?>(null) }
    val track=if(layer!=null)Modifier.onGloballyPositioned {
        val next=it.positionInRoot()
        if((pos.value-next).getDistanceSquared()>if(g.quality==2)100f else 1f)pos.value=next
    } else Modifier
    val light=if(g.shine && g.quality<2 && g.speed>0)Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val first=awaitFirstDown(false)
            focus.value=first.position
            try { do { val event=awaitPointerEvent()
                focus.value=event.changes.firstOrNull()?.position
            } while(event.changes.any { it.pressed } && event.changes.none {it.isConsumed}) }
            finally {focus.value=null}
        }
    } else Modifier
    val accent=MaterialTheme.colorScheme.primary
    return then(track).then(light).drawWithCache {
        val fill=Brush.linearGradient(listOf(Color.White.copy(alpha=.14f*g.rim),accent.copy(alpha=.045f*g.blend),Color.Transparent,Color.White.copy(alpha=.09f*g.rim)))
        
        val grain=if(g.paper && g.quality!=3)List(110){Offset((it*167f)%size.width.coerceAtLeast(1f),(it*89f)%size.height.coerceAtLeast(1f))} else emptyList()
        onDrawBehind {
            if(layer!=null && root.width>0 && root.height>0){
                val zoom=1f+g.bend*.092f
                val fit=max(root.width.toFloat()/layer.width,root.height.toFloat()/layer.height)
                val w=layer.width*fit;val h=layer.height*fit
                val x=(root.width*.5f-pos.value.x-size.width*.5f-w*.5f)*zoom+size.width*.5f
                val y=(root.height*.5f-pos.value.y-size.height*.5f-h*.5f)*zoom+size.height*.5f
                drawImage(layer,dstOffset=IntOffset(x.roundToInt(),y.roundToInt()),dstSize=IntSize((w*zoom).roundToInt(),(h*zoom).roundToInt()),alpha=.48f+g.frost*.48f)
            }
            drawRect(fill)
            grain.forEach {drawCircle(Color.White.copy(alpha=.14f),.55.dp.toPx(),it)}
            focus.value?.let {drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha=.17f*g.rim),Color.Transparent),it,132.dp.toPx()))}
        }
    }.border(.9.dp,Brush.linearGradient(listOf(Color.White.copy(alpha=.8f*g.rim),Color.White.copy(alpha=.08f*g.rim),accent.copy(alpha=.25f*g.rim),Color.White.copy(alpha=.6f*g.rim))),RoundedCornerShape(corner.dp))
}

@Composable fun CatMark(size:Int, mood:Int=0) {
    val g=LocalGlass.current
    if(!g.cat)return
    var pulse by remember {mutableIntStateOf(0)}
    val tilt=remember { Animatable(0f) }
    LaunchedEffect(pulse,mood) {
        if(g.speed>0 && (pulse>0 || mood!=0)){
            tilt.animateTo(if(mood==1)-10f else 10f,tween(g.ms(155)))
            tilt.animateTo(0f,spring(.55f,380f))
        }
    }
    Image(painterResource(R.drawable.launcher_art),"LinkMind",Modifier.size(size.dp)
        .graphicsLayer { rotationZ=tilt.value;translationY=-abs(tilt.value)*.5.dp.toPx() }
        .clip(RoundedCornerShape(24)).clickable {pulse++})
}


// The dialog is attached to the lower trailing corner like the add button.
// Its body can scroll independently on small screens and when the keyboard is up.
@Composable fun FloatingPanel(visible:Boolean,close:()->Unit,heading:String,dismiss:String,alpha:Float,
                              fromButton:Boolean=false,body:@Composable ()->Unit) {
    val g=LocalGlass.current
    val open=remember{MutableTransitionState(false)}
    open.targetState=visible
    if(visible || open.currentState || !open.isIdle){
        androidx.compose.ui.window.Dialog(close,properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)){
            Box(Modifier.fillMaxSize().imePadding().systemBarsPadding().padding(16.dp),
                contentAlignment=if(fromButton)Alignment.BottomEnd else Alignment.Center){
                Box(Modifier.matchParentSize().clickable(remember{androidx.compose.foundation.interaction.MutableInteractionSource()},null){close()})
                val pivot=if(fromButton)TransformOrigin(.92f,.95f) else TransformOrigin.Center
                androidx.compose.animation.AnimatedVisibility(open,
                    enter=androidx.compose.animation.scaleIn(tween(g.ms(230)),if(fromButton).38f else .88f,pivot)+androidx.compose.animation.fadeIn(tween(g.ms(165))),
                    exit=androidx.compose.animation.scaleOut(tween(g.ms(155)),if(fromButton).6f else .94f,pivot)+androidx.compose.animation.fadeOut(tween(g.ms(120)))){
                    Surface(Modifier.widthIn(max=480.dp).fillMaxWidth().heightIn(max=680.dp).pointerInput(Unit){awaitEachGesture {awaitFirstDown(false)}},
                        color=MaterialTheme.colorScheme.surface.copy(alpha=alpha.coerceAtLeast(.72f)),
                        shape=RoundedCornerShape(g.radius.dp+6.dp),
                        border=if(g.kind==3)null else BorderStroke(1.dp,Brush.linearGradient(listOf(Color.White.copy(.58f*g.rim),Color.Transparent,MaterialTheme.colorScheme.primary.copy(.25f))))){
                        Column(Modifier.padding(horizontal=22.dp,vertical=12.dp)){
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text(heading,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,maxLines=2,overflow=TextOverflow.Ellipsis)
                                IconButton(close){Icon(Icons.Default.Close,dismiss)}
                            }
                            Box(Modifier.weight(1f,fill=false)){body()}
                        }
                    }
                }
            }
        }
    }
}

// Flatten the static wallpaper, frost and scrim once. The scroller never has
// to blend three full-screen layers. Keep the unmodified source for the editor.
@Composable fun WallpaperPlane(source:ImageBitmap,frost:ImageBitmap?,overlay:Color,blur:Float) {
    val g=LocalGlass.current
    val enable=frost!=null && g.quality==2
    val opacity=(g.frost*40).roundToInt()
    val color=overlay.toArgb()
    val screen=LocalConfiguration.current
    val width=with(LocalDensity.current){screen.screenWidthDp.dp.roundToPx()}
    val height=with(LocalDensity.current){screen.screenHeightDp.dp.roundToPx()}
    val fitted by produceState<Pair<ImageBitmap,ImageBitmap>?>(null,source,frost,opacity,color,width,height,enable){
        if(!enable || frost==null){value=null;return@produceState}
        delay(100)
        value=withContext(Dispatchers.Default) {
            val ratio=minOf(1f,max(width.toFloat()/source.width,height.toFloat()/source.height))
            val w=(source.width*ratio).roundToInt().coerceAtLeast(1)
            val h=(source.height*ratio).roundToInt().coerceAtLeast(1)
            val target=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val rect=android.graphics.Rect(0,0,w,h)
            val brush=android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            val canvas=android.graphics.Canvas(target)
            canvas.drawBitmap(source.asAndroidBitmap(),null,rect,brush)
            brush.alpha=opacity*255/100
            canvas.drawBitmap(frost.asAndroidBitmap(),null,rect,brush)
            canvas.drawColor(color)
            target.prepareToDraw()
            source to target.asImageBitmap()
        }
    }
    val composed=fitted?.takeIf{it.first===source && enable}?.second
    Image(composed?:source,null,Modifier.fillMaxSize().then(if(blur>0)Modifier.blur(blur.dp) else Modifier),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
    if(composed==null)Box(Modifier.fillMaxSize().background(overlay))
}
