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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apkagent.data.TargetApp
import com.apkagent.ui.components.BigPillButton
import com.apkagent.ui.components.TopBar
import com.apkagent.ui.theme.Green
import com.apkagent.ui.theme.Ink
import com.apkagent.ui.theme.Line
import com.apkagent.ui.theme.Muted
import com.apkagent.ui.theme.Paper

@Composable
fun AppPickerScreen(
    apps: List<TargetApp>,
    onBack: () -> Unit,
    onPick: (TargetApp) -> Unit,
    onImportApk: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var includeSystem by remember { mutableStateOf(false) }
    val filtered = apps.filter {
        (!includeSystem || it.isSystem) &&
            (query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true))
    }

    Column(Modifier.fillMaxSize().background(Paper)) {
        TopBar(title = "اختر تطبيقاً", subtitle = "من تطبيقات هاتفك أو ملف APK", onBack = onBack)
        Column(Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("ابحث باسم التطبيق أو الحزمة", color = Muted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Line, unfocusedBorderColor = Line,
                    focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                    focusedTextColor = Ink, unfocusedTextColor = Ink, cursorColor = Green,
                ),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = includeSystem, onCheckedChange = { includeSystem = it })
                Text("إظهار تطبيقات النظام", color = Muted, fontSize = 14.sp)
            }
            Spacer(Modifier.height(8.dp))
            BigPillButton("+ استيراد ملف APK من الجهاز", onImportApk, dark = false, modifier = Modifier.height(52.dp))
            Spacer(Modifier.height(10.dp))
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filtered, key = { it.packageName + it.apkPath }) { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .clickable { onPick(app) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Green.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(app.label.take(1), color = Green, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.label, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                        Text(app.packageName, color = Muted, fontSize = 12.sp, maxLines = 1)
                    }
                    Text("تفكيك ←", color = Green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
