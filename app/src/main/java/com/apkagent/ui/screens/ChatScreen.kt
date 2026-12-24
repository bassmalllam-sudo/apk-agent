package com.apkagent.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apkagent.data.AgentLog
import com.apkagent.data.AgentRole
import com.apkagent.data.AgentState
import com.apkagent.data.MessageRole
import com.apkagent.data.TargetApp
import com.apkagent.data.UiMessage
import com.apkagent.ui.components.RobotAvatar
import com.apkagent.ui.components.TopBar
import com.apkagent.ui.theme.Green
import com.apkagent.ui.theme.Ink
import com.apkagent.ui.theme.Line
import com.apkagent.ui.theme.Muted
import com.apkagent.ui.theme.Paper
import com.apkagent.ui.theme.agentColor

private val SUGGESTIONS = listOf(
    "اشرح لي هذا التطبيق ببساطة",
    "اقترح تحسينات يمكنك تنفيذها",
    "غير نصاً أو لوناً في الشاشة الرئيسية",
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    app: TargetApp?,
    state: AgentState,
    messages: List<UiMessage>,
    logs: List<AgentLog>,
    askBeforeEdit: Boolean,
    approvalRequest: String?,
    builtApkPath: String?,
    onBack: () -> Unit,
    onCode: () -> Unit,
    onSend: (String) -> Unit,
    onToggleAsk: (Boolean) -> Unit,
    onApprove: (Boolean) -> Unit,
    onInstall: () -> Unit,
    onExport: () -> Unit,
    onStop: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var showAskMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, logs.size) {
        if (messages.isNotEmpty() || logs.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(maxOf(0, messages.size + logs.size - 1)) }
        }
    }

    val subtitle = when (state) {
        is AgentState.Idle -> "جاهز"
        is AgentState.Running -> "${state.agent.arabicName}: ${state.task}"
        is AgentState.Done -> "اكتمل ✓"
        is AgentState.Failed -> "توقّف بخطأ"
    }

    Column(Modifier.fillMaxSize().background(Paper)) {
        TopBar(
            title = app?.label ?: "ADB Remote",
            subtitle = subtitle,
            onBack = onBack,
            leftAction = "الكود",
            onLeftAction = onCode,
        )

        if (messages.isEmpty() && logs.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                RobotAvatar(AgentRole.ASSISTANT, size = 124.dp, happy = true)
                Spacer(Modifier.height(24.dp))
                Text(
                    "كيف أساعدك في ${app?.label ?: "ADB Remote"}؟",
                    fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Ink,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "اكتب طلبك بكلامك العادي، وأنا أبحث وأعدل وأراجع.",
                    fontSize = 15.sp, color = Muted, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(32.dp))
                SUGGESTIONS.forEach { suggestion ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, Line, RoundedCornerShape(22.dp))
                            .background(Color.White)
                            .clickable {
                                if (app != null) onSend(suggestion)
                            }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(suggestion, color = Ink, fontSize = 15.sp, textAlign = TextAlign.Center)
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (app != null) {
                    stickyHeader {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Paper)
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf(AgentRole.ASSISTANT, AgentRole.RESEARCHER, AgentRole.PROGRAMMER, AgentRole.REVIEWER)
                                .forEach { role ->
                                    val active = state is AgentState.Running && state.agent == role
                                    Box(
                                        Modifier
                                            .padding(horizontal = 3.dp)
                                            .clip(CircleShape)
                                            .border(if (active) 2.dp else 1.dp,
                                                if (active) agentColor(role) else Line, CircleShape)
                                    ) { RobotAvatar(role, size = 40.dp) }
                                }
                        }
                    }
                }
                items(messages, key = { "m_${it.timestamp}_${it.hashCode()}" }) { msg ->
                    MessageBubble(msg)
                }
                items(logs, key = { "l_${it.timestamp}_${it.hashCode()}" }) { log ->
                    LogRow(log)
                }
                if (state is AgentState.Failed) {
                    item {
                        Box(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFFFFE8E8)).padding(14.dp)
                        ) {
                            Text("⚠ ${state.error}", color = Color(0xFFB42318), fontSize = 14.sp)
                        }
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }

        if (builtApkPath != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActionChip("تثبيت APK", Icons.Filled.CheckCircle, onInstall, Modifier.weight(1f))
                ActionChip("حفظ في Downloads", Icons.Filled.Download, onExport, Modifier.weight(1f))
            }
        }

        // Composer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(28.dp))
                .border(1.dp, Line, RoundedCornerShape(28.dp))
                .background(Color.White)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.TextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("اكتب ما تريده...", color = Muted) },
                    modifier = Modifier.weight(1f),
                    maxLines = 4,
                    colors = androidx.compose.material3.TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedTextColor = Ink,
                        unfocusedTextColor = Ink,
                        cursorColor = Green,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (input.isNotBlank() && state !is AgentState.Running) Green else Color(0xFFEDECE4))
                        .clickable(enabled = input.isNotBlank() && state !is AgentState.Running) {
                            onSend(input.trim())
                            input = ""
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "إرسال", tint = Color.White,
                        modifier = Modifier.rotate(0f))
                }
            }
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAskMenu = !showAskMenu }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (askBeforeEdit) "يسألني قبل التعديل ▾" else "تنفيذ تلقائي بدون سؤال ▾",
                        color = Muted, fontSize = 13.sp,
                    )
                }
                if (showAskMenu) {
                    androidx.compose.material3.DropdownMenu(
                        expanded = true,
                        onDismissRequest = { showAskMenu = false },
                        modifier = Modifier.background(Color.White),
                    ) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("تنفيذ تلقائي بدون سؤال") },
                            onClick = { onToggleAsk(false); showAskMenu = false },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("يسألني قبل التعديل") },
                            onClick = { onToggleAsk(true); showAskMenu = false },
                        )
                    }
                }
            }
        }
    }

    if (approvalRequest != null) {
        AlertDialog(
            onDismissRequest = { onApprove(false) },
            title = { Text("تأكيد التعديل") },
            text = { Text("هل تسمح للفريق بـ $approvalRequest ؟") },
            confirmButton = { TextButton(onClick = { onApprove(true) }) { Text("موافق", color = Green) } },
            dismissButton = { TextButton(onClick = { onApprove(false) }) { Text("إلغاء", color = Muted) } },
            containerColor = Color.White,
        )
    }
}

