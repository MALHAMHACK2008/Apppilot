package com.apppilot.ai.ui

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.apppilot.ai.data.AiClient
import com.apppilot.ai.data.AiProvider
import com.apppilot.ai.data.AiSettings
import com.apppilot.ai.data.AppScanner
import com.apppilot.ai.data.AppSource
import com.apppilot.ai.data.ChatMessage
import com.apppilot.ai.data.ChatRole
import com.apppilot.ai.data.SelectedAppInfo
import com.apppilot.ai.data.SettingsStore
import com.apppilot.ai.service.AppPilotAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsStore = remember { SettingsStore(context) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var settings by remember { mutableStateOf(settingsStore.load()) }
    var installedApps by remember { mutableStateOf<List<SelectedAppInfo>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedApp by remember { mutableStateOf<SelectedAppInfo?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isLoadingApps by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }
    val chatMessages = remember { mutableStateListOf<ChatMessage>() }

    LaunchedEffect(Unit) {
        isLoadingApps = true
        installedApps = withContext(Dispatchers.IO) {
            AppScanner.listInstalledApps(context)
        }
        isLoadingApps = false
    }

    fun startAiForApp(app: SelectedAppInfo) {
        selectedApp = app
        chatMessages.clear()
        selectedTab = 1
        statusMessage = null
        isSending = true
        scope.launch {
            val snapshot = if (AppPilotAccessibilityService.lastPackageName == app.packageName) {
                AppPilotAccessibilityService.lastScreenSnapshot
            } else {
                ""
            }
            val result = AiClient.askAssistant(
                settings = settings,
                app = app,
                screenSnapshot = snapshot,
                history = emptyList()
            )
            result.onSuccess { reply ->
                chatMessages.add(ChatMessage(ChatRole.ASSISTANT, reply))
            }.onFailure { err ->
                chatMessages.add(
                    ChatMessage(
                        ChatRole.ASSISTANT,
                        "تعذّر الاتصال بالذكاء الاصطناعي: ${err.message}"
                    )
                )
            }
            isSending = false
        }
    }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val displayName = resolveDisplayName(context, uri)
            val parsed = withContext(Dispatchers.IO) {
                AppScanner.inspectApkFromUri(context, uri, displayName)
            }
            if (parsed != null) {
                startAiForApp(parsed)
            } else {
                statusMessage = "تعذّر قراءة ملف APK المحدد. تأكد أنه ملف APK صالح."
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = when (selectedTab) {
                                0 -> "اختيار التطبيق أو APK"
                                1 -> selectedApp?.name ?: "مساعد الذكاء الاصطناعي"
                                else -> "إعدادات API"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Apps, contentDescription = null) },
                        label = { Text("التطبيقات") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Chat, contentDescription = null) },
                        label = { Text("المساعد") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text("API") }
                    )
                }
            }
        ) { padding ->
            when (selectedTab) {
                0 -> AppsTab(
                    modifier = Modifier.padding(padding),
                    apps = installedApps,
                    isLoading = isLoadingApps,
                    searchQuery = searchQuery,
                    statusMessage = statusMessage,
                    onSearchChange = { searchQuery = it },
                    onPickApk = {
                        apkPickerLauncher.launch(
                            arrayOf(
                                "application/vnd.android.package-archive",
                                "application/octet-stream",
                                "*/*"
                            )
                        )
                    },
                    onSelectApp = { startAiForApp(it) }
                )

                1 -> AssistantTab(
                    modifier = Modifier.padding(padding),
                    selectedApp = selectedApp,
                    messages = chatMessages,
                    isSending = isSending,
                    onLaunchApp = {
                        val pkg = selectedApp?.packageName ?: return@AssistantTab
                        if (!AppScanner.launchInstalledApp(context, pkg)) {
                            statusMessage = "لا يمكن فتح هذا التطبيق مباشرة."
                        }
                    },
                    onSendMessage = { text ->
                        val app = selectedApp ?: return@AssistantTab
                        chatMessages.add(ChatMessage(ChatRole.USER, text))
                        isSending = true
                        scope.launch {
                            val snapshot = if (AppPilotAccessibilityService.lastPackageName == app.packageName) {
                                AppPilotAccessibilityService.lastScreenSnapshot
                            } else {
                                ""
                            }
                            val result = AiClient.askAssistant(
                                settings = settings,
                                app = app,
                                screenSnapshot = snapshot,
                                history = chatMessages.toList()
                            )
                            result.onSuccess { reply ->
                                chatMessages.add(ChatMessage(ChatRole.ASSISTANT, reply))
                            }.onFailure { err ->
                                chatMessages.add(
                                    ChatMessage(
                                        ChatRole.ASSISTANT,
                                        "حدث خطأ: ${err.message}"
                                    )
                                )
                            }
                            isSending = false
                        }
                    }
                )

                else -> SettingsTab(
                    modifier = Modifier.padding(padding),
                    initialSettings = settings,
                    onSave = { updated ->
                        settings = updated
                        settingsStore.save(updated)
                        statusMessage = "تم حفظ إعدادات API بنجاح."
                    },
                    onOpenAccessibilitySettings = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                )
            }
        }
    }
}

