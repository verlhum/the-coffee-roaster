package com.example.coffeeroaster.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.coffeeroaster.data.model.RoastLevel

@Composable
fun RoastLevelBadge(
    roastLevel: RoastLevel,
    modifier: Modifier = Modifier
) {
    val isDarkBadge = roastLevel == RoastLevel.DARK || roastLevel == RoastLevel.MEDIUM_DARK
    val textColor = if (isDarkBadge) Color.White else Color(0xFF1F1B18)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(roastLevel.badgeColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = roastLevel.displayName.split(" ").firstOrNull() ?: roastLevel.name,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelMedium
        )
    }
}