@Composable
private fun MessageBubble(msg: UiMessage) {
    val isUser = msg.role == MessageRole.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.Start else Arrangement.End,
        verticalAlignment = Alignment.Top,
    ) {
        if (!isUser && msg.agent != null) {
            RobotAvatar(msg.agent, size = 34.dp)
            Spacer(Modifier.width(6.dp))
        }
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    when {
                        isUser -> Color(0xFF1A1A1A)
                        msg.role == MessageRole.SYSTEM -> Color(0xFFFFF0E0)
                        else -> Color.White
                    }
                )
                .border(1.dp, if (isUser) Color.Transparent else Line, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                msg.text,
                color = if (isUser) Color.White else Ink,
                fontSize = 14.sp,
                lineHeight = 21.sp,
            )
        }
    }
}

@Composable
private fun LogRow(log: AgentLog) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (log.isError) Color(0xFFFFEBEB) else Color.White.copy(alpha = 0.75f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(
            if (log.isError) Color(0xFFE5484D) else agentColor(log.agent)
        ))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text("${log.agent.arabicName}${if (log.tool != null) " · ${log.tool}" else ""}",
                fontSize = 11.sp, fontWeight = FontWeight.Bold, color = agentColor(log.agent))
            Text(log.message, fontSize = 12.sp, color = if (log.isError) Color(0xFFB42318) else Muted, maxLines = 3)
        }
    }
}

@Composable
private fun ActionChip(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Green)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
