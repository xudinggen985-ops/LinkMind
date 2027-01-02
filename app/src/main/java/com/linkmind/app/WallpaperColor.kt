package com.linkmind.app
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable internal fun WallpaperColorDialog(image:ImageBitmap,en:Boolean,close:()->Unit,apply:(String)->Unit){
    val bmp=remember(image){image.asAndroidBitmap()}
    var chosen by remember(image){mutableIntStateOf(bmp.getPixel(bmp.width/2,bmp.height/2))}
    val hex=String.format(Locale.ROOT,"#%06X",chosen and 0xffffff)
    AlertDialog(onDismissRequest=close,title={Text(if(en)"Wallpaper color"else "壁纸取色")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(if(en)"Tap the wallpaper to sample a color."else "点击壁纸任意位置取色。")
            Image(image,null,Modifier.fillMaxWidth().aspectRatio((bmp.width.toFloat()/bmp.height).coerceIn(.65f,2f)).clip(RoundedCornerShape(12.dp)).pointerInput(bmp){
                detectTapGestures{p->
                    val x=(p.x/size.width*bmp.width).toInt().coerceIn(0,bmp.width-1)
                    val y=(p.y/size.height*bmp.height).toInt().coerceIn(0,bmp.height-1)
                    chosen=bmp.getPixel(x,y)
                }
            },contentScale=ContentScale.FillBounds)
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(9.dp)).background(Color(chosen or 0xff000000.toInt())))
                Text(hex)
            }
        }
    },confirmButton={TextButton({apply(hex)}){Text(if(en)"Apply" else "应用")}},dismissButton={TextButton(close){Text(if(en)"Cancel" else "取消")}})
}
