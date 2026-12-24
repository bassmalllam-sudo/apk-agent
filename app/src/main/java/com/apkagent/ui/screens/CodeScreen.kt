package com.apkagent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apkagent.apk.ApkWorkspace
import com.apkagent.ui.components.BigPillButton
import com.apkagent.ui.components.TopBar
import com.apkagent.ui.theme.Green
import com.apkagent.ui.theme.Ink
import com.apkagent.ui.theme.Line
import com.apkagent.ui.theme.Muted
import com.apkagent.ui.theme.Paper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CodeScreen(
    workspace: ApkWorkspace?,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var files by remember(workspace) { mutableStateOf<List<String>>(emptyList()) }
    var editing by remember(workspace) { mutableStateOf<String?>(null) }
    var content by remember(workspace) { mutableStateOf("") }
    var dirty by remember { mutableStateOf(false) }

    LaunchedEffect(workspace) {
        files = withContext(Dispatchers.IO) { workspace?.listFiles(10_000) ?: emptyList() }
    }

    LaunchedEffect(editing) {
        val path = editing
        if (path == null) return@LaunchedEffect
        content = withContext(Dispatchers.IO) { workspace?.readFile(path, 500_000) ?: "" }
        dirty = false
    }

    Column(Modifier.fillMaxSize().background(Paper)) {
        TopBar(
            title = "الكود",
            subtitle = workspace?.info?.packageName,
            onBack = {
                if (editing != null) editing = null else onBack()
            },
        )
        if (editing == null) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("ابحث في أسماء الملفات...", color = Muted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Line, unfocusedBorderColor = Line,
                    focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                    focusedTextColor = Ink, unfocusedTextColor = Ink, cursorColor = Green,
                ),
            )
            Spacer(Modifier.height(8.dp))
            val filtered = files.filter { query.isBlank() || it.contains(query, true) }
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
                items(filtered.take(3000), key = { it }) { path ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { editing = path }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(path, color = Ink, fontSize = 13.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(editing!!, color = Muted, fontSize = 13.sp, fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = { editing = null }) { Text("قائمة الملفات", color = Green, fontSize = 13.sp) }
            }
            OutlinedTextField(
                value = content,
                onValueChange = { content = it; dirty = true },
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
                shape = RoundedCornerShape(16.dp),
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Ink, lineHeight = 17.sp,
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Line, unfocusedBorderColor = Line,
                    focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                    cursorColor = Green,
                ),
            )
            if (dirty) {
                BigPillButton("حفظ التعديل", {
                    val path = editing ?: return@BigPillButton
                    val text = content
                    kotlinx.coroutines.GlobalScope.launch {
                        val res = withContext(Dispatchers.IO) {
                            workspace?.writeFile(path, text)?.fold(
                                onSuccess = { "تم حفظ $it" },
                                onFailure = { "خطأ: ${it.message}" },
                            )
                        }
                        withContext(Dispatchers.Main) {
                            dirty = false
                            onToast(res ?: "لا يوجد تطبيق مختار")
                        }
                    }
                }, dark = false, modifier = Modifier.height(52.dp).padding(horizontal = 14.dp, vertical = 6.dp))
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}
