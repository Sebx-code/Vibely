package org.example.tinder.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

@Composable fun Glyph(name: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            val s = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x: Float, y: Float, x2: Float, y2: Float) = drawLine(color, Offset(x,y), Offset(x2,y2), 1.8f, StrokeCap.Round)
            when (name) {
                "heart", "Likes" -> { val p = Path().apply { moveTo(12f,21f); cubicTo(9f,18f,2f,13f,2f,8f); cubicTo(2f,2f,9f,1f,12f,6f); cubicTo(15f,1f,22f,2f,22f,8f); cubicTo(22f,13f,15f,18f,12f,21f); close() }; drawPath(p,color,style=s) }
                "Discovery", "brand" -> { drawRoundRect(color, Offset(2f,2f), Size(20f,20f), CornerRadius(7f)); val mark = Path().apply {
                    moveTo(5.5f,7f); lineTo(9f,7f); lineTo(12f,14f); lineTo(15f,7f)
                    lineTo(18.5f,7f); lineTo(13.5f,18f); lineTo(10.5f,18f); close()
                }
                drawPath(mark,Color.White)
                drawCircle(Color(0xFFC5F36B),2.6f,Offset(20f,4f)) }
                "Create" -> { drawCircle(color,9f,Offset(12f,12f),style=s); line(12f,7f,12f,17f); line(7f,12f,17f,12f) }
                "Circles" -> { drawCircle(color,8f,Offset(9f,12f),style=s); drawCircle(color,8f,Offset(15f,12f),style=s) }
                "Feed" -> { drawRoundRect(color, Offset(3f,3f), Size(18f,18f), CornerRadius(3f), style=s); line(7f,8f,17f,8f); line(7f,12f,17f,12f); line(7f,16f,13f,16f) }
                "Explore" -> { for (x in listOf(3f,14f)) for(y in listOf(3f,14f)) drawRoundRect(color,Offset(x,y),Size(7f,7f),CornerRadius(2f),style=s) }
                "Messages" -> { drawRoundRect(color,Offset(2f,3f),Size(20f,15f),CornerRadius(5f),style=s); line(7f,18f,5f,22f); line(5f,22f,12f,18f); line(7f,9f,17f,9f); line(7f,13f,13f,13f) }
                "Profile" -> { drawCircle(color,4f,Offset(12f,7f),style=s); drawArc(color,180f,180f,false,Offset(3f,14f),Size(18f,16f),style=s) }
                "close" -> { line(6f,6f,18f,18f); line(18f,6f,6f,18f) }
                "filter" -> { for (y in listOf(5f,12f,19f)) line(3f,y,21f,y); drawCircle(color,2.5f,Offset(8f,5f)); drawCircle(color,2.5f,Offset(16f,12f)); drawCircle(color,2.5f,Offset(9f,19f)) }
                "star" -> { val p=Path().apply { moveTo(12f,2f); lineTo(15f,8f); lineTo(22f,9f); lineTo(17f,14f); lineTo(18f,21f); lineTo(12f,18f); lineTo(6f,21f); lineTo(7f,14f); lineTo(2f,9f); lineTo(9f,8f); close() }; drawPath(p,color,style=s) }
                "bolt" -> { val p=Path().apply { moveTo(14f,2f); lineTo(5f,14f); lineTo(11f,14f); lineTo(10f,22f); lineTo(20f,9f); lineTo(13f,9f); close() }; drawPath(p,color,style=s) }
                "rewind" -> { drawArc(color,210f,280f,false,Offset(5f,5f),Size(15f,15f),style=s); line(4f,3f,4f,10f); line(4f,10f,11f,10f) }
                "pin" -> { drawCircle(color,6f,Offset(12f,9f),style=s); line(7f,13f,12f,21f); line(17f,13f,12f,21f); drawCircle(color,1.5f,Offset(12f,9f)) }
                "back" -> { line(15f,5f,8f,12f); line(8f,12f,15f,19f) }
                "next", "send" -> { line(8f,5f,15f,12f); line(15f,12f,8f,19f) }
                "check" -> { line(5f,12f,10f,17f); line(10f,17f,20f,6f) }
                "search" -> { drawCircle(color,7f,Offset(10f,10f),style=s); line(15f,15f,21f,21f) }
                "info" -> { drawCircle(color,10f,Offset(12f,12f),style=s); line(12f,11f,12f,17f); drawCircle(color,1f,Offset(12f,7f)) }
                else -> { for (x in listOf(5f,12f,19f)) drawCircle(color,1.5f,Offset(x,12f)) }
            }
        }
    }
}
@Composable fun IconAction(icon: String, label: String, onClick: () -> Unit, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    IconButton(onClick, Modifier.semantics { contentDescription = label }) { Glyph(icon,color) }
}
@Composable fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    ActionButton(text, modifier, enabled, onClick = onClick)
}

@Composable fun ActionButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        enabled = enabled && !loading,
        shape = RoundedCornerShape(10.dp),
        elevation = null,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                Modifier.size(18.dp), strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
    }
}
@Composable fun Brand(onDark: Boolean = false) {
    Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Glyph("brand", if (onDark) Color.White else TinderColors.Primary, Modifier.size(30.dp))
        Text(
            "vibely",
            style=MaterialTheme.typography.headlineMedium,
            fontWeight=FontWeight.ExtraBold,
            letterSpacing=(-1).sp,
            color = if (onDark) Color.White else MaterialTheme.colorScheme.onSurface
        )
    }
}
@Composable fun VerifiedBadge(onPhoto: Boolean = false) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (onPhoto) Color(0xFF187CCB).copy(alpha = 0.9f) else MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Glyph("check", if (onPhoto) Color.White else MaterialTheme.colorScheme.primary, Modifier.size(14.dp))
        Text(
            "Vérifié",
            style = MaterialTheme.typography.labelSmall,
            color = if (onPhoto) Color.White else MaterialTheme.colorScheme.primary
        )
    }
}
@Composable fun Tag(text: String, onPhoto: Boolean = false) {
    Text(text, Modifier.clip(RoundedCornerShape(8.dp)).background(if(onPhoto) Color.White.copy(alpha=.18f) else MaterialTheme.colorScheme.surfaceVariant).padding(horizontal=12.dp,vertical=7.dp), color=if(onPhoto) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, style=MaterialTheme.typography.bodyMedium)
}
@Composable fun EmptyState(title: String, message: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(32.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Text(title,style=MaterialTheme.typography.titleLarge,textAlign=TextAlign.Center)
        Text(message,color=MaterialTheme.colorScheme.onSurfaceVariant,textAlign=TextAlign.Center)
        if(action!=null) PrimaryButton(action,onClick=onAction)
    }
}
