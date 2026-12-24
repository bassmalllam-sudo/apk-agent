package com.apkagent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.apkagent.data.ProviderConfig
import com.apkagent.ui.components.SectionCard
import com.apkagent.ui.components.TopBar
import com.apkagent.ui.theme.Green
import com.apkagent.ui.theme.GreenSoft
import com.apkagent.ui.theme.Ink
import com.apkagent.ui.theme.Line
import com.apkagent.ui.theme.Muted
import com.apkagent.ui.theme.Paper

@Composable
fun ProviderScreen(
    config: ProviderConfig,
    onBack: () -> Unit,
    onSave: (ProviderConfig) -> Unit,
    onTest: suspend (ProviderConfig) -> Result<String>,
    onToast: (String) -> Unit,
) {
    var baseUrl by remember(config.baseUrl) { mutableStateOf(config.baseUrl) }
    var apiKey by remember(config.apiKey) { mutableStateOf(config.apiKey) }
    var model by remember(config.model) { mutableStateOf(config.model) }
    var showKey by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }

    val current = ProviderConfig(baseUrl, apiKey, model, config.enabled)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Paper)
            .verticalScroll(rememberScrollState()),
    ) {
        TopBar(title = "مزود الذكاء الاصطناعي", subtitle = "أي مزود متوافق مع OpenAI", onBack = onBack)
        Spacer(Modifier.height(14.dp))
        Column(Modifier.padding(horizontal = 18.dp)) {
            SectionCard {
                RowCentered {
                    Text("مزود APK Agent", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "رصيد بالنقاط ومهارات متخصصة",
                    fontSize = 14.sp, color = Muted,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(14.dp))
            SectionCard {
                RowCentered {
                    Text("مزود خاص", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(GreenSoft).padding(horizontal = 10.dp, vertical = 3.dp)
                    ) { Text("مفعل", color = Green, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                }
                Spacer(Modifier.height(18.dp))
                Field("Base URL", baseUrl, { baseUrl = it }, KeyboardType.Uri)
                Spacer(Modifier.height(14.dp))
                Field(
                    "API Key", apiKey, { apiKey = it }, KeyboardType.Text,
                    password = !showKey,
                    trailing = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = null, tint = Muted)
                        }
                    },
                )
                Spacer(Modifier.height(14.dp))
                Field("اسم الموديل", model, { model = it })
                Spacer(Modifier.height(14.dp))
                Text(
                    "المفتاح يُخزن مشفراً على هاتفك. الأجزاء التي يقرأها الـ Agent من التطبيق تُرسل إلى هذا المزود.",
                    fontSize = 13.sp, color = Muted, textAlign = TextAlign.Center, lineHeight = 20.sp,
                )
            }
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Green)
                    .clickable { onSave(current) },
                contentAlignment = Alignment.Center,
            ) { Text("حفظ", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(27.dp))
                    .border(1.dp, Line, RoundedCornerShape(27.dp))
                    .background(Color.White)
                    .clickable(enabled = !testing) {
                        testing = true
                        val scope = rememberCoroutineScope()
                        scope.launch {
                            onTest(current)
                                .onSuccess { onToast(it) }
                                .onFailure { onToast("فشل الاتصال: ${it.message}") }
                            testing = false
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (testing) "جارٍ الاختبار..." else "اختبار الاتصال", color = Green, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun RowCentered(content: @Composable RowScope.() -> Unit) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, color = Muted, fontSize = 13.sp) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = trailing,
        shape = RoundedCornerShape(20.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Line,
            unfocusedBorderColor = Line,
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
            focusedTextColor = Ink,
            unfocusedTextColor = Ink,
            focusedLabelColor = Muted,
            unfocusedLabelColor = Muted,
            cursorColor = Green,
        ),
    )
}
