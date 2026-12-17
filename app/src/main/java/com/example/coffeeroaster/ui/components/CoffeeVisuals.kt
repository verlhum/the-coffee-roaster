package com.example.coffeeroaster.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun CoffeeBeanVisual(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    tint: Color = MaterialTheme.colorScheme.primary,
    creaseColor: Color = MaterialTheme.colorScheme.surface
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        rotate(degrees = 25f, pivot = Offset(w / 2f, h / 2f)) {
            drawOval(
                color = tint,
                topLeft = Offset(w * 0.15f, h * 0.08f),
                size = Size(w * 0.70f, h * 0.84f)
            )

            val creasePath = Path().apply {
                moveTo(w * 0.50f, h * 0.12f)
                cubicTo(
                    w * 0.35f, h * 0.35f,
                    w * 0.65f, h * 0.65f,
                    w * 0.50f, h * 0.88f
                )
            }
            drawPath(
                path = creasePath,
                color = creaseColor,
                style = Stroke(width = w * 0.08f)
            )
        }
    }
}

@Composable
fun CoffeeJournalVisual(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    tint: Color = MaterialTheme.colorScheme.primary,
    lineColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.18f, h * 0.12f),
            size = Size(w * 0.64f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.08f, h * 0.08f)
        )

        drawRect(
            color = tint.copy(alpha = 0.3f),
            topLeft = Offset(w * 0.18f, h * 0.12f),
            size = Size(w * 0.10f, h * 0.76f)
        )

        val lineStroke = w * 0.05f
        drawLine(
            color = lineColor,
            start = Offset(w * 0.38f, h * 0.32f),
            end = Offset(w * 0.70f, h * 0.32f),
            strokeWidth = lineStroke
        )
        drawLine(
            color = lineColor,
            start = Offset(w * 0.38f, h * 0.48f),
            end = Offset(w * 0.70f, h * 0.48f),
            strokeWidth = lineStroke
        )
        drawLine(
            color = lineColor,
            start = Offset(w * 0.38f, h * 0.64f),
            end = Offset(w * 0.58f, h * 0.64f),
            strokeWidth = lineStroke
        )
    }
}

@Composable
fun CoffeeRoasterVisual(
    modifier: Modifier = Modifier,
    size: Dp = 80.dp,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.20f, h * 0.65f),
            size = Size(w * 0.60f, h * 0.25f),
            cornerRadius = CornerRadius(w * 0.06f, h * 0.06f)
        )

        drawRoundRect(
            color = tint.copy(alpha = 0.85f),
            topLeft = Offset(w * 0.28f, h * 0.25f),
            size = Size(w * 0.44f, h * 0.42f),
            cornerRadius = CornerRadius(w * 0.04f, h * 0.04f)
        )

        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.24f, h * 0.12f),
            size = Size(w * 0.52f, h * 0.15f),
            cornerRadius = CornerRadius(w * 0.05f, h * 0.05f)
        )

        val wavePath = Path().apply {
            moveTo(w * 0.38f, h * 0.10f)
            quadraticTo(w * 0.34f, h * 0.05f, w * 0.38f, 0f)

            moveTo(w * 0.50f, h * 0.10f)
            quadraticTo(w * 0.46f, h * 0.05f, w * 0.50f, 0f)

            moveTo(w * 0.62f, h * 0.10f)
            quadraticTo(w * 0.58f, h * 0.05f, w * 0.62f, 0f)
        }
        drawPath(
            path = wavePath,
            color = tint.copy(alpha = 0.6f),
            style = Stroke(width = w * 0.04f)
        )
    }
}
