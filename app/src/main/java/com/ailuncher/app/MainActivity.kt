package com.ailuncher.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor

private data class AppEntry(val title: String, val packageName: String, val icon: Bitmap)
private data class ThemePreset(val name: String, val colors: List<Color>, val accent: Color)

class MainActivity : FragmentActivity() {
    private val prefs by lazy { getSharedPreferences("ai_luncher_v3", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AiLauncherV3(
                loadApps = { installedApps() },
                launchApp = { packageName ->
                    val locked = prefs.getStringSet("locked_apps", emptySet()).orEmpty()
                    if (packageName in locked) authenticate {
                        packageManager.getLaunchIntentForPackage(packageName)?.let(::startActivity)
                    } else {
                        packageManager.getLaunchIntentForPackage(packageName)?.let(::startActivity)
                    }
                },
                hiddenPackages = prefs.getStringSet("hidden_apps", emptySet()).orEmpty(),
                saveHidden = { prefs.edit().putStringSet("hidden_apps", it.toSet()).apply() },
                lockedPackages = prefs.getStringSet("locked_apps", emptySet()).orEmpty(),
                saveLocked = { prefs.edit().putStringSet("locked_apps", it.toSet()).apply() },
                exportBackup = { exportSettings() }
            )
        }
    }

    private fun authenticate(onSuccess: () -> Unit) {
        val executor: Executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Ai luncher")
            .setSubtitle("تحقق من هويتك لفتح التطبيق")
            .setNegativeButtonText("إلغاء")
            .build()
        prompt.authenticate(info)
    }

    private fun exportSettings() {
        val json = JSONObject()
            .put("app", "Ai luncher")
            .put("version", "3.0.0")
            .put("theme", prefs.getInt("theme", 0))
            .put("dark", prefs.getBoolean("dark", true))
            .put("columns", prefs.getInt("columns", 4))
            .put("hidden_apps", org.json.JSONArray(prefs.getStringSet("hidden_apps", emptySet()).orEmpty()))
            .put("locked_apps", org.json.JSONArray(prefs.getStringSet("locked_apps", emptySet()).orEmpty()))
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "Ai luncher settings backup")
            putExtra(Intent.EXTRA_TEXT, json.toString(2))
        }
        startActivity(Intent.createChooser(send, "تصدير نسخة الإعدادات"))
    }

    private fun installedApps(): List<AppEntry> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { item ->
                val title = item.loadLabel(packageManager)?.toString() ?: return@mapNotNull null
                AppEntry(title, item.activityInfo.packageName, item.loadIcon(packageManager).toBitmap())
            }
            .distinctBy { it.packageName }
            .sortedBy { it.title.lowercase(Locale.getDefault()) }
    }
}

private fun Drawable.toBitmap(): Bitmap {
    val w = intrinsicWidth.coerceAtLeast(1)
    val h = intrinsicHeight.coerceAtLeast(1)
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
        val canvas = Canvas(it)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
    }
}

private val themes = listOf(
    ThemePreset("Nebula", listOf(Color(0xFF090B18), Color(0xFF21134A), Color(0xFF090B18)), Color(0xFF9B6BFF)),
    ThemePreset("Ocean", listOf(Color(0xFF061722), Color(0xFF063B55), Color(0xFF061722)), Color(0xFF20C9E8)),
    ThemePreset("Sunset", listOf(Color(0xFF21101A), Color(0xFF642C36), Color(0xFF21101A)), Color(0xFFFFA94D)),
    ThemePreset("Rose", listOf(Color(0xFF1C0B20), Color(0xFF512044), Color(0xFF1C0B20)), Color(0xFFFF5E9D))
)

