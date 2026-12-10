package com.example.application

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import java.text.DateFormat
import java.util.Date

// ---------- ตัวช่วย ----------

private val Orange = Color(0xFFC98A2B)

@Composable
fun cardColor(): Color = if (isSystemInDarkTheme()) Color(0xFF1C231C) else Color(0xFFFFFDF7)

private val tilePalette = listOf(
    0xFF3F7D4B, 0xFF4A90E8, 0xFFE8506A, 0xFFF08A3C, 0xFF8E6FE0, 0xFF2FA86A, 0xFFB5833A,
).map { Color(it) }

fun tileColor(seed: String): Color = tilePalette[(seed.hashCode() and 0x7fffffff) % tilePalette.size]

fun catEmoji(n: String): String = when (n.lowercase()) {
    "productivity" -> "📋"
    "games" -> "🎮"
    "entertainment" -> "▶️"
    "photography" -> "📷"
    "tools" -> "🔧"
    "lifestyle" -> "❤️"
    "education" -> "📖"
    "personalization" -> "🎨"
    "shopping" -> "🛍️"
    "social" -> "💬"
    "weather" -> "☁️"
    "travel" -> "📍"
    else -> "📁"
}

fun fmtSize(b: Long): String = if (b <= 0) "—" else "%.1f MB".format(b / 1048576.0)

fun statusLine(a: StoreApp): String = when (a.status) {
    Status.UPDATE -> "Update → v${a.release?.version}"
    Status.INSTALLED -> "Installed · v${a.installed}"
    Status.NOT_INSTALLED -> a.release?.let { "v${it.version}" } ?: a.entry.category
}

// ---------- ส่วนประกอบเล็ก ๆ ----------

@Composable
fun AppIcon(e: CatalogEntry, size: Dp) {
    val letter: @Composable () -> Unit = {
        Box(
            Modifier.fillMaxSize().background(tileColor(e.name)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                e.name.take(1).uppercase(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.45f).sp,
            )
        }
    }
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.24f))) {
        if (e.iconUrl.isBlank()) {
            letter()
        } else {
            SubcomposeAsyncImage(
                model = e.iconUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                loading = { letter() },
                error = { letter() },
            )
        }
    }
}

