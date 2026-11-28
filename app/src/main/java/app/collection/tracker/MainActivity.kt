package app.collection.tracker

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

// Change this line to change the name shown on the About page.
const val MADE_BY = "Kiril"

val CONDS = listOf("Mint", "Near mint", "Excellent", "Good", "Fair", "Poor", "For parts")
val REASONS = listOf("Sold", "Traded", "Gifted", "Lost", "Broken", "Other")

/** A kind of thing you can track. It decides which labels the form uses. */
data class Template(
    val id: String, val emoji: String, val label: String,
    val nameLabel: String, val companyLabel: String, val modelLabel: String, val configLabel: String,
    val qty: Boolean = false
)

val TEMPLATES = listOf(
    Template("phones", "📱", "Phones", "Phone", "Brand", "Model name", "Storage and color"),
    Template("computers", "💻", "Computers", "Device", "Brand", "Model name", "Specs (RAM, storage)"),
    Template("consoles", "🎮", "Game consoles", "Console", "Company", "Model name", "Edition and accessories"),
    Template("cameras", "📷", "Cameras", "Camera", "Brand", "Model name", "Lens and kit"),
    Template("watches", "⌚", "Watches", "Watch", "Brand", "Model name", "Strap and size"),
    Template("textbooks", "📚", "Textbooks", "Book title", "Publisher", "Edition", "Subject or course", qty = true)
)

fun templateFor(id: String): Template =
    TEMPLATES.find { it.id == id }
        ?: if (id.startsWith("custom:"))
            Template(id, "📦", id.removePrefix("custom:"), "Name", "Company or brand", "Model name", "Configuration", qty = true)
        else
            Template("other", "📦", "Other", "Name", "Company or brand", "Model name", "Configuration")

/** status is "own" (have), "had" (used to have) or "part" (spare part or accessory). */
data class Item(
    val id: String = UUID.randomUUID().toString(),
    val category: String = "",
    val name: String = "",
    val company: String = "",
    val model: String = "",
    val config: String = "",
    val code: String = "",
    val qty: Int = 1,
    val cond: String = "Good",
    val status: String = "own",
    val reason: String = "",
    val date: String = "",
    val notes: String = ""
)

class Store(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("collection", Context.MODE_PRIVATE)

    fun load(): List<Item> = try {
        val a = JSONArray(prefs.getString("items", "[]"))
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Item(
                id = o.getString("id"), category = o.optString("category"), name = o.optString("name"),
                company = o.optString("company"), model = o.optString("model"), config = o.optString("config"),
                code = o.optString("code"), qty = o.optInt("qty", 1), cond = o.optString("cond", "Good"),
                status = o.optString("status", "own"), reason = o.optString("reason"),
                date = o.optString("date"), notes = o.optString("notes")
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(list: List<Item>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("id", it.id).put("category", it.category).put("name", it.name)
                    .put("company", it.company).put("model", it.model).put("config", it.config)
                    .put("code", it.code).put("qty", it.qty).put("cond", it.cond).put("status", it.status)
                    .put("reason", it.reason).put("date", it.date).put("notes", it.notes)
            )
        }
        prefs.edit().putString("items", a.toString()).apply()
    }

    /** Chosen categories, or null if the setup screen has not been completed yet. */
    fun cats(): List<String>? {
        val s = prefs.getString("cats", null) ?: return null
        return try {
            val a = JSONArray(s)
            (0 until a.length()).map { a.getString(it) }
        } catch (e: Exception) {
            null
        }
    }

    fun saveCats(list: List<String>) {
        val a = JSONArray()
        list.forEach { a.put(it) }
        prefs.edit().putString("cats", a.toString()).apply()
    }

    fun deviceName(): String = prefs.getString("device_name", "") ?: ""
    fun saveDeviceName(s: String) { prefs.edit().putString("device_name", s).apply() }
    fun theme(): String = prefs.getString("theme", "system") ?: "system"
    fun saveTheme(s: String) { prefs.edit().putString("theme", s).apply() }
}