@Composable
private fun AppsTab(
    modifier: Modifier = Modifier,
    apps: List<SelectedAppInfo>,
    isLoading: Boolean,
    searchQuery: String,
    statusMessage: String?,
    onSearchChange: (String) -> Unit,
    onPickApk: () -> Unit,
    onSelectApp: (SelectedAppInfo) -> Unit
) {
    val filtered = remember(apps, searchQuery) {
        if (searchQuery.isBlank()) apps
        else apps.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.packageName.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Button(
            onClick = onPickApk,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.FolderOpen, contentDescription = null)
            Spacer(modifier = Modifier.padding(4.dp))
            Text("اختر ملف APK من مدير الملفات")
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            label = { Text("ابحث في التطبيقات المثبتة") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        if (!statusMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = statusMessage, color = MaterialTheme.colorScheme.error)
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (isLoading) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectApp(app) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = app.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${app.packageName} • v${app.versionName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantTab(
    modifier: Modifier = Modifier,
    selectedApp: SelectedAppInfo?,
    messages: List<ChatMessage>,
    isSending: Boolean,
    onLaunchApp: () -> Unit,
    onSendMessage: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        if (selectedApp == null) {
            Text(
                text = "اختر تطبيقاً مثبتاً أو ملف APK من تبويب التطبيقات أولاً ليبدأ الذكاء الاصطناعي بسؤالك ماذا تريد أن تفعل فيه.",
                style = MaterialTheme.typography.bodyLarge
            )
            return@Column
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(selectedApp.name, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (selectedApp.source == AppSource.INSTALLED) "تطبيق مثبت" else "ملف APK",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (selectedApp.source == AppSource.INSTALLED) {
                    OutlinedButton(onClick = onLaunchApp) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null)
                        Spacer(modifier = Modifier.padding(2.dp))
                        Text("فتح")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages) { msg ->
                val isUser = msg.role == ChatRole.USER
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isUser) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (isUser) "أنت" else "الذكاء الاصطناعي",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = msg.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (isSending) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("اكتب شو بدك تعمل في التطبيق...") },
                modifier = Modifier.weight(1f),
                maxLines = 3
            )
            IconButton(
                onClick = {
                    val trimmed = input.trim()
                    if (trimmed.isNotEmpty() && !isSending) {
                        input = ""
                        onSendMessage(trimmed)
                    }
                }
            ) {
                Icon(Icons.Default.Send, contentDescription = "إرسال")
            }
        }
    }
}

@Composable
private fun SettingsTab(
    modifier: Modifier = Modifier,
    initialSettings: AiSettings,
    onSave: (AiSettings) -> Unit,
    onOpenAccessibilitySettings: () -> Unit
) {
    var provider by remember { mutableStateOf(initialSettings.provider) }
    var apiKey by remember { mutableStateOf(initialSettings.apiKey) }
    var model by remember { mutableStateOf(initialSettings.model) }
    var baseUrl by remember { mutableStateOf(initialSettings.baseUrl) }
    var savedNotice by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("اختر مزوّد الذكاء الاصطناعي:", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AiProvider.entries.forEach { item ->
                FilterChip(
                    selected = provider == item,
                    onClick = {
                        provider = item
                        model = item.defaultModel
                        baseUrl = item.defaultBaseUrl
                        savedNotice = false
                    },
                    label = { Text(item.label) }
                )
            }
        }

        OutlinedTextField(
            value = apiKey,
            onValueChange = {
                apiKey = it
                savedNotice = false
            },
            label = { Text("مفتاح API Key") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = model,
            onValueChange = {
                model = it
                savedNotice = false
            },
            label = { Text("اسم النموذج (Model)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = baseUrl,
            onValueChange = {
                baseUrl = it
                savedNotice = false
            },
            label = { Text("رابط الخادم (Base URL)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                onSave(
                    AiSettings(
                        provider = provider,
                        apiKey = apiKey,
                        model = model,
                        baseUrl = baseUrl
                    )
                )
                savedNotice = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("حفظ الإعدادات")
        }

        if (savedNotice) {
            Text(
                text = "تم الحفظ. ارجع لتبويب التطبيقات واختر التطبيق أو ملف APK.",
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = onOpenAccessibilitySettings,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("تفعيل خدمة قراءة الشاشة (اختياري)")
        }
        Text(
            text = "الحالة الحالية لخدمة إمكانية الوصول: ${if (AppPilotAccessibilityService.isEnabled()) "مفعّلة" else "غير مفعّلة"}",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
}