/** ปุ่มแบบหลอด: สีเต็มค่อย ๆ เลื่อนตามเปอร์เซ็นต์ (หรือกะพริบเบา ๆ ถ้ายังไม่รู้ความคืบหน้า) */
@Composable
fun ProgressPill(fraction: Float?, label: String, shape: Shape, modifier: Modifier) {
    val anim by animateFloatAsState(fraction ?: 0f, animationSpec = tween(450), label = "dl")
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.15f,
        targetValue = 0.5f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "pulse",
    )
    val fill = MaterialTheme.colorScheme.primary
    Box(
        modifier.widthIn(min = 88.dp).clip(shape).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (fraction != null) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .fillMaxWidth(anim.coerceIn(0f, 1f))
                    .background(fill.copy(alpha = 0.4f)),
            )
        } else {
            Box(Modifier.fillMaxSize().background(fill.copy(alpha = pulse)))
        }
        Text(label, color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ActionButton(a: StoreApp, vm: StoreViewModel, big: Boolean = false) {
    val dl by vm.downloads.collectAsStateWithLifecycle()
    val state = dl[a.entry.pkg]
    val shape = RoundedCornerShape(if (big) 26.dp else 18.dp)
    val mod = if (big) Modifier.fillMaxWidth().height(52.dp) else Modifier.height(40.dp)
    when {
        state is Dl.Progress -> ProgressPill(
            fraction = state.pct / 100f,
            label = if (state.pct < 100) "${state.pct}%" else "…",
            shape = shape,
            modifier = mod,
        )
        state is Dl.Verifying -> ProgressPill(null, "Verifying", shape, mod)
        state is Dl.Installing -> ProgressPill(null, "Installing", shape, mod)
        a.status == Status.UPDATE -> Button(
            onClick = { vm.install(a) },
            shape = shape,
            modifier = mod,
            colors = ButtonDefaults.buttonColors(containerColor = Orange, contentColor = Color.White),
        ) { Text("Update") }
        a.status == Status.INSTALLED -> FilledTonalButton(
            onClick = { vm.open(a.entry.pkg) },
            shape = shape,
            modifier = mod,
        ) { Text("Open") }
        else -> Button(
            onClick = { vm.install(a) },
            enabled = a.release != null,
            shape = shape,
            modifier = mod,
        ) {
            Text(
                when {
                    state is Dl.Failed -> "Retry"
                    a.release == null -> "No file"
                    else -> "Install"
                },
            )
        }
    }
}

@Composable
fun AppRow(a: StoreApp, vm: StoreViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { vm.stack.add(Route.Detail(a.entry.pkg)) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(a.entry, 52.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                a.entry.name,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(statusLine(a), fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        ActionButton(a, vm)
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "back") }
        Text(
            title,
            fontSize = 21.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
fun SearchBox(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null)
        Spacer(Modifier.width(10.dp))
        Text("Search apps...", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
    }
}

@Composable
fun EmptyNote(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// ---------- หน้า Home ----------

@Composable
fun DiscoverCard(a: StoreApp, vm: StoreViewModel) {
    Card(
        colors = CardDefaults.cardColors(containerColor = cardColor()),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(1.dp),
        modifier = Modifier.fillMaxWidth().clickable { vm.stack.add(Route.Detail(a.entry.pkg)) },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                AppIcon(a.entry, 70.dp)
                if (a.status == Status.UPDATE) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Orange),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                a.entry.name,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(a.entry.category, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                statusLine(a),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (a.status == Status.UPDATE) Orange else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: StoreViewModel) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val updates = apps.count { it.status == Status.UPDATE }
    // ดึงหน้าจอลงแล้วปล่อยเพื่อรีโหลดรายการ/เช็กอัปเดต
    PullToRefreshBox(isRefreshing = loading, onRefresh = { vm.refresh() }, modifier = Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IconButton(onClick = { vm.stack.add(Route.Updates) }) {
                        BadgedBox(
                            badge = {
                                if (updates > 0) {
                                    androidx.compose.material3.Badge { Text(if (updates > 99) "99+" else "$updates") }
                                }
                            },
                        ) {
                            Icon(Icons.Filled.Notifications, "updates")
                        }
                    }
                }
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(painterResource(R.drawable.ic_logo), null, Modifier.size(64.dp))
                    Text("Application", fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(16.dp))
                SearchBox { vm.stack.add(Route.Search) }
                Spacer(Modifier.height(20.dp))
                Text("Discover", fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (apps.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyNote(
                    if (loading) {
                        "กำลังโหลดรายการ..."
                    } else {
                        "ยังไม่มีแอปในรายการ"
                    },
                )
            }
        }
        items(apps, key = { it.entry.pkg }) { DiscoverCard(it, vm) }
    }
    }
}

// ---------- หน้า Categories ----------

@Composable
fun CategoriesScreen(vm: StoreViewModel) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    // หมวดมาจากคอลัมน์ category ในชีตโดยอัตโนมัติ เพิ่มหมวดใหม่ในชีตได้เลย
    val cats = apps.groupBy { it.entry.category }.toList().sortedBy { it.first }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                "Categories",
                fontSize = 30.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 2.dp, top = 12.dp, bottom = 6.dp),
            )
        }
        if (cats.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { EmptyNote("ยังไม่มีหมวดหมู่") }
        }
        items(cats, key = { it.first }) { p -> CategoryCard(p.first, p.second.size, vm) }
    }
}

