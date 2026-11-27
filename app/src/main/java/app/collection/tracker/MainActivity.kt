package app.collection.tracker

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

val CONDS = listOf("Mint", "Near mint", "Excellent", "Good", "Fair", "Poor", "For parts")
// Change this line to change the name shown on the About page.
const val MADE_BY = "Kiril"
val REASONS = listOf("Sold", "Traded", "Gifted", "Lost", "Broken", "Other")

data class Item(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val model: String = "",
    val config: String = "",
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
                o.getString("id"), o.optString("name"), o.optString("model"), o.optString("config"),
                o.optString("cond", "Good"), o.optString("status", "own"),
                o.optString("reason"), o.optString("date"), o.optString("notes")
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(list: List<Item>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("id", it.id).put("name", it.name).put("model", it.model)
                    .put("config", it.config).put("cond", it.cond).put("status", it.status)
                    .put("reason", it.reason).put("date", it.date).put("notes", it.notes)
            )
        }
        prefs.edit().putString("items", a.toString()).apply()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Store(this)
        setContent {
            AppTheme {
                var about by remember { mutableStateOf(false) }
                Box(Modifier.fillMaxSize()) {
                    App(store) { about = true }
                    if (about) AboutScreen { about = false }
                }
            }
        }
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(store: Store, onAbout: () -> Unit) {
    var all by remember { mutableStateOf(store.load()) }
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Item?>(null) }
    var formStatus by remember { mutableStateOf<String?>(null) }
    var toDelete by remember { mutableStateOf<Item?>(null) }

    fun commit(list: List<Item>) { all = list; store.save(list) }

    val status = if (tab == 0) "own" else "had"
    val shown = all.filter {
        it.status == status &&
            listOf(it.name, it.model, it.config, it.cond, it.notes).joinToString(" ")
                .contains(query.trim(), ignoreCase = true)
    }.sortedBy { it.name.lowercase() }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = { Text("My collection") },
                actions = {
                    IconButton(onClick = onAbout) { Icon(Icons.Default.Info, contentDescription = "About") }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = null; formStatus = status; showForm = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add item") }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search name, model, configuration") },
                singleLine = true, shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            TabRow(selectedTabIndex = tab, modifier = Modifier.padding(top = 8.dp)) {
                Tab(selected = tab == 0, onClick = { tab = 0 },
                    text = { Text("Have (${all.count { it.status == "own" }})") })
                Tab(selected = tab == 1, onClick = { tab = 1 },
                    text = { Text("Had (${all.count { it.status == "had" }})") })
            }
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.TopCenter) {
                    Text(
                        if (query.isNotBlank()) "No matches"
                        else if (tab == 0) "Nothing here yet. Tap “Add item” to start."
                        else "Items you mark as had will show up here.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(shown, key = { it.id }) { i ->
                        ItemCard(
                            i,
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
            init = editing, forced = formStatus,
            onDismiss = { showForm = false },
            onSave = { saved ->
                val exists = all.any { it.id == saved.id }
                commit(if (exists) all.map { if (it.id == saved.id) saved else it } else all + saved)
                tab = if (saved.status == "own") 0 else 1
                showForm = false
            }
        )
    }

    toDelete?.let { d ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete item?") },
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
fun ItemCard(i: Item, onEdit: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(i.name, style = MaterialTheme.typography.titleMedium)
            if (i.model.isNotBlank())
                Text(i.model, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tag(i.cond)
                if (i.config.isNotBlank()) Tag(i.config)
                if (i.status == "had" && i.reason.isNotBlank())
                    Tag(i.reason + if (i.date.isNotBlank()) " · ${i.date}" else "")
            }
            if (i.notes.isNotBlank())
                Text(i.notes, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onMove) { Text(if (i.status == "own") "Mark as had" else "Got it back") }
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
fun FormDialog(init: Item?, forced: String?, onSave: (Item) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(init?.name ?: "") }
    var model by remember { mutableStateOf(init?.model ?: "") }
    var config by remember { mutableStateOf(init?.config ?: "") }
    var cond by remember { mutableStateOf(init?.cond ?: "Good") }
    var status by remember { mutableStateOf(forced ?: init?.status ?: "own") }
    var reason by remember { mutableStateOf(init?.reason?.ifBlank { "Sold" } ?: "Sold") }
    var date by remember { mutableStateOf(init?.date ?: "") }
    var notes by remember { mutableStateOf(init?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (init == null) "Add item" else "Edit item") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(model, { model = it }, label = { Text("Model name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(config, { config = it }, label = { Text("Configuration") }, modifier = Modifier.fillMaxWidth())
                Dropdown("Condition", cond, CONDS) { cond = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = status == "own", onClick = { status = "own" }, label = { Text("Have") })
                    FilterChip(selected = status == "had", onClick = { status = "had" }, label = { Text("Had") })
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
                        name = name.trim(), model = model.trim(), config = config.trim(), cond = cond,
                        status = status, reason = if (status == "had") reason else "",
                        date = if (status == "had") date.trim() else "", notes = notes.trim()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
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
            Modifier.padding(pad).padding(24.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Collection Tracker", style = MaterialTheme.typography.headlineMedium)
            Text("Version 1.0", color = muted)
            Spacer(Modifier.height(16.dp))
            Text("Made by $MADE_BY", style = MaterialTheme.typography.titleMedium)
            Text("Built with Claude", color = muted)
            Spacer(Modifier.height(16.dp))
            Text(
                "Everything you add stays on this device. The app works fully offline and never uses the internet.",
                color = muted, textAlign = TextAlign.Center
            )
        }
    }
}