@Composable
private fun AiLauncherV3(
    loadApps: () -> List<AppEntry>,
    launchApp: (String) -> Unit,
    hiddenPackages: Set<String>,
    saveHidden: (Set<String>) -> Unit,
    lockedPackages: Set<String>,
    saveLocked: (Set<String>) -> Unit,
    exportBackup: () -> Unit
) {
    var apps by remember { mutableStateOf(emptyList<AppEntry>()) }
    var screen by remember { mutableStateOf("home") }
    var search by remember { mutableStateOf("") }
    var dark by remember { mutableStateOf(true) }
    var themeIndex by remember { mutableIntStateOf(0) }
    var columns by remember { mutableIntStateOf(4) }
    var showClock by remember { mutableStateOf(true) }
    var showWeather by remember { mutableStateOf(true) }
    var compactLabels by remember { mutableStateOf(false) }
    var assistantAnswer by remember { mutableStateOf("") }
    var settingsTab by remember { mutableStateOf("appearance") }
    val context = LocalContext.current
    val settingsPrefs = remember { context.getSharedPreferences("ai_luncher_v3", Context.MODE_PRIVATE) }

    LaunchedEffect(dark, themeIndex, columns, showClock, showWeather, compactLabels) {
        settingsPrefs.edit()
            .putBoolean("dark", dark)
            .putInt("theme", themeIndex)
            .putInt("columns", columns)
            .putBoolean("show_clock", showClock)
            .putBoolean("show_weather", showWeather)
            .putBoolean("compact_labels", compactLabels)
            .apply()
    }

    LaunchedEffect(Unit) { apps = loadApps() }
    val theme = themes[themeIndex]
    val accent = theme.accent
    val bg = if (dark) theme.colors.first() else Color(0xFFF1F2FA)
    val fg = if (dark) Color.White else Color(0xFF17182A)
    val muted = if (dark) Color(0xFFB7B9D0) else Color(0xFF666981)
    val visibleApps = apps.filter { it.packageName !in hiddenPackages }
    val filtered = visibleApps.filter { it.title.contains(search, true) || it.packageName.contains(search, true) }

    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = accent) else lightColorScheme(primary = accent)) {
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(if (dark) theme.colors else listOf(bg, Color(0xFFE0E4FF), bg)))
                .pointerInput(screen) {
                    detectHorizontalDragGestures(onHorizontalDrag = { _, drag ->
                        if (kotlin.math.abs(drag) > 18) {
                            if (drag < 0 && screen == "home") screen = "apps"
                            if (drag > 0 && screen == "apps") screen = "home"
                        }
                    })
                }
                .pointerInput(screen) {
                    detectTapGestures(onDoubleTap = { if (screen == "home") screen = "settings" })
                }
        ) {
            AnimatedGlow(accent)
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Ai luncher", color = fg, fontWeight = FontWeight.Black, fontSize = 20.sp)
                        Text("SMART • BEAUTIFUL • FAST", color = muted, fontSize = 9.sp, letterSpacing = 1.5.sp)
                    }
                    IconButton(onClick = { screen = "assistant"; search = ""; assistantAnswer = "" }) {
                        Icon(Icons.Default.AutoAwesome, "المساعد الذكي", tint = accent)
                    }
                    IconButton(onClick = { screen = "settings" }) { Icon(Icons.Default.Settings, "الإعدادات", tint = fg) }
                }

                AnimatedContent(targetState = screen, transitionSpec = {
                    (fadeIn(tween(220)) togetherWith fadeOut(tween(160)))
                }, label = "launcher-pages") { page ->
                    when (page) {
                        "settings" -> SettingsV3(
                            fg, muted, accent, dark, { dark = it },
                            themeIndex, { themeIndex = it }, columns, { columns = it },
                            showClock, { showClock = it }, showWeather, { showWeather = it },
                            compactLabels, { compactLabels = it }, apps,
                            hiddenPackages, saveHidden, lockedPackages, saveLocked,
                            exportBackup, { screen = "home" }, { screen = "themes" }
                        )
                        "themes" -> ThemesScreen(fg, muted, themeIndex, { themeIndex = it }, { screen = "settings" })
                        "assistant" -> AssistantScreen(
                            fg, muted, accent, search, { search = it }, assistantAnswer,
                            { q ->
                                val matches = apps.filter { it.packageName !in hiddenPackages && it.title.contains(q, true) }
                                assistantAnswer = when {
                                    q.isBlank() -> "اكتب اسم التطبيق الذي تريد فتحه."
                                    matches.isEmpty() -> "لم أجد تطبيقًا بهذا الاسم. جرّب كلمة أخرى."
                                    matches.size == 1 -> "وجدت ${matches.first().title}. اضغط عليه لفتحه."
                                    else -> "وجدت ${matches.size} تطبيقات مطابقة. اختر التطبيق المطلوب."
                                }
                            }, filtered, launchApp, { screen = "home" }
                        )
                        "apps" -> AppsScreen(fg, accent, filtered, search, { search = it }, compactLabels, launchApp, { screen = "home" })
                        else -> HomeScreen(
                            fg, muted, accent, showClock, showWeather, visibleApps.take(8),
                            compactLabels, columns, launchApp,
                            { screen = "apps"; search = "" },
                            { screen = "assistant"; search = ""; assistantAnswer = "" },
                            { screen = "settings" }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.AnimatedGlow(accent: Color) {
    val transition = rememberInfiniteTransition(label = "ambient")
    val alpha by transition.animateFloat(0.10f, 0.28f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "glow")
    Box(Modifier.align(Alignment.TopEnd).size(230.dp).offset(75.dp, (-65).dp).background(accent.copy(alpha = alpha), CircleShape).blur(75.dp))
    Box(Modifier.align(Alignment.BottomStart).size(210.dp).offset((-75).dp, 65.dp).background(Color(0x5530B7E8), CircleShape).blur(75.dp))
}

@Composable
private fun HomeScreen(
    fg: Color, muted: Color, accent: Color, showClock: Boolean, showWeather: Boolean,
    apps: List<AppEntry>, compact: Boolean, columns: Int, launch: (String) -> Unit,
    openApps: () -> Unit, openAssistant: () -> Unit, openSettings: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        if (showClock) {
            Spacer(Modifier.height(18.dp))
            Text(SimpleDateFormat("EEEE، d MMMM", Locale("ar")).format(Date()), color = muted, fontSize = 14.sp)
            Text(SimpleDateFormat("hh:mm", Locale.getDefault()).format(Date()), color = fg, fontSize = 62.sp, fontWeight = FontWeight.ExtraLight)
        }
        Spacer(Modifier.height(14.dp))
        if (showWeather) {
            GlassPanel(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("بطاقة الطقس", color = muted, fontSize = 12.sp)
                        Text("أضف مزود طقس مباشر", color = fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text("هذه البطاقة تجريبية ولا تعرض قياسات حية", color = muted, fontSize = 10.sp)
                    }
                    Icon(Icons.Default.WbSunny, null, tint = Color(0xFFFFC857), modifier = Modifier.size(36.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("تطبيقاتك", color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = openApps) { Text("كل التطبيقات") }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns), modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(17.dp)
        ) {
            items(apps, key = { it.packageName }) { app -> AppIconV3(app, fg, compact, launch) }
        }
        GlassPanel(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Dock(Icons.Default.Phone, "الهاتف", Color(0xFF37D69A)) { openAssistant() }
                Dock(Icons.Default.GridView, "التطبيقات", accent, openApps)
                Dock(Icons.Default.AutoAwesome, "AI", Color(0xFF20C9E8), openAssistant)
                Dock(Icons.Default.Settings, "الإعدادات", Color(0xFFFFB45C), openSettings)
            }
        }
        Text("اسحب لليسار للتطبيقات • انقر مرتين للإعدادات", color = muted, fontSize = 9.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center)
    }
}

@Composable
private fun AppsScreen(
    fg: Color, accent: Color, apps: List<AppEntry>, search: String, setSearch: (String) -> Unit,
    compact: Boolean, launch: (String) -> Unit, back: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("درج التطبيقات", color = fg, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = back) { Text("الرئيسية") }
        }
        OutlinedTextField(search, setSearch, Modifier.fillMaxWidth(),
            placeholder = { Text("ابحث بالاسم أو اسم الحزمة") },
            leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = RoundedCornerShape(18.dp))
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(GridCells.Fixed(4), contentPadding = PaddingValues(bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items(apps, key = { it.packageName }) { AppIconV3(it, fg, compact, launch) }
        }
    }
}

@Composable
private fun AssistantScreen(
    fg: Color, muted: Color, accent: Color, query: String, setQuery: (String) -> Unit,
    answer: String, submit: (String) -> Unit, results: List<AppEntry>, launch: (String) -> Unit, back: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("المساعد الذكي", color = fg, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = back) { Text("رجوع") }
        }
        GlassPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Icon(Icons.Default.AutoAwesome, null, tint = accent, modifier = Modifier.size(34.dp))
                Text("ابحث عن تطبيقك بلغتك", color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("مساعد محلي يبحث في أسماء التطبيقات المثبتة؛ لا يحتاج إلى اتصال أو يرسل بياناتك.", color = muted, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(query, setQuery, Modifier.fillMaxWidth(),
            placeholder = { Text("مثلاً: افتح الكاميرا") }, singleLine = true,
            trailingIcon = { IconButton(onClick = { submit(query) }) { Icon(Icons.Default.Send, null) } })
        Button(onClick = { submit(query) }, Modifier.fillMaxWidth()) { Text("بحث ذكي") }
        if (answer.isNotBlank()) Text(answer, color = fg, modifier = Modifier.padding(vertical = 10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results.take(8)) { app ->
                Row(Modifier.fillMaxWidth().clickable { launch(app.packageName) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(app.icon.asImageBitmap(), null, Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)))
                    Text(app.title, color = fg, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun ThemesScreen(fg: Color, muted: Color, selected: Int, select: (Int) -> Unit, back: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("متجر الثيمات", color = fg, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = back) { Text("رجوع") }
        }
        Text("ثيمات محلية مجانية — اختر المظهر لتطبيقه فوراً.", color = muted, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        themes.forEachIndexed { index, theme ->
            GlassPanel(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Row(Modifier.fillMaxWidth().clickable { select(index) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(66.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(theme.colors)))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(theme.name, color = fg, fontWeight = FontWeight.Bold)
                        Text(if (index == selected) "الثيم الحالي" else "اضغط للتطبيق", color = muted, fontSize = 11.sp)
                    }
                    if (index == selected) Icon(Icons.Default.CheckCircle, null, tint = theme.accent)
                }
            }
        }
        Text("حزم الأيقونات الخارجية والخلفيات الحية غير مفعّلة في هذه النسخة.", color = muted, fontSize = 11.sp)
    }
}

@Composable
private fun SettingsV3(
    fg: Color, muted: Color, accent: Color, dark: Boolean, setDark: (Boolean) -> Unit,
    themeIndex: Int, setTheme: (Int) -> Unit, columns: Int, setColumns: (Int) -> Unit,
    clock: Boolean, setClock: (Boolean) -> Unit, weather: Boolean, setWeather: (Boolean) -> Unit,
    compact: Boolean, setCompact: (Boolean) -> Unit, apps: List<AppEntry>,
    hidden: Set<String>, saveHidden: (Set<String>) -> Unit, locked: Set<String>, saveLocked: (Set<String>) -> Unit,
    backup: () -> Unit, back: () -> Unit, openThemes: () -> Unit
) {
    var management by remember { mutableStateOf("hidden") }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("الإعدادات • الإصدار 3.0", color = fg, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = back) { Text("رجوع") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("المظهر والثيمات", color = fg, fontWeight = FontWeight.Bold)
                        SettingSwitch("الوضع الداكن", "تغيير سطوع وألوان الواجهة", dark, setDark, fg, muted)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("الثيم الحالي: ${themes[themeIndex].name}", color = muted, modifier = Modifier.weight(1f))
                            TextButton(onClick = openThemes) { Text("متجر الثيمات") }
                        }
                    }
                }
            }
            item {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("الشاشة الرئيسية", color = fg, fontWeight = FontWeight.Bold)
                        SettingSwitch("إظهار الساعة", "الساعة والتاريخ", clock, setClock, fg, muted)
                        SettingSwitch("بطاقة الطقس التجريبية", "واجهة غير مرتبطة ببيانات مباشرة", weather, setWeather, fg, muted)
                        SettingSwitch("أسماء مختصرة", "إخفاء أسماء التطبيقات", compact, setCompact, fg, muted)
                        Text("أعمدة التطبيقات", color = muted, fontSize = 12.sp)
                        Row { listOf(3, 4, 5).forEach { n -> FilterChip(columns == n, { setColumns(n) }, label = { Text("$n") }, modifier = Modifier.padding(end = 6.dp)) } }
                    }
                }
            }
            item {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("إخفاء التطبيقات وقفلها", color = fg, fontWeight = FontWeight.Bold)
                        Text("اختر التطبيقات. القفل يستخدم مصادقة Android الحيوية عند تشغيل التطبيق.", color = muted, fontSize = 11.sp)
                        Row {
                            FilterChip(management == "hidden", { management = "hidden" }, label = { Text("إخفاء") }, modifier = Modifier.padding(end = 8.dp))
                            FilterChip(management == "locked", { management = "locked" }, label = { Text("قفل بالبصمة") })
                        }
                    }
                }
            }
            items(apps, key = { "manage-${it.packageName}" }) { app ->
                val selected = if (management == "hidden") app.packageName in hidden else app.packageName in locked
                Row(Modifier.fillMaxWidth().clickable {
                    if (management == "hidden") saveHidden(if (selected) hidden - app.packageName else hidden + app.packageName)
                    else saveLocked(if (selected) locked - app.packageName else locked + app.packageName)
                }.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(app.icon.asImageBitmap(), null, Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)))
                    Text(app.title, color = fg, modifier = Modifier.weight(1f).padding(start = 10.dp), fontSize = 13.sp)
                    Checkbox(selected, onCheckedChange = {
                        if (management == "hidden") saveHidden(if (it) hidden + app.packageName else hidden - app.packageName)
                        else saveLocked(if (it) locked + app.packageName else locked - app.packageName)
                    })
                }
            }
            item {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("النسخ الاحتياطي", color = fg, fontWeight = FontWeight.Bold)
                        Text("تصدير الثيم وإعدادات الشبكة وقائمة الإخفاء والقفل كملف نصي JSON عبر المشاركة.", color = muted, fontSize = 11.sp)
                        Button(onClick = backup, Modifier.fillMaxWidth()) { Icon(Icons.Default.Backup, null); Spacer(Modifier.width(8.dp)); Text("تصدير نسخة احتياطية") }
                    }
                }
            }
            item {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("حول Ai luncher", color = fg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("الإصدار 3.0.0", color = accent)
                        Text("المطور: khader abo salha", color = fg)
                        Text("البريد: mankhader@gmail.com", color = fg)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, fg: Color, muted: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = fg, fontSize = 13.sp)
            Text(subtitle, color = muted, fontSize = 10.sp)
        }
        Switch(checked, onChange)
    }
}