@Composable
fun CategoryCard(name: String, count: Int, vm: StoreViewModel) {
    Card(
        colors = CardDefaults.cardColors(containerColor = cardColor()),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(1.dp),
        modifier = Modifier.fillMaxWidth().clickable { vm.stack.add(Route.Category(name)) },
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(tileColor(name)),
                contentAlignment = Alignment.Center,
            ) { Text(catEmoji(name), fontSize = 22.sp) }
            Spacer(Modifier.height(12.dp))
            Text(name, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text("$count apps", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun CategoryScreen(name: String, vm: StoreViewModel) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    val list = apps.filter { it.entry.category == name }
    Column(Modifier.fillMaxSize()) {
        TopBar(name, onBack = { vm.back() })
        LazyColumn(Modifier.weight(1f)) {
            items(list, key = { it.entry.pkg }) { AppRow(it, vm) }
        }
    }
}

// ---------- หน้า Search ----------

@Composable
fun SearchScreen(vm: StoreViewModel) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val text = q.trim().lowercase()
    val list = if (text.isEmpty()) {
        emptyList()
    } else {
        apps.filter { (it.entry.name + " " + it.entry.category + " " + it.entry.description).lowercase().contains(text) }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "back") }
            TextField(
                value = q,
                onValueChange = { q = it },
                placeholder = { Text("Search apps...") },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier.weight(1f).padding(end = 14.dp).focusRequester(focus),
            )
        }
        if (text.isNotEmpty() && list.isEmpty()) EmptyNote("ไม่พบแอปที่ค้นหา")
        LazyColumn(Modifier.weight(1f)) {
            items(list, key = { it.entry.pkg }) { AppRow(it, vm) }
        }
    }
}

// ---------- หน้า Updates (ไอคอนระฆัง) ----------

