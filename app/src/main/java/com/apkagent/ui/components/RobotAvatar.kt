package com.apkagent.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.apkagent.data.AgentRole
import com.apkagent.ui.theme.agentColor

private val FaceDark = Color(0xFF16222B)
private val Spark = Color(0xFFFFC94D)

@Composable
fun RobotAvatar(
    role: AgentRole,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    happy: Boolean = true,
) {
    val color = agentColor(role)
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension
        val u = s / 100f
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f + 4 * u

        // Shadow
        drawOval(
            color = Color(0x1A000000),
            topLeft = Offset(cx - 22 * u, cy + 32 * u),
            size = Size(44 * u, 6 * u),
        )

        // Antenna
        drawLine(
            color = color.copy(alpha = 0.7f),
            start = Offset(cx, cy - 30 * u),
            end = Offset(cx, cy - 42 * u),
            strokeWidth = 3.5f * u,
            cap = StrokeCap.Round,
        )
        val bulb = color.copy(alpha = 0.45f)
        drawCircle(color = bulb, radius = 7 * u, center = Offset(cx, cy - 45 * u))
        drawCircle(color = color, radius = 4.2f * u, center = Offset(cx, cy - 45 * u))

        // Ears
        drawRoundRect(
            color = color.copy(alpha = 0.9f),
            topLeft = Offset(cx - 38 * u, cy - 10 * u),
            size = Size(10 * u, 22 * u),
            cornerRadius = CornerRadius(5 * u),
        )
        drawRoundRect(
            color = color.copy(alpha = 0.9f),
            topLeft = Offset(cx + 28 * u, cy - 10 * u),
            size = Size(10 * u, 22 * u),
            cornerRadius = CornerRadius(5 * u),
        )

        // Head
        drawRoundRect(
            color = color,
            topLeft = Offset(cx - 32 * u, cy - 30 * u),
            size = Size(64 * u, 60 * u),
            cornerRadius = CornerRadius(26 * u),
        )
        // Glossy highlight
        drawRoundRect(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(cx - 22 * u, cy - 25 * u),
            size = Size(44 * u, 12 * u),
            cornerRadius = CornerRadius(6 * u),
        )

        // Face screen
        drawRoundRect(
            color = FaceDark,
            topLeft = Offset(cx - 25 * u, cy - 17 * u),
            size = Size(50 * u, 34 * u),
            cornerRadius = CornerRadius(13 * u),
        )

        // Eyes
        val eyeY = cy - 5 * u
        if (happy) {
            drawArc(
                color = Color.White,
                startAngle = 200f, sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(cx - 18 * u, eyeY - 8 * u),
                size = Size(13 * u, 13 * u),
                style = Stroke(width = 3 * u, cap = StrokeCap.Round),
            )
            drawArc(
                color = Color.White,
                startAngle = 200f, sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(cx + 5 * u, eyeY - 8 * u),
                size = Size(13 * u, 13 * u),
                style = Stroke(width = 3 * u, cap = StrokeCap.Round),
            )
        } else {
            drawOval(Color.White, Offset(cx - 14 * u, eyeY - 6 * u), Size(7 * u, 11 * u))
            drawOval(Color.White, Offset(cx + 7 * u, eyeY - 6 * u), Size(7 * u, 11 * u))
        }
        // Mouth
        if (happy) {
            drawArc(
                color = Color.White,
                startAngle = 15f, sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(cx - 8 * u, cy + 1 * u),
                size = Size(16 * u, 10 * u),
                style = Stroke(width = 2.5f * u, cap = StrokeCap.Round),
            )
        } else {
            drawLine(Color.White, Offset(cx - 5 * u, cy + 8 * u), Offset(cx + 5 * u, cy + 8 * u),
                strokeWidth = 2.5f * u, cap = StrokeCap.Round)
        }

        // Role accessories
        when (role) {
            AgentRole.ASSISTANT -> {
                sparkle(cx - 36 * u, cy - 28 * u, 4 * u)
                sparkle(cx + 36 * u, cy - 20 * u, 4 * u)
                sparkle(cx + 32 * u, cy + 26 * u, 3.5f * u)
            }
            AgentRole.RESEARCHER -> {
                // Magnifying glass
                drawCircle(Color(0xFFCBE7FF), radius = 8.5f * u, center = Offset(cx + 16 * u, cy + 5 * u))
                drawCircle(
                    color = Color.White,
                    radius = 9 * u,
                    center = Offset(cx + 16 * u, cy + 5 * u),
                    style = Stroke(width = 2.8f * u),
                )
                drawLine(
                    color = Color(0xFF8B5E3C),
                    start = Offset(cx + 22 * u, cy + 11 * u),
                    end = Offset(cx + 31 * u, cy + 20 * u),
                    strokeWidth = 4 * u,
                    cap = StrokeCap.Round,
                )
            }
            AgentRole.PROGRAMMER -> {
                // Headphones
                drawArc(
                    color = Color(0xFF2A2A32),
                    startAngle = 180f, sweepAngle = 180f, useCenter = false,
                    topLeft = Offset(cx - 37 * u, cy - 35 * u),
                    size = Size(74 * u, 66 * u),
                    style = Stroke(width = 6 * u),
                )
                drawRoundRect(Color(0xFF2A2A32), Offset(cx - 41 * u, cy - 8 * u), Size(11 * u, 22 * u), CornerRadius(5 * u))
                drawRoundRect(Color(0xFF2A2A32), Offset(cx + 30 * u, cy - 8 * u), Size(11 * u, 22 * u), CornerRadius(5 * u))
                // Laptop
                drawRoundRect(Color(0xFF2A2A32), Offset(cx - 22 * u, cy + 27 * u), Size(44 * u, 13 * u), CornerRadius(4 * u))
                drawCircle(Spark, radius = 2 * u, center = Offset(cx, cy + 33 * u))
            }
            AgentRole.REVIEWER -> {
                // Check shield
                val shield = Path().apply {
                    moveTo(cx + 26 * u, cy + 10 * u)
                    lineTo(cx + 40 * u, cy + 15 * u)
                    lineTo(cx + 40 * u, cy + 27 * u)
                    quadraticBezierTo(cx + 40 * u, cy + 36 * u, cx + 26 * u, cy + 42 * u)
                    quadraticBezierTo(cx + 12 * u, cy + 36 * u, cx + 12 * u, cy + 27 * u)
                    lineTo(cx + 12 * u, cy + 15 * u)
                    close()
                }
                drawPath(shield, Color(0xFF18C864))
                drawPath(shield, Color.White, style = Stroke(width = 1.8f * u))
                drawLine(
                    color = Color.White,
                    start = Offset(cx + 19 * u, cy + 26 * u),
                    end = Offset(cx + 24 * u, cy + 31 * u),
                    strokeWidth = 3 * u,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color.White,
                    start = Offset(cx + 24 * u, cy + 31 * u),
                    end = Offset(cx + 34 * u, cy + 21 * u),
                    strokeWidth = 3 * u,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.sparkle(x: Float, y: Float, r: Float) {
    drawLine(Spark, Offset(x - r, y), Offset(x + r, y), strokeWidth = 2 * r * 0.5f, cap = StrokeCap.Round)
    drawLine(Spark, Offset(x, y - r), Offset(x, y + r), strokeWidth = 2 * r * 0.5f, cap = StrokeCap.Round)
}