@Composable
private fun AppIconV3(app: AppEntry, fg: Color, compact: Boolean, launch: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().clickable { launch(app.packageName) }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(58.dp).shadow(13.dp, RoundedCornerShape(19.dp))
            .background(Brush.linearGradient(listOf(Color(0x665E5E9C), Color(0x223A3A60))), RoundedCornerShape(19.dp))
            .border(1.dp, Color.White.copy(alpha = .22f), RoundedCornerShape(19.dp)).padding(5.dp)) {
            Image(app.icon.asImageBitmap(), app.title, Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)))
        }
        if (!compact) {
            Spacer(Modifier.height(6.dp))
            Text(app.title, color = fg, fontSize = 10.sp, maxLines = 1, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Dock(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, click: () -> Unit) {
    Column(Modifier.clickable(onClick = click), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(46.dp).shadow(10.dp, RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(tint.copy(alpha = .38f), Color(0x33252A50))), RoundedCornerShape(16.dp))
            .border(1.dp, tint.copy(alpha = .55f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(23.dp))
        }
        Text(label, color = Color(0xFFBFC2D8), fontSize = 9.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun GlassPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.shadow(16.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(Color(0x443F4B82), Color(0x221A1D38), Color(0x554F3B83))))
        .border(1.dp, Brush.linearGradient(listOf(Color(0x88FFFFFF), Color(0x224EBAFF))), RoundedCornerShape(24.dp))) { content() }
}