/** Opens Google's on-device barcode scanner. Nothing is uploaded. */
fun scanCode(ctx: Context, onResult: (String) -> Unit) {
    GmsBarcodeScanning.getClient(ctx).startScan()
        .addOnSuccessListener { b -> b.rawValue?.let(onResult) }
        .addOnFailureListener {
            Toast.makeText(ctx, "Scanner isn’t available on this phone right now.", Toast.LENGTH_LONG).show()
        }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Store(this)
        setContent { Root(store) }
    }
}

@Composable
fun AppTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) { Column(Modifier.padding(16.dp), content = content) }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 16.dp))
    }
}

@Composable
fun Root(store: Store) {
    var cats by remember { mutableStateOf(store.cats()) }
    var all by remember { mutableStateOf(store.load()) }
    var deviceName by remember { mutableStateOf(store.deviceName()) }
    var theme by remember { mutableStateOf(store.theme()) }
    var screen by remember { mutableStateOf(if (store.cats() == null) "setup" else "main") }
    var nav by remember { mutableIntStateOf(0) }

    BackHandler(enabled = nav == 1 && screen == "main") { nav = 0 }

    AppTheme(theme) {
        Box(Modifier.fillMaxSize()) {
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = nav == 0, onClick = { nav = 0 },
                            icon = { Text("📦") }, label = { Text("Collection") }
                        )
                        NavigationBarItem(
                            selected = nav == 1, onClick = { nav = 1 },
                            icon = { Text("⚙️") }, label = { Text("Settings") }
                        )
                    }
                }
            ) { pad ->
                Box(Modifier.padding(pad).consumeWindowInsets(pad)) {
                    if (nav == 0) {
                        App(all = all, cats = cats.orEmpty(), commit = { l -> all = l; store.save(l) })
                    } else {
                        SettingsScreen(
                            deviceName = deviceName,
                            onDeviceName = { deviceName = it; store.saveDeviceName(it) },
                            theme = theme,
                            onTheme = { theme = it; store.saveTheme(it) },
                            itemCount = all.count { it.status != "part" },
                            partCount = all.count { it.status == "part" },
                            onSetup = { screen = "setup" },
                            onAbout = { screen = "about" }
                        )
                    }
                }
            }
            if (screen == "setup") {
                SetupScreen(
                    selected = cats.orEmpty(),
                    counts = all.groupingBy { it.category }.eachCount(),
                    first = cats == null,
                    onDone = { sel -> store.saveCats(sel); cats = sel; screen = "main" },
                    onBack = { screen = "main" }
                )
            }
            if (screen == "about") {
                AboutScreen(deviceName = deviceName, total = all.size) { screen = "main" }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    deviceName: String, onDeviceName: (String) -> Unit, theme: String, onTheme: (String) -> Unit,
    itemCount: Int, partCount: Int, onSetup: () -> Unit, onAbout: () -> Unit
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Scaffold(topBar = { LargeTopAppBar(title = { Text("Settings") }) }) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("This device", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Panel {
                OutlinedTextField(
                    deviceName, onDeviceName, label = { Text("Device name") },
                    placeholder = { Text(Build.MODEL) }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                InfoRow("Model number", Build.MODEL)
                InfoRow("Manufacturer", Build.MANUFACTURER.replaceFirstChar { it.uppercase() })
                InfoRow("Codename", Build.DEVICE)
                InfoRow("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                if (!Build.VERSION.SECURITY_PATCH.isNullOrBlank()) InfoRow("Security patch", Build.VERSION.SECURITY_PATCH)
                Text("Read from this phone only. Nothing is sent anywhere.", style = MaterialTheme.typography.bodySmall, color = muted)
            }

            Text("Collection", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Panel {
                InfoRow("Items", itemCount.toString())
                InfoRow("Parts", partCount.toString())
                OutlinedButton(onClick = onSetup, modifier = Modifier.fillMaxWidth()) { Text("Change what I track") }
            }

            Text("Appearance", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Panel {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (id, label) ->
                        FilterChip(selected = theme == id, onClick = { onTheme(id) }, label = { Text(label) })
                    }
                }
            }

            FilledTonalButton(onClick = onAbout, modifier = Modifier.fillMaxWidth()) { Text("About this app") }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(
    selected: List<String>, counts: Map<String, Int>, first: Boolean,
    onDone: (List<String>) -> Unit, onBack: () -> Unit
) {
    var sel by remember { mutableStateOf(selected) }
    var custom by remember { mutableStateOf("") }
    if (!first) BackHandler(onBack = onBack)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    fun addCustom() {
        val label = custom.trim()
        if (label.isNotEmpty() && "custom:$label" !in sel) sel = sel + "custom:$label"
        custom = ""
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (first) "Welcome" else "What I track") },
                navigationIcon = {
                    if (!first) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                }
            )
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).padding(horizontal = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("What do you want to track?", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Pick one or more. Each one gets fields that fit it, like brand and model for phones or quantity for textbooks. You can change this later.",
                color = muted
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (TEMPLATES.map { it.id } + sel.filter { id -> TEMPLATES.none { it.id == id } }).forEach { id ->
                    val t = templateFor(id)
                    val on = id in sel
                    val locked = on && (counts[id] ?: 0) > 0
                    FilterChip(
                        selected = on, enabled = !locked,
                        onClick = { sel = if (on) sel - id else sel + id },
                        label = { Text("${t.emoji} ${t.label}") }
                    )
                }
            }
            Text("Something else?", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    custom, { custom = it }, label = { Text("Your own category") },
                    singleLine = true, modifier = Modifier.weight(1f)
                )
                FilledTonalButton(onClick = { addCustom() }) { Text("Add") }
            }
            if (counts.any { it.value > 0 && it.key in sel }) {
                Text("Categories that already have items can’t be removed.", color = muted, style = MaterialTheme.typography.bodySmall)
            }
            Button(enabled = sel.isNotEmpty(), onClick = { onDone(sel) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (first) "Start tracking" else "Save")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(all: List<Item>, cats: List<String>, commit: (List<Item>) -> Unit) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var catFilter by remember { mutableStateOf<String?>(null) }
    var companyFilter by remember { mutableStateOf<String?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Item?>(null) }
    var formStatus by remember { mutableStateOf<String?>(null) }
    var toDelete by remember { mutableStateOf<Item?>(null) }

    val status = when (tab) { 0 -> "own"; 1 -> "had"; else -> "part" }
    val activeCat = catFilter?.takeIf { it in cats }
    val inTab = all.filter { it.status == status && (activeCat == null || it.category == activeCat) }
    val companies = inTab.map { it.company }.filter { it.isNotBlank() }.distinct().sorted()
    val activeCompany = companyFilter?.takeIf { it in companies }
    val shown = inTab.filter {
        (activeCompany == null || it.company == activeCompany) &&
            listOf(it.name, it.company, it.model, it.config, it.code, it.cond, it.notes).joinToString(" ")
                .contains(query.trim(), ignoreCase = true)
    }.sortedBy { it.name.lowercase() }

    Scaffold(
        topBar = { LargeTopAppBar(title = { Text("My collection") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = null; formStatus = status; showForm = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(if (tab == 2) "Add part" else "Add item") }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search name, model, barcode") },
                trailingIcon = { TextButton(onClick = { scanCode(ctx) { query = it } }) { Text("Scan") } },
                singleLine = true, shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            if (cats.size > 1) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = activeCat == null, onClick = { catFilter = null }, label = { Text("All") })
                    cats.forEach { id ->
                        val t = templateFor(id)
                        FilterChip(
                            selected = activeCat == id, onClick = { catFilter = id },
                            label = { Text("${t.emoji} ${t.label}") }
                        )
                    }
                }
            }
            TabRow(selectedTabIndex = tab, modifier = Modifier.padding(top = 4.dp)) {
                Tab(selected = tab == 0, onClick = { tab = 0 },
                    text = { Text("Have (${all.count { it.status == "own" }})") })
                Tab(selected = tab == 1, onClick = { tab = 1 },
                    text = { Text("Had (${all.count { it.status == "had" }})") })
                Tab(selected = tab == 2, onClick = { tab = 2 },
                    text = { Text("Parts (${all.count { it.status == "part" }})") })
            }
            if (companies.isNotEmpty()) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = activeCompany == null, onClick = { companyFilter = null }, label = { Text("All companies") })
                    companies.forEach { c ->
                        FilterChip(selected = activeCompany == c, onClick = { companyFilter = c }, label = { Text(c) })
                    }
                }
            }
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.TopCenter) {
                    Text(
                        if (query.isNotBlank() || activeCompany != null) "No matches"
                        else if (tab == 0) "Nothing here yet. Tap “Add item” to start."
                        else if (tab == 1) "Items you mark as had will show up here."
                        else "No parts yet. Add spare screens, batteries, controllers and more.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(shown, key = { it.id }) { i ->
                        val label = if (activeCat == null && cats.size > 1 && i.category.isNotBlank())
                            templateFor(i.category).let { "${it.emoji} ${it.label}" } else null
                        ItemCard(
                            i, label,
                            onEdit = { editing = i; formStatus = null; showForm = true },
                            onMove = { editing = i; formStatus = if (i.status == "own") "had" else "own"; showForm = true },
                            onDelete = { toDelete = i }
                        )
                    }
                }
            }
        }
    }

    if (showForm) {
        FormDialog(
            init = editing, forced = formStatus, defaultCat = activeCat, cats = cats, all = all,
            onDismiss = { showForm = false },
            onSave = { saved ->
                val exists = all.any { it.id == saved.id }
                commit(if (exists) all.map { if (it.id == saved.id) saved else it } else all + saved)
                tab = when (saved.status) { "own" -> 0; "had" -> 1; else -> 2 }
                showForm = false
            }
        )
    }

    toDelete?.let { d ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete?") },
            text = { Text("“${d.name}” will be removed permanently.") },
            confirmButton = {
                TextButton(onClick = { commit(all.filter { it.id != d.id }); toDelete = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItemCard(i: Item, catLabel: String?, onEdit: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val sub = listOf(i.company, i.model).filter { it.isNotBlank() }.joinToString(" · ")
    val part = i.status == "part"
    Card(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(i.name, style = MaterialTheme.typography.titleMedium)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = muted)
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (catLabel != null) Tag(catLabel)
                Tag(i.cond)
                if (i.qty > 1 || part) Tag("×${i.qty}")
                if (i.config.isNotBlank()) Tag(if (part) "Fits ${i.config}" else i.config)
                if (i.status == "had" && i.reason.isNotBlank())
                    Tag(i.reason + if (i.date.isNotBlank()) " · ${i.date}" else "")
            }
            if (i.code.isNotBlank())
                Text("Code: ${i.code}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = muted)
            if (i.notes.isNotBlank())
                Text(i.notes, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = muted)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                TextButton(onClick = onEdit) { Text("Edit") }
                if (!part) TextButton(onClick = onMove) { Text(if (i.status == "own") "Mark as had" else "Got it back") }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            }
        }
    }
}

@Composable
fun Tag(t: String) = SuggestionChip(onClick = {}, label = { Text(t) })

@Composable
fun Dropdown(label: String, value: String, options: List<String>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: $value", maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { onPick(o); open = false }) }
        }
    }
}

