package com.linkmind.app

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.collect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.graphicsLayer

/** A planar page stack. The front page really occludes the lower straight edges. */
@Composable
internal fun BookmarkDock(en:Boolean,selected:Int,schemeColors:Boolean,hidden:Boolean,onSelect:(Int)->Unit){
    val colors=MaterialTheme.colorScheme
    val dark=colors.surface.luminance()<.35f
    val offset by animateDpAsState(if(hidden) 88.dp else 0.dp,tween(150),label="dock visibility")
    val labels=if(en)listOf("Categories","Stars","Read later","Settings")else listOf("分类","星图","稍后读","设置")
    val icons=listOf(Icons.Default.Folder,Icons.Default.Star,Icons.Default.Bookmarks,Icons.Default.Settings)
    val pastel=listOf(Color(0xffc9dcc0),Color(0xfff3dfb0),Color(0xffc6d8e2),Color(0xffd9cbe8))
    val page=colors.surface
    val edge=colors.onSurface.copy(alpha=if(dark).48f else .48f)
    val backShape=RoundedCornerShape(12.dp)
    val tabShape=RoundedCornerShape(topStart=12.dp,topEnd=12.dp,bottomStart=0.dp,bottomEnd=0.dp)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=10.dp).height(88.dp).graphicsLayer{translationY=offset.toPx();alpha=if(hidden && offset>=80.dp)0f else 1f},contentAlignment=Alignment.BottomCenter){
        Box(Modifier.fillMaxWidth().height(34.dp).clip(backShape).background(lerp(page,colors.onSurface,.09f)).border(.7.dp,edge,backShape))
        Box(Modifier.fillMaxWidth().height(24.dp).clip(backShape).background(lerp(page,colors.onSurface,.045f)).border(.7.dp,edge,backShape))
        Row(Modifier.fillMaxWidth().padding(start=5.dp,end=5.dp,bottom=7.dp),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.Bottom){
            labels.forEachIndexed{i,label->
                val rise by animateDpAsState(if(selected==i) 12.dp else 0.dp,spring(dampingRatio=.84f,stiffness=600f),label="bookmark rise")
                val color=if(schemeColors)lerp(if(dark)colors.surfaceContainerHigh else colors.surface,colors.primary,.23f+i*.10f)else if(dark)lerp(colors.surface,pastel[i],.44f)else pastel[i]
                val ink=if(color.luminance()>.32f)Color(0xff25332d)else Color(0xfff4f7f7)
                Column(Modifier.weight(1f).height(59.dp+rise).clip(tabShape).background(color).border(.7.dp,edge,tabShape).clickable(enabled=!hidden,role=Role.Tab,onClick={onSelect(i)}).padding(top=5.dp,bottom=5.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    Icon(icons[i],null,Modifier.size(21.dp),tint=ink)
                    Text(label,color=ink,style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
            }
        }
        // Highest z-layer: one thin front page, rounded outer silhouette, no visible tab bottom radii.
        Box(Modifier.fillMaxWidth().height(12.dp).clip(backShape).background(page).border(.7.dp,edge,backShape))
    }
}

@Composable
internal fun rememberDockHidden(scroll:LazyListState,auto:Boolean):Boolean{
    var hidden by remember { mutableStateOf(false) }
    LaunchedEffect(scroll,auto){
        if(!auto){hidden=false;return@LaunchedEffect}
        var index=scroll.firstVisibleItemIndex
        var offset=scroll.firstVisibleItemScrollOffset
        snapshotFlow { Triple(scroll.firstVisibleItemIndex,scroll.firstVisibleItemScrollOffset,scroll.isScrollInProgress) }.collect{(i,o,moving)->
            if(!moving || (i==0 && o<12)) hidden=false
            else if(i>index || (i==index&&o>offset+4))hidden=true
            else if(i<index || (i==index&&o<offset-4))hidden=false
            index=i;offset=o
        }
    }
    return hidden
}
@Composable
internal fun StarOverview(en:Boolean,links:List<SavedLink>,categories:List<Category>,high:Int,onCategory:(String)->Unit){
    val total=links.size
    Text(if(en)"$total bookmarks · ${levels.count{it<=high}} / ${levels.size} milestones" else "$total 个收藏 · ${levels.count{it<=high}} / ${levels.size} 星迹",style=MaterialTheme.typography.titleMedium)
    categories.forEach { category->
        val count=links.count{category.name in it.categories}
        Row(Modifier.fillMaxWidth().clickable{onCategory(category.name)}.padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
            Icon(Icons.Default.Star,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)){
                Text(category.name,style=MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(progress={if(total==0)0f else count.toFloat()/total},modifier=Modifier.fillMaxWidth().height(3.dp))
            }
            Text("  $count",style=MaterialTheme.typography.labelMedium)
        }
    }
    HorizontalDivider()
    Album(en)
}
