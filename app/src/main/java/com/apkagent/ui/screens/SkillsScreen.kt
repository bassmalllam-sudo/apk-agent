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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apkagent.data.AgentRole
import com.apkagent.data.Skill
import com.apkagent.ui.components.RobotAvatar
import com.apkagent.ui.components.SectionCard
import com.apkagent.ui.components.TopBar
import com.apkagent.ui.theme.Green
import com.apkagent.ui.theme.Ink
import com.apkagent.ui.theme.Line
import com.apkagent.ui.theme.Muted
import com.apkagent.ui.theme.Paper

@Composable
fun SkillsScreen(
    skills: List<Skill>,
    onBack: () -> Unit,
    onCustomize: () -> Unit,
    onAddSkill: (String, String) -> Unit,
    onDeleteSkill: (String) -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(Paper).verticalScroll(rememberScrollState())) {
        TopBar(title = "فريقك ومهاراتك", onBack = onBack, leftAction = "تخصيص الشكل", onLeftAction = onCustomize)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.padding(horizontal = 14.dp)) {
            // 2x2 agent cards
            val roles = listOf(
                listOf(AgentRole.RESEARCHER, AgentRole.ASSISTANT),
                listOf(AgentRole.REVIEWER, AgentRole.PROGRAMMER),
            )
            roles.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { role ->
                        SectionCard(modifier = Modifier.weight(1f)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RobotAvatar(role, size = 96.dp)
                                Spacer(Modifier.height(8.dp))
                                Text(role.arabicName, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    role.description,
                                    fontSize = 13.sp, color = Muted, textAlign = TextAlign.Center, lineHeight = 19.sp,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("مكتبة المهارات", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("${skills.size} مهارة محفوظة على هاتفك", fontSize = 13.sp, color = Muted)
                }
                Text(
                    "+  أضف مهارة",
                    color = Green, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    modifier = Modifier.clickable { showAdd = true }.padding(4.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            skills.forEach { skill ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                        .background(Color.White, RoundedCornerShape(20.dp))
                        .clickable { }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(skill.title, modifier = Modifier.weight(1f), color = Ink, fontSize = 15.sp, textAlign = TextAlign.Center)
                    if (!skill.builtIn) {
                        TextButton(onClick = { onDeleteSkill(skill.id) }) {
                            Text("حذف", color = Color(0xFFE5484D), fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("إضافة مهارة", color = Ink) },
            text = {
                Column {
                    OutlinedTextField(
                        value = title, onValueChange = { title = it },
                        label = { Text("اسم المهارة") }, singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Line, unfocusedBorderColor = Line,
                            focusedTextColor = Ink, unfocusedTextColor = Ink, cursorColor = Green,
                        ),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = desc, onValueChange = { desc = it },
                        label = { Text("وصف مختصر (اختياري)") }, singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Line, unfocusedBorderColor = Line,
                            focusedTextColor = Ink, unfocusedTextColor = Ink, cursorColor = Green,
                        ),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (title.isNotBlank()) onAddSkill(title.trim(), desc.trim())
                    title = ""; desc = ""; showAdd = false
                }) { Text("إضافة", color = Green) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("إلغاء", color = Muted) } },
            containerColor = Color.White,
        )
    }
}
