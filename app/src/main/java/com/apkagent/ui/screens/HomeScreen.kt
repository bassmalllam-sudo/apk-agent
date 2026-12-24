package com.apkagent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apkagent.data.AgentRole
import com.apkagent.data.TargetApp
import com.apkagent.ui.components.BigPillButton
import com.apkagent.ui.components.RobotAvatar
import com.apkagent.ui.components.SectionCard
import com.apkagent.ui.components.TopBar
import com.apkagent.ui.theme.Green
import com.apkagent.ui.theme.Ink
import com.apkagent.ui.theme.Muted
import com.apkagent.ui.theme.Paper

@Composable
fun HomeScreen(
    selectedApp: TargetApp?,
    onPickApp: () -> Unit,
    onOpenChat: () -> Unit,
    onProvider: () -> Unit,
    onTeam: () -> Unit,
    onSkills: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Paper)
            .verticalScroll(rememberScrollState()),
    ) {
        TopBar(
            title = "APK Agent",
            leftIcon = Icons.Filled.Settings,
            onLeftIcon = onProvider,
        )
        Spacer(Modifier.height(80.dp))
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "ماذا نطور اليوم؟",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = Ink,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "اختر تطبيقاً واكتب ما تريده بكلامك العادي.",
                fontSize = 16.sp,
                color = Muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(36.dp))
            BigPillButton(text = "+  اختر تطبيقاً", onClick = onPickApp)
            Spacer(Modifier.height(22.dp))

            if (selectedApp != null) {
                SectionCard(onClick = onOpenChat) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Green.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(selectedApp.label.take(1), color = Green, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(selectedApp.label, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink, maxLines = 1)
                            Text(selectedApp.packageName, fontSize = 12.sp, color = Muted, maxLines = 1)
                        }
                        Text("ابدأ ←", color = Green, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            SectionCard(onClick = onTeam) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("فريقك", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text("ومكتبة المهارات", fontSize = 14.sp, color = Muted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                        listOf(AgentRole.REVIEWER, AgentRole.PROGRAMMER, AgentRole.RESEARCHER, AgentRole.ASSISTANT)
                            .forEach { role -> RobotAvatar(role, size = 62.dp) }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallLink("مزود الذكاء الاصطناعي", onProvider, Modifier.weight(1f))
                SmallLink("المهارات", onSkills, Modifier.weight(1f))
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun SmallLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Green, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}