@Composable
fun UpdatesScreen(vm: StoreViewModel) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    val ups = apps.filter { it.status == Status.UPDATE }
    val inst = apps.filter { it.status == Status.INSTALLED }
    Column(Modifier.fillMaxSize()) {
        TopBar("Updates", onBack = { vm.back() }) {
            if (ups.isNotEmpty()) TextButton(onClick = { vm.updateAll() }) { Text("Update all") }
        }
        LazyColumn(Modifier.weight(1f)) {
            item {
                Text(
                    "Updates available (${ups.size})",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
            if (ups.isEmpty()) item { EmptyNote("✅ ทุกแอปเป็นเวอร์ชันล่าสุด") }
            items(ups, key = { "u" + it.entry.pkg }) { AppRow(it, vm) }
            item {
                Text(
                    "Installed (${inst.size})",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
            items(inst, key = { "i" + it.entry.pkg }) { AppRow(it, vm) }
        }
    }
}

// ---------- หน้า App Details ----------

@Composable
fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun DetailScreen(pkg: String, vm: StoreViewModel) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    val dl by vm.downloads.collectAsStateWithLifecycle()
    val errs by vm.releaseErrors.collectAsStateWithLifecycle()
    val a = apps.firstOrNull { it.entry.pkg == pkg }
    Column(Modifier.fillMaxSize()) {
        TopBar("", onBack = { vm.back() })
        if (a == null) {
            EmptyNote("ไม่พบแอปนี้ในรายการ")
        } else {
            val s = dl[pkg]
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(a.entry, 108.dp)
                    Spacer(Modifier.width(18.dp))
                    Column {
                        Text(a.entry.name, fontSize = 28.sp, fontWeight = FontWeight.Medium)
                        Text(a.entry.category, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(statusLine(a), fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (a.installed != null && pkg != vm.selfPkg) {
                    // ติดตั้งแล้ว: ปุ่ม Open/Update อยู่คู่กับ Uninstall
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) { ActionButton(a, vm, big = true) }
                        OutlinedButton(
                            onClick = { vm.uninstall(pkg) },
                            shape = RoundedCornerShape(26.dp),
                            modifier = Modifier.weight(1f).height(52.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) { Text("Uninstall") }
                    }
                } else {
                    // ยังไม่ติดตั้ง (หรือเป็นตัวสโตร์เอง): มีปุ่มเดียว
                    ActionButton(a, vm, big = true)
                }
                if (s is Dl.Failed) {
                    Text(
                        "ล้มเหลว: ${s.message}",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                if (a.release == null) {
                    Text(
                        errs[pkg] ?: "ยังไม่มีข้อมูลเวอร์ชัน (ดึงหน้าแรกลงเพื่อรีเฟรช)",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                if (a.entry.description.isNotBlank()) {
                    Spacer(Modifier.height(16.dp))
                    Text(a.entry.description, fontSize = 16.sp)
                }
                if (a.entry.screenshots.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        a.entry.screenshots.forEach { u ->
                            val ph: @Composable () -> Unit = {
                                Box(
                                    Modifier
                                        .size(width = 120.dp, height = 220.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                )
                            }
                            SubcomposeAsyncImage(
                                model = u,
                                contentDescription = null,
                                contentScale = ContentScale.FillHeight,
                                modifier = Modifier.height(220.dp).clip(RoundedCornerShape(14.dp)),
                                loading = { ph() },
                                error = { ph() },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(vertical = 14.dp),
                ) {
                    Stat("Size", fmtSize(a.release?.sizeBytes ?: 0L), Modifier.weight(1f))
                    Stat("Version", a.release?.version ?: "—", Modifier.weight(1f))
                    Stat("Updated", a.release?.published?.ifBlank { "—" } ?: "—", Modifier.weight(1f))
                }
                val notes = a.release?.notes.orEmpty()
                if (notes.isNotBlank()) {
                    Spacer(Modifier.height(18.dp))
                    Text("What's new", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(notes.take(800), fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// ---------- หน้า Settings ----------

@Composable
fun SettingsGroup(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 6.dp),
    ) {
        Text(
            title,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 12.dp, bottom = 10.dp),
        )
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cardColor()),
            content = content,
        )
    }
}

@Composable
fun SettingRow(title: String, subtitle: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp)
            if (subtitle != null) {
                Text(subtitle, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing()
    }
}

@Composable
fun SettingsScreen(vm: StoreViewModel) {
    val ctx = LocalContext.current
    val wifi by vm.wifiOnly.collectAsStateWithLifecycle()
    val forceSelf by vm.forceSelfUpdate.collectAsStateWithLifecycle()
    val last by vm.lastSync.collectAsStateWithLifecycle()
    val tick = vm.resumeTick
    val canInstall = remember(tick) { Installer.canInstall(ctx) }
    val lastText = if (last == 0L) {
        "ยังไม่เคย"
    } else {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(last))
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)) {
        Text(
            "Settings",
            fontSize = 30.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 2.dp, top = 12.dp, bottom = 12.dp),
        )
        SettingsGroup("General") {
            SettingRow("Last sync", lastText)
            SettingRow("Wi-Fi only", "โหลดแอปผ่าน Wi-Fi เท่านั้น") {
                Switch(checked = wifi, onCheckedChange = { vm.setWifiOnly(it) })
            }
            SettingRow("บังคับอัปเดตสโตร์", "มีเวอร์ชันใหม่ของสโตร์ → เด้งหน้าต่างให้อัปเดตทันที") {
                Switch(checked = forceSelf, onCheckedChange = { vm.setForceSelfUpdate(it) })
            }
            SettingRow(
                "ติดตั้งแอปที่ไม่รู้จัก",
                if (canInstall) "อนุญาตแล้ว" else "ยังไม่อนุญาต — แตะเพื่อเปิดหน้าตั้งค่า",
                onClick = { Installer.openPermissionSettings(ctx) },
            )
        }
        SettingsGroup("About") {
            SettingRow("Application", "Version ${BuildConfig.VERSION_NAME}")
            SettingRow("Package", vm.selfPkg)
        }
    }
}

// ---------- โครงหลัก ----------

@Composable
fun BottomBar(selected: Int, updates: Int, onSelect: (Int) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
        listOf(
            "Home" to Icons.Filled.Home,
            "Categories" to Icons.Filled.Apps,
            "Settings" to Icons.Filled.Settings,
        ).forEachIndexed { i, p ->
            NavigationBarItem(
                selected = selected == i,
                onClick = { onSelect(i) },
                icon = {
                    BadgedBox(
                        badge = {
                            if (i == 0 && updates > 0) {
                                androidx.compose.material3.Badge { Text(if (updates > 99) "99+" else "$updates") }
                            }
                        },
                    ) { Icon(p.second, p.first) }
                },
                label = { Text(p.first) },
            )
        }
    }
}

@Composable
fun StoreRoot(vm: StoreViewModel) {
    val snack = remember { SnackbarHostState() }
    val msg by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(msg) {
        msg?.let {
            snack.showSnackbar(it)
            vm.message.value = null
        }
    }
    val allApps by vm.apps.collectAsStateWithLifecycle()
    val updateCount = allApps.count { it.status == Status.UPDATE }
    val route = vm.stack.lastOrNull()
    BackHandler(enabled = vm.stack.isNotEmpty()) { vm.back() }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = { if (route == null) BottomBar(vm.tab, updateCount) { vm.tab = it } },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (route) {
                null -> when (vm.tab) {
                    0 -> HomeScreen(vm)
                    1 -> CategoriesScreen(vm)
                    else -> SettingsScreen(vm)
                }
                is Route.Detail -> DetailScreen(route.pkg, vm)
                is Route.Category -> CategoryScreen(route.name, vm)
                Route.Search -> SearchScreen(vm)
                Route.Updates -> UpdatesScreen(vm)
            }
        }
    }
    UpdateDialogs(vm, allApps)
}

/** หน้าต่างเด้งเมื่อมีอัปเดต: ตัวสโตร์เองบังคับ, แอปอื่นถามว่าจะอัปเดตเลยไหม */
@Composable
fun UpdateDialogs(vm: StoreViewModel, apps: List<StoreApp>) {
    val ctx = LocalContext.current
    val force by vm.forceSelfUpdate.collectAsStateWithLifecycle()
    val dl by vm.downloads.collectAsStateWithLifecycle()
    val self = apps.firstOrNull { it.entry.pkg == vm.selfPkg && it.status == Status.UPDATE }

    if (self != null && force && !vm.selfSnoozed) {
        val st = dl[self.entry.pkg]
        val busy = st is Dl.Progress || st is Dl.Verifying || st is Dl.Installing
        // ทางออก: ปิดได้เฉพาะเมื่อโหลดล้มเหลว หรือตั้งให้โหลดผ่าน Wi-Fi แต่ตอนนี้ไม่ได้ต่อ Wi-Fi
        val blocked = vm.wifiOnly.value && !Net.onWifi(ctx)
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text("มีเวอร์ชันใหม่ของ Application") },
            text = {
                Column {
                    Text("ติดตั้งอยู่ ${self.installed ?: "—"}  →  ล่าสุด ${self.release?.version ?: "—"}")
                    Text(
                        "ต้องอัปเดตตัวสโตร์ก่อนจึงจะใช้งานต่อได้",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    if (blocked && !busy) {
                        Text(
                            "ตั้งไว้ให้โหลดผ่าน Wi-Fi เท่านั้น แต่ตอนนี้ไม่ได้ต่อ Wi-Fi",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    if (st is Dl.Failed) {
                        Text(
                            "ล้มเหลว: ${st.message}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            },
            confirmButton = { ActionButton(self, vm, big = false) },
            dismissButton = {
                if (st is Dl.Failed || blocked) {
                    TextButton(onClick = { vm.selfSnoozed = true }) { Text("ปิด") }
                }
            },
        )
        return
    }

    val others = apps.filter { it.status == Status.UPDATE && it.entry.pkg != vm.selfPkg }
    val sig = others.joinToString(",") { it.entry.pkg + ":" + (it.release?.version ?: "") }
    if (others.isNotEmpty() && sig != vm.seenUpdateSig && (self == null || !force || vm.selfSnoozed)) {
        AlertDialog(
            onDismissRequest = { vm.seenUpdateSig = sig },
            title = { Text("มี ${others.size} แอปมีอัปเดต") },
            text = {
                Column {
                    others.take(6).forEach {
                        Text("• ${it.entry.name}  ${it.installed ?: "—"} → ${it.release?.version ?: "—"}")
                    }
                    if (others.size > 6) Text("และอีก ${others.size - 6} แอป")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.seenUpdateSig = sig
                    vm.updateAll()
                }) { Text("อัปเดตทั้งหมด") }
            },
            dismissButton = { TextButton(onClick = { vm.seenUpdateSig = sig }) { Text("ไว้ก่อน") } },
        )
    }
}
