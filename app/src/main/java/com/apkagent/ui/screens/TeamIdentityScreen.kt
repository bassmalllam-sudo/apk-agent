package com.apkagent.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apkagent.data.AgentRole
import com.apkagent.data.PALETTE
import com.apkagent.ui.components.ColorDot
import com.apkagent.ui.components.RobotAvatar
import com.apkagent.ui.components.SectionCard
import com.apkagent.ui.components.TopBar
import com.apkagent.ui.theme.Ink
import com.apkagent.ui.theme.Muted
import com.apkagent.ui.theme.Paper

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TeamIdentityScreen(
    colors: Map<AgentRole, Long>,
    onBack: () -> Unit,
    onColor: (AgentRole, Long) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Paper).verticalScroll(rememberScrollState())) {
        TopBar(title = "هوية الفريق", subtitle = "اختر لوناً مميزاً لكل عضو", onBack = onBack)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.padding(horizontal = 16.dp)) {
            listOf(AgentRole.ASSISTANT, AgentRole.RESEARCHER, AgentRole.PROGRAMMER, AgentRole.REVIEWER)
                .forEach { role ->
                    val selected = colors[role] ?: role.defaultColor
                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(role.arabicName, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text(
                                    PALETTE.find { it == selected }?.let { paletteName(it) } ?: role.colorName,
                                    fontSize = 14.sp, color = Muted,
                                )
                            }
                            RobotAvatar(role, size = 92.dp)
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            PALETTE.forEach { color ->
                                ColorDot(color, selected == color) { onColor(role, color) }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            Spacer(Modifier.height(20.dp))
        }
    }
}

private fun paletteName(color: Long): String = when (color) {
    0xFF4CB944 -> "أخضر"
    0xFFEAB308 -> "أصفر"
    0xFFEF4444 -> "أحمر"
    0xFF8B5CF6 -> "بنفسجي"
    0xFFF97316 -> "برتقالي"
    0xFF2E8BE8 -> "أزرق"
    0xFF12A87A -> "أخضر"
    else -> "مخصص"
}