@Composable
fun FormDialog(
    init: Item?, forced: String?, defaultCat: String?, cats: List<String>, all: List<Item>,
    onSave: (Item) -> Unit, onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val options = cats.ifEmpty { listOf("other") }
    var cat by remember { mutableStateOf(init?.category?.takeIf { it.isNotBlank() } ?: defaultCat ?: options.first()) }
    var name by remember { mutableStateOf(init?.name ?: "") }
    var company by remember { mutableStateOf(init?.company ?: "") }
    var model by remember { mutableStateOf(init?.model ?: "") }
    var config by remember { mutableStateOf(init?.config ?: "") }
    var code by remember { mutableStateOf(init?.code ?: "") }
    var qtyText by remember { mutableStateOf((init?.qty ?: 1).toString()) }
    var cond by remember { mutableStateOf(init?.cond ?: "Good") }
    var status by remember { mutableStateOf(forced ?: init?.status ?: "own") }
    var reason by remember { mutableStateOf(init?.reason?.ifBlank { "Sold" } ?: "Sold") }
    var date by remember { mutableStateOf(init?.date ?: "") }
    var notes by remember { mutableStateOf(init?.notes ?: "") }
    val t = templateFor(cat)
    val part = status == "part"
    val showQty = t.qty || part

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (init == null) (if (part) "Add part" else "Add item") else "Edit") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (options.size > 1) {
                    Dropdown("Category", t.label, options.map { templateFor(it).label }) { picked ->
                        cat = options.first { templateFor(it).label == picked }
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text(if (part) "Part name" else t.nameLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(company, { company = it }, label = { Text(if (part) "Brand" else t.companyLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(model, { model = it }, label = { Text(if (part) "Part number" else t.modelLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(config, { config = it }, label = { Text(if (part) "Fits (device or model)" else t.configLabel) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    code, { code = it }, label = { Text("Barcode or serial") }, singleLine = true,
                    trailingIcon = {
                        TextButton(onClick = {
                            scanCode(ctx) { c ->
                                code = c
                                val dup = all.firstOrNull { it.code == c && it.id != init?.id }
                                if (dup != null) Toast.makeText(ctx, "Already added: ${dup.name}", Toast.LENGTH_LONG).show()
                            }
                        }) { Text("Scan") }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (showQty) {
                    OutlinedTextField(
                        qtyText, { qtyText = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("Quantity") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Dropdown("Condition", cond, CONDS) { cond = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = status == "own", onClick = { status = "own" }, label = { Text("Have") })
                    FilterChip(selected = status == "had", onClick = { status = "had" }, label = { Text("Had") })
                    FilterChip(selected = status == "part", onClick = { status = "part" }, label = { Text("Part") })
                }
                if (status == "had") {
                    Dropdown("What happened", reason, REASONS) { reason = it }
                    OutlinedTextField(date, { date = it }, label = { Text("Date (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(
                    (init ?: Item()).copy(
                        category = cat, name = name.trim(), company = company.trim(),
                        model = model.trim(), config = config.trim(), code = code.trim(),
                        qty = if (showQty) (qtyText.toIntOrNull() ?: 1).coerceAtLeast(1) else (init?.qty ?: 1),
                        cond = cond, status = status,
                        reason = if (status == "had") reason else "",
                        date = if (status == "had") date.trim() else "",
                        notes = notes.trim()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(deviceName: String, total: Int, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val version = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("About") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(24.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                Modifier.size(96.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) { Text("📦", fontSize = 44.sp) }
            Text("Collection Tracker", style = MaterialTheme.typography.headlineMedium)
            if (version.isNotBlank()) Text("Version $version", color = muted)
            Panel {
                InfoRow("Made by", MADE_BY)
                InfoRow("Built with", "Claude")
                InfoRow("This device", deviceName.ifBlank { Build.MODEL })
                InfoRow("Entries stored", total.toString())
            }
            Panel {
                Text("Private and offline", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Everything you add stays on this phone. The app doesn’t ask for internet access, and barcode scanning happens on the device.",
                    color = muted
                )
            }
        }
    }
}
