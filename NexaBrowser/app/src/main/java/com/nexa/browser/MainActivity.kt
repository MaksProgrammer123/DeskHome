package com.nexa.browser

import android.app.Activity
import android.app.DownloadManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.key
import java.net.URLEncoder

private val engines = listOf(
    "Google" to "https://www.google.com/search?q=",
    "Bing" to "https://www.bing.com/search?q=",
    "DuckDuckGo" to "https://duckduckgo.com/?q=",
    "Yahoo" to "https://search.yahoo.com/search?p=",
    "Ecosia" to "https://www.ecosia.org/search?q=",
    "Brave Search" to "https://search.brave.com/search?q=",
    "Startpage" to "https://www.startpage.com/sp/search?query=",
    "Qwant" to "https://www.qwant.com/?q="
)

private data class BrowserTab(val id: Int, val title: String = "Nowa karta", val url: String = "")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NexaBrowserApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NexaBrowserApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("nexa_browser", Context.MODE_PRIVATE) }
    var engine by remember { mutableStateOf(prefs.getString("engine", "Google") ?: "Google") }
    var dark by remember { mutableStateOf(prefs.getBoolean("dark", false)) }
    var desktop by remember { mutableStateOf(prefs.getBoolean("desktop", false)) }
    var configured by remember { mutableStateOf(prefs.getBoolean("configured", false)) }
    var showSetup by remember { mutableStateOf(!configured) }
    var activeSection by remember { mutableStateOf("Wyszukaj") }
    var address by remember { mutableStateOf("") }
    var nextTabId by remember { mutableIntStateOf(2) }
    var activeId by remember { mutableIntStateOf(1) }
    val tabs = remember { mutableStateListOf(BrowserTab(1)) }
    val bookmarks = remember { mutableStateListOf<String>().apply {
        addAll(prefs.getStringSet("bookmarks", emptySet()) ?: emptySet())
    } }
    val history = remember { mutableStateListOf<String>().apply {
        addAll(prefs.getString("history", "")?.split("\n")?.filter { it.isNotBlank() } ?: emptyList())
    } }
    val webViews = remember { mutableMapOf<Int, WebView>() }
    var isLoading by remember { mutableStateOf(false) }
    var pageTitle by remember { mutableStateOf("") }
    var showTabs by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    val activeTab = tabs.firstOrNull { it.id == activeId } ?: tabs.first()

    fun saveHistory(url: String) {
        if (url.startsWith("http")) {
            history.remove(url)
            history.add(0, url)
            while (history.size > 200) history.removeAt(history.lastIndex)
            prefs.edit().putString("history", history.joinToString("\n")).apply()
        }
    }

    fun openAddress(input: String) {
        val value = input.trim()
        if (value.isBlank()) return
        val target = when {
            value.startsWith("https://") || value.startsWith("http://") -> value
            value.matches(Regex("(?i)^[a-z0-9][a-z0-9.-]*\\.[a-z]{2,}(/.*)?$")) -> "https://$value"
            else -> {
                val base = engines.firstOrNull { it.first == engine }?.second ?: engines.first().second
                base + URLEncoder.encode(value, "UTF-8")
            }
        }
        val index = tabs.indexOfFirst { it.id == activeId }
        if (index >= 0) tabs[index] = tabs[index].copy(url = target, title = target)
        address = target
        activeSection = "Wyszukaj"
        webViews[activeId]?.loadUrl(target)
    }

    fun createTab(url: String = "") {
        val id = nextTabId++
        tabs.add(BrowserTab(id, url = url, title = if (url.isBlank()) "Nowa karta" else url))
        activeId = id
        address = url
        activeSection = "Wyszukaj"
    }

    fun closeTab(id: Int) {
        webViews.remove(id)?.let { it.stopLoading(); it.destroy() }
        tabs.removeAll { it.id == id }
        if (tabs.isEmpty()) createTab() else if (activeId == id) {
            activeId = tabs.last().id
            address = tabs.last().url
        }
    }

    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFFA9B8FF), secondary = Color(0xFFB7C7E8),
        background = Color(0xFF11141B), surface = Color(0xFF1B202A),
        surfaceVariant = Color(0xFF252C38), onSurface = Color(0xFFE7EAF2)
    ) else lightColorScheme(
        primary = Color(0xFF425FC4), secondary = Color(0xFF526B9B),
        background = Color(0xFFF4F5F8), surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE9ECF3), onSurface = Color(0xFF1C2330)
    )

    MaterialTheme(colorScheme = scheme) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 4.dp) {
                    val destinations = listOf(
                        Triple("Wyszukaj", Icons.Outlined.Search, "Szukaj"),
                        Triple("Zakładki", Icons.Outlined.Bookmark, "Zakładki"),
                        Triple("Ustawienia", Icons.Outlined.Settings, "Ustawienia"),
                        Triple("Więcej", Icons.Outlined.MoreHoriz, "Więcej")
                    )
                    destinations.forEach { (id, icon, label) ->
                        NavigationBarItem(
                            selected = activeSection == id,
                            onClick = { activeSection = id },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(38.dp).background(Color(0xFF526DCE), RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center
                    ) { Text("N", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge) }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Nexa", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Browser", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { showTabs = true }) {
                        BadgedBox(badge = { Badge { Text(tabs.size.toString()) } }) {
                            Icon(Icons.Outlined.Tab, contentDescription = "Karty")
                        }
                    }
                    IconButton(onClick = {
                        val page = activeTab.url
                        if (page.startsWith("http") && !bookmarks.contains(page)) {
                            bookmarks.add(page)
                            prefs.edit().putStringSet("bookmarks", bookmarks.toSet()).apply()
                            Toast.makeText(context, "Dodano zakładkę", Toast.LENGTH_SHORT).show()
                        }
                    }) { Icon(Icons.Outlined.Bookmark, contentDescription = "Dodaj zakładkę") }
                }

                when (activeSection) {
                    "Wyszukaj" -> {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = address,
                                onValueChange = { address = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = RoundedCornerShape(22.dp),
                                placeholder = { Text("Wyszukaj lub wpisz adres") },
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { openAddress(address) }) {
                                        Icon(Icons.Outlined.OpenInBrowser, contentDescription = "Otwórz")
                                    }
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { openAddress(address) })
                            )
                            if (activeTab.url.isNotBlank()) {
                                IconButton(onClick = { webViews[activeId]?.reload() }) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = "Odśwież")
                                }
                            }
                        }
                        if (isLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 5.dp))
                        if (activeTab.url.isBlank()) {
                            LazyColumn(
                                Modifier.fillMaxSize().padding(horizontal = 22.dp),
                                contentPadding = PaddingValues(top = 34.dp, bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                item {
                                    Text("Witaj w Nexa", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                    Text("Internet w Twoim stylu.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                item {
                                    Text("Szybki dostęp", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        listOf("YouTube" to "youtube.com", "Wikipedia" to "wikipedia.org", "Reddit" to "reddit.com").forEach { (label, url) ->
                                            ElevatedCard(Modifier.weight(1f).clickable { openAddress(url) }) {
                                                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(label, fontWeight = FontWeight.Medium)
                                                }
                                            }
                                        }
                                    }
                                }
                                item {
                                    Text("Wybrana wyszukiwarka", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(engine, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        } else {
                            key(activeId) {
                                AndroidView(
                                    modifier = Modifier.fillMaxSize(),
                                    factory = { ctx ->
                                        webViews.getOrPut(activeId) {
                                            WebView(ctx).apply {
                                                settings.javaScriptEnabled = true
                                                settings.domStorageEnabled = true
                                                settings.loadWithOverviewMode = true
                                                settings.useWideViewPort = true
                                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                                settings.allowFileAccess = false
                                                settings.allowContentAccess = false
                                                if (Build.VERSION.SDK_INT >= 26) settings.safeBrowsingEnabled = true
                                                webViewClient = object : WebViewClient() {
                                                    override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                                        super.onPageStarted(view, url, favicon)
                                                        isLoading = true
                                                        if (!url.isNullOrBlank()) address = url
                                                    }
                                                    override fun onPageFinished(view: WebView, url: String?) {
                                                        super.onPageFinished(view, url)
                                                        isLoading = false
                                                        if (!url.isNullOrBlank()) {
                                                            address = url
                                                            pageTitle = view.title.orEmpty()
                                                            val index = tabs.indexOfFirst { it.id == activeId }
                                                            if (index >= 0) tabs[index] = tabs[index].copy(url = url, title = pageTitle.ifBlank { url })
                                                            saveHistory(url)
                                                        }
                                                    }
                                                    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
                                                        handler.cancel()
                                                    }
                                                }
                                                webChromeClient = WebChromeClient()
                                                setDownloadListener { url, userAgent, disposition, mime, _ ->
                                                    runCatching {
                                                        val request = DownloadManager.Request(Uri.parse(url))
                                                            .setMimeType(mime)
                                                            .addRequestHeader("User-Agent", userAgent)
                                                            .setTitle(URLUtil.guessFileName(url, disposition, mime))
                                                            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                                            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, URLUtil.guessFileName(url, disposition, mime))
                                                        (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                                                        Toast.makeText(context, "Rozpoczęto pobieranie", Toast.LENGTH_SHORT).show()
                                                    }.onFailure { Toast.makeText(context, "Nie udało się pobrać pliku", Toast.LENGTH_SHORT).show() }
                                                }
                                            }
                                        }.also { view ->
                                            if (activeTab.url.isNotBlank() && view.url != activeTab.url) view.loadUrl(activeTab.url)
                                            if (desktop) view.settings.userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                                        }
                                    }
                                )
                            }
                        }
                    }
                    "Zakładki" -> {
                        Column(Modifier.fillMaxSize().padding(20.dp)) {
                            Text("Twoje zakładki", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(16.dp))
                            if (bookmarks.isEmpty()) Text("Zapisane strony pojawią się tutaj.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(bookmarks.toList()) { url ->
                                    ElevatedCard {
                                        Row(Modifier.fillMaxWidth().clickable { createTab(url) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Outlined.Bookmark, contentDescription = null)
                                            Spacer(Modifier.width(12.dp))
                                            Text(url, Modifier.weight(1f), maxLines = 1)
                                            IconButton(onClick = {
                                                bookmarks.remove(url)
                                                prefs.edit().putStringSet("bookmarks", bookmarks.toSet()).apply()
                                            }) { Icon(Icons.Outlined.Close, contentDescription = "Usuń") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "Ustawienia" -> {
                        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            item { Text("Ustawienia", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
                            item {
                                ElevatedCard {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Wyszukiwarka", style = MaterialTheme.typography.titleMedium)
                                        engines.forEach { (name, _) ->
                                            Row(Modifier.fillMaxWidth().clickable {
                                                engine = name
                                                prefs.edit().putString("engine", name).apply()
                                            }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                                RadioButton(selected = engine == name, onClick = {
                                                    engine = name
                                                    prefs.edit().putString("engine", name).apply()
                                                })
                                                Text(name)
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                ElevatedCard {
                                    Column(Modifier.padding(16.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Outlined.Tune, contentDescription = null)
                                            Spacer(Modifier.width(12.dp))
                                            Text("Tryb ciemny", Modifier.weight(1f))
                                            Switch(checked = dark, onCheckedChange = {
                                                dark = it; prefs.edit().putBoolean("dark", it).apply()
                                            })
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Outlined.OpenInBrowser, contentDescription = null)
                                            Spacer(Modifier.width(12.dp))
                                            Text("Wersja komputerowa", Modifier.weight(1f))
                                            Switch(checked = desktop, onCheckedChange = {
                                                desktop = it; prefs.edit().putBoolean("desktop", it).apply()
                                                webViews[activeId]?.let { w ->
                                                    w.settings.userAgentString = if (it) "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36" else null
                                                    w.reload()
                                                }
                                            })
                                        }
                                    }
                                }
                            }
                            item {
                                Button(onClick = {
                                    val activity = context as? Activity
                                    if (Build.VERSION.SDK_INT >= 29) {
                                        val manager = activity?.getSystemService(RoleManager::class.java)
                                        if (manager?.isRoleAvailable(RoleManager.ROLE_BROWSER) == true) {
                                            activity.startActivityForResult(manager.createRequestRoleIntent(RoleManager.ROLE_BROWSER), 100)
                                        }
                                    } else {
                                        activity?.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                                    }
                                }, modifier = Modifier.fillMaxWidth()) { Text("Ustaw Nexa jako domyślną przeglądarkę") }
                            }
                            item {
                                OutlinedButton(onClick = {
                                    history.clear()
                                    prefs.edit().remove("history").apply()
                                }, modifier = Modifier.fillMaxWidth()) { Text("Wyczyść historię") }
                            }
                        }
                    }
                    else -> {
                        LazyColumn(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            item { Text("Więcej", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
                            item { MoreRow(Icons.Outlined.Tab, "Nowa karta") { createTab() } }
                            item { MoreRow(Icons.Outlined.Shield, "Nowa karta incognito") {
                                runCatching { context.startActivity(Intent(context, IncognitoActivity::class.java)) }
                                    .onFailure { Toast.makeText(context, "Tryb prywatny niedostępny", Toast.LENGTH_SHORT).show() }
                            } }
                            item { MoreRow(Icons.Outlined.History, "Historia") { activeSection = "Historia" } }
                            item { MoreRow(Icons.Outlined.Download, "Pobrane pliki") {
                                runCatching { context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) }
                            } }
                            item { MoreRow(Icons.Outlined.Share, "Udostępnij bieżącą stronę") {
                                val url = activeTab.url
                                if (url.isNotBlank()) {
                                    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, url) }
                                    context.startActivity(Intent.createChooser(send, "Udostępnij stronę"))
                                }
                            } }
                            item { MoreRow(Icons.Outlined.Home, "Ustawienia domyślnej przeglądarki") {
                                context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                            } }
                        }
                    }
                }
            }
        }

        if (activeSection == "Historia") {
            AlertDialog(
                onDismissRequest = { activeSection = "Wyszukaj" },
                title = { Text("Historia") },
                text = {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(history.toList()) { url ->
                            Text(url, Modifier.fillMaxWidth().clickable {
                                createTab(url); activeSection = "Wyszukaj"
                            }.padding(vertical = 10.dp), maxLines = 2)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { activeSection = "Wyszukaj" }) { Text("Zamknij") } },
                dismissButton = { TextButton(onClick = {
                    history.clear(); prefs.edit().remove("history").apply()
                }) { Text("Wyczyść") } }
            )
        }

        if (showSetup) {
            var chosen by remember { mutableStateOf(engine) }
            AlertDialog(
                onDismissRequest = {},
                properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
                title = { Text("Witamy w Nexa", style = MaterialTheme.typography.headlineSmall) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Internet w Twoim stylu. Wybierz domyślną wyszukiwarkę.")
                        engines.forEach { (name, _) ->
                            Row(Modifier.fillMaxWidth().clickable { chosen = name }, verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = chosen == name, onClick = { chosen = name })
                                Text(name)
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        engine = chosen
                        configured = true
                        showSetup = false
                        prefs.edit().putString("engine", chosen).putBoolean("configured", true).apply()
                    }) { Text("Kontynuuj") }
                }
            )
        }

        if (showTabs) {
            ModalBottomSheet(onDismissRequest = { showTabs = false }) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Otwarte karty", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = { createTab(); showTabs = false }) { Text("Nowa karta +") }
                    }
                    tabs.forEach { tab ->
                        Row(Modifier.fillMaxWidth().clickable {
                            activeId = tab.id; address = tab.url; activeSection = "Wyszukaj"; showTabs = false
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Tab, contentDescription = null)
                            Spacer(Modifier.width(12.dp))
                            Text(tab.title, Modifier.weight(1f), maxLines = 1)
                            IconButton(onClick = { closeTab(tab.id) }) { Icon(Icons.Outlined.Close, contentDescription = "Zamknij kartę") }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun MoreRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Text(label, fontWeight = FontWeight.Medium)
        }
    }
}
