package com.coneale.tasks.cloud

import android.Manifest
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.provider.Settings
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.coneale.tasks.R
import android.os.Bundle
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.*
import java.time.format.DateTimeFormatter

class WorkspaceActivity : ComponentActivity() {
    private var permissionRevision by mutableIntStateOf(0)
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { permissionRevision++ }
    override fun onResume() { super.onResume(); permissionRevision++ }
    private fun requestReminderPermission() {
        WorkspaceReminders.ensureChannel(this)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ConealeTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Workspace() } } }
    }
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun Workspace() {
        val scope = rememberCoroutineScope()
        var connection by remember { mutableStateOf(DeviceConnection.read(this)) }
        var server by remember { mutableStateOf("") }
        var token by remember { mutableStateOf("") }
        var pairing by remember { mutableStateOf("") }
        var manualPairing by remember { mutableStateOf(true) }
        var updateRequired by remember { mutableStateOf(false) }
        var updateRecommended by remember { mutableStateOf(false) }
        var updateDismissed by remember { mutableStateOf(false) }
        var settingsOpen by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var polling by remember { mutableStateOf(false) }
        var lastTaskSync by remember { mutableStateOf<Instant?>(null) }
        var syncWarning by remember { mutableStateOf("") }
        var syncMessage by remember { mutableStateOf("") }
        var priorityFilter by remember { mutableStateOf("All") }
        var tasks by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
        var lists by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
        var details by remember { mutableStateOf(JSONObject()) }
        var reminders by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
        var listId by remember { mutableStateOf("") }
        var status by remember { mutableStateOf("PENDING") }
        var newList by remember { mutableStateOf("") }
        var editing by remember { mutableStateOf<JSONObject?>(null) }
        var editOpen by remember { mutableStateOf(false) }
        var search by remember { mutableStateOf("") }
        var viewFilter by remember { mutableStateOf("All") }
        var deleting by remember { mutableStateOf<JSONObject?>(null) }
        var evidence by remember { mutableStateOf<List<JSONObject>?>(null) }
        var evidenceTaskId by remember { mutableStateOf("") }
        var linkedSources by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
        var sourceError by remember { mutableStateOf("") }
        var labelAction by remember { mutableStateOf("") }
        var labelTarget by remember { mutableStateOf("") }
        var labelDraft by remember { mutableStateOf("") }
        val client = remember(connection) { connection?.let { WorkspaceClient(it) } }
        fun labelsFor(data: JSONObject): List<String> {
            val legacy = lists.firstOrNull { it.optString("id") == data.optString("listId") && it.optString("id") != "general" }?.optString("name")
            val a = data.optJSONArray("labels") ?: JSONArray()
            return ((0 until a.length()).map { a.optString(it) } + listOfNotNull(legacy)).filter { it.isNotBlank() }.distinct()
        }
        val labelsAvailable = (lists.filter { it.optString("id") != "general" }.map { it.optString("name") } +
            tasks.flatMap { labelsFor(details.optJSONObject(it.taskId()) ?: JSONObject()) }).distinct().sorted()
        suspend fun refresh(c: WorkspaceClient) {
            val policy = c.compatibility()
            updateRequired = policy?.optBoolean("updateRequired") == true
            updateRecommended = policy?.optBoolean("updateRecommended") == true
            if (updateRequired) throw WorkspaceHttpError(426)
            val nextTasks = c.tasks(); val nextLists = c.lists(); val nextDetails = c.details()
            tasks = nextTasks; lists = nextLists; details = nextDetails; lastTaskSync = Instant.now(); syncWarning = ""
            reminders = c.reminders()
            runCatching { WorkspaceReminders.plan(this@WorkspaceActivity, c) }
        }
        fun run(block: suspend () -> Unit) {
            if (busy) return
            scope.launch {
                busy = true; error = ""
                while (polling) delay(50)
                try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { if (e is WorkspaceHttpError && e.status == 426) updateRequired = true; error = safeWorkspaceError(e) }
                finally { busy = false }
            }
        }
        LaunchedEffect(connection) {
            val conn = connection ?: return@LaunchedEffect
            val c = WorkspaceClient(conn)
            WorkspaceReminders.ensureChannel(this@WorkspaceActivity)
            val prefs = getSharedPreferences("coneale_notification_setup", MODE_PRIVATE)
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !prefs.getBoolean("asked",false)) {
                prefs.edit().putBoolean("asked",true).apply()
                requestReminderPermission()
            }
            WorkspaceReminders.schedule(this@WorkspaceActivity)
            while (isActive) {
                // Refresh all server task data, including changes made by the web or an MCP assistant.
                // Do not replace an editor's draft while the user is editing.
                if (!busy && !editOpen && !settingsOpen && labelAction.isEmpty() && deleting == null && evidence == null &&
                    lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                    polling = true
                    try { refresh(c); WorkspaceReminders.check(this@WorkspaceActivity, conn) }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { if (e is WorkspaceHttpError && e.status == 426) updateRequired = true else syncWarning = "Task sync unavailable. Showing last loaded data." }
                    finally { polling = false }
                }
                delay(15000)
            }
        }
        androidx.activity.compose.BackHandler(enabled = settingsOpen) { settingsOpen = false }
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TopAppBar(
                title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(painterResource(R.drawable.coneale_tasks_mark), contentDescription = null, modifier = Modifier.size(32.dp))
                    Text(if (settingsOpen) "Settings" else "Coneale Tasks", style = MaterialTheme.typography.titleLarge)
                } },
                navigationIcon = { if (settingsOpen) IconButton(onClick = { settingsOpen = false }) { Text("‹", style = MaterialTheme.typography.headlineMedium) } },
                actions = { if (client != null && !settingsOpen) IconButton(onClick = { settingsOpen = true }) { Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings") } },
                windowInsets = WindowInsets(0,0,0,0),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
            if (updateRequired || (updateRecommended && !updateDismissed)) {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (updateRequired) "App update required" else "App update available", style = MaterialTheme.typography.titleMedium)
                        Text(if (updateRequired) "This workspace requires a newer Android version. Install the latest compatible APK to continue. Your tasks remain on the server." else "A newer Android build is recommended for this workspace.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/bchbenjamin/coneale-tasks-android/releases"))) }) { Text("View releases") }
                            if (!updateRequired) TextButton(onClick = { updateDismissed = true }) { Text("Later") }
                        }
                    }
                }
            }
            if (error.isNotEmpty() && !updateRequired) Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                Text(error, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (syncMessage.isNotBlank()) Text(syncMessage, style = MaterialTheme.typography.bodySmall)
            if (syncWarning.isNotBlank()) Text(syncWarning, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            else if (client != null) lastTaskSync?.let { Text("Synced · " + it.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            if (connection == null) {
                Column(
                    Modifier.weight(1f).imePadding().verticalScroll(rememberScrollState()).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Spacer(Modifier.height(12.dp))
                    Text("Connect your\nworkspace", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
                    Text("Connect your workspace to bring your tasks, conversations and reminders together.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Connect workspace", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            Text("Pair once. Your AI settings and tasks stay on your server.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            PairingStep("1", "Open your web workspace")
                            PairingStep("2", "Settings → Connected AI assistants → Android devices")
                            PairingStep("3", "Copy the workspace URL and create a device key. Enter both below.")
                            if (!manualPairing) {
                                OutlinedTextField(pairing, { pairing = it.take(4096) }, label = { Text("Pairing configuration") }, supportingText = { Text("Paste the full configuration or a device key.") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                            } else {
                                OutlinedTextField(server, { server = it }, label = { Text("HTTPS server URL") }, placeholder = { Text("https://your-workspace.example") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(token, { token = it }, label = { Text("Device key") }, supportingText = { Text("Create a device key in the web workspace.") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                            }
                            Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy && !updateRequired, onClick = { run {
                                if (!manualPairing && Connection.isDeviceKey(pairing)) {
                                    token = pairing.trim(); pairing = ""; manualPairing = true
                                    error = "Device key detected. Enter your workspace URL to continue."
                                    return@run
                                }
                                val conn = if (!manualPairing) Connection.fromPairing(pairing) else Connection.parse(server, token)
                                refresh(WorkspaceClient(conn)); DeviceConnection.save(this@WorkspaceActivity, conn)
                                token = ""; pairing = ""; connection = conn
                            } }) { Text(if (busy) "Connecting…" else "Connect") }
                            TextButton(modifier = Modifier.fillMaxWidth(), onClick = { if (!manualPairing && Connection.isDeviceKey(pairing)) { token = pairing.trim(); pairing = "" }; manualPairing = !manualPairing; error = "" }) { Text(if (manualPairing) "Paste combined pairing configuration instead" else "Enter workspace URL and device key", style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                    Text("Private by design · Self-hosted workspace", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tasks.coneale.bchbenjamin.in/docs/#android"))) }) { Text("Pairing help") }
                }
            } else if (client != null && settingsOpen && !updateRequired) {
                val revision = permissionRevision
                val notificationEnabled = remember(revision) { getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled() }
                val exactEnabled = remember(revision) { Build.VERSION.SDK_INT < 31 || getSystemService(AlarmManager::class.java).canScheduleExactAlarms() }
                NativeSettings(client, connection!!.server, labelsAvailable, busy, notificationEnabled = notificationEnabled, exactEnabled = exactEnabled,
                    onNotifications = { if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) requestReminderPermission()
                        else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) },
                    onExact = { if (Build.VERSION.SDK_INT >= 31) startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + packageName))) },
                    onTest = { WorkspaceReminders.testNotification(this@WorkspaceActivity) },
                    onRefresh = { run { refresh(client) } },
                    onAddLabel = { value -> run { client.request("/api/organization/lists","POST",JSONObject().put("name",value)); refresh(client) } },
                    onRenameLabel = { label -> labelTarget = label; labelDraft = label; labelAction = "rename"; settingsOpen = false },
                    onRemoveLabel = { label -> labelTarget = label; labelAction = "remove"; settingsOpen = false },
                    onDisconnect = {
                            DeviceConnection.clear(this@WorkspaceActivity); WorkspaceReminders.cancel(this@WorkspaceActivity)
                            tasks = emptyList(); lists = emptyList(); details = JSONObject(); reminders = emptyList(); lastTaskSync = null; syncWarning = ""; syncMessage = ""
                            connection = null; error = ""; updateRequired = false; updateRecommended = false; updateDismissed = false; listId = ""; status = "PENDING"; settingsOpen = false

                    })
            } else if (client != null && !updateRequired) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(when(status) { "VERIFY" -> "AI review"; "COMPLETED" -> "Completed"; else -> if (viewFilter == "All") "Inbox" else viewFilter }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    ExtendedFloatingActionButton(onClick = { if (!busy) { editing = null; editOpen = true } }, icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) }, text = { Text("Task") }, elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(modifier = Modifier.weight(1f), enabled = !busy, onClick = { run { refresh(client) } }) { Text("Refresh") }
                    OutlinedButton(modifier = Modifier.weight(1f), enabled = !busy, onClick = { run {
                        syncMessage = "Synchronizing messages…"
                        try { val result = JSONObject(client.sync()); refresh(client); syncMessage = if (result.optBoolean("busy")) "Message synchronization already running." else "${result.optInt("accepted")} messages accepted · ${result.optInt("failed")} failed batches" }
                        catch (e: Exception) { syncMessage = ""; throw e }
                    } }) { Text("Sync messages") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("All", "LOW", "NORMAL", "HIGH").forEach { p -> FilterChip(priorityFilter == p, { priorityFilter = p }, label = { Text(if (p == "All") "All priorities" else p.lowercase()) }) }
                }
                OutlinedTextField(search, { search = it }, placeholder = { Text("Search tasks") }, leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = "Search") }, singleLine = true, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth())
                if (labelAction.isNotEmpty()) AlertDialog(onDismissRequest = { if (!busy) labelAction = "" },
                    title = { Text(if (labelAction == "rename") "Rename label" else "Remove label?") },
                    text = { if (labelAction == "rename") OutlinedTextField(labelDraft, { labelDraft = it.take(60) }, singleLine = true, label = { Text("Label name") }) else Text("Remove $labelTarget? Your tasks will remain.") },
                    confirmButton = { TextButton(enabled = !busy && (labelAction != "rename" || labelDraft.isNotBlank()), onClick = { run {
                        val rename = labelAction == "rename"
                        val body = JSONObject().put("name", labelTarget)
                        if (rename) body.put("replacement", labelDraft.trim())
                        client.request("/api/organization/labels/" + if (rename) "rename" else "remove", "POST", body)
                        if (listId == labelTarget) listId = if (rename) labelDraft.trim() else ""
                        labelAction = ""; refresh(client)
                    } }) { Text(if (labelAction == "rename") "Save" else "Remove label") } },
                    dismissButton = { TextButton(onClick = { labelAction = "" }) { Text("Cancel") } })
                deleting?.let { task -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Delete task?") },
                    text = { Text(task.getString("title")) }, confirmButton = { TextButton(enabled = !busy, onClick = { run {
                        client.request("/api/tasks/" + task.taskId(), "DELETE"); deleting = null; refresh(client)
                    } }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }) }
                evidence?.let { entries -> AlertDialog(onDismissRequest = { evidence = null }, title = { Text("Source evidence") },
                    text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (linkedSources.isNotEmpty()) {
                            Text("Linked conversations", style = MaterialTheme.typography.titleMedium)
                            linkedSources.forEach { source ->
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(source.getString("label"), style = MaterialTheme.typography.titleSmall)
                                        val ignored = source.optBoolean("ignored")
                                        Text(source.optString("platform") + " · " + if (ignored) "Muted in Coneale Tasks" else if (source.optBoolean("excluded")) "Excluded by source settings" else "Included in task processing", style = MaterialTheme.typography.bodySmall)
                                        OutlinedButton(enabled = !busy, onClick = { run {
                                            sourceError = ""
                                            try {
                                                client.request("/api/tasks/$evidenceTaskId/sources", "POST", JSONObject().put("source",source.getString("id")).put("ignored",!ignored))
                                                linkedSources = JSONArray(client.request("/api/tasks/$evidenceTaskId/sources")).objects()
                                            } catch (e: Exception) { sourceError = safeWorkspaceError(e) }
                                        } }) { Text(if (ignored) "Unmute source" else "Mute source") }
                                    }
                                }
                            }
                            Text("Muted conversations are excluded from task extraction and connected assistants. Existing tasks stay intact. Messaging app notifications are unaffected.", style = MaterialTheme.typography.bodySmall)
                        }
                        if (sourceError.isNotBlank()) Text(sourceError, color = MaterialTheme.colorScheme.error)
                        if (entries.isEmpty()) Text("No linked message evidence.")
                        entries.forEach { entry ->
                            Text(if (entry.optBoolean("outgoing")) "You (sent)" else entry.optString("senderName").ifBlank { "Incoming message" }, style = MaterialTheme.typography.titleSmall)
                            Text(entry.optString("text"))
                            Text("Message ID: " + entry.optString("eventId") + "\n" + Instant.ofEpochMilli(entry.optLong("timestamp")).atZone(ZoneId.systemDefault()).toString(), style = MaterialTheme.typography.bodySmall)
                        }
                    } }, confirmButton = { TextButton(onClick = { evidence = null }) { Text("Done") } }) }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Inbox", "My Day", "Important", "Planned", "AI review", "Completed").forEach { view ->
                                val selected = when(view) { "AI review" -> status == "VERIFY"; "Completed" -> status == "COMPLETED"; "Inbox" -> status == "PENDING" && viewFilter == "All"; else -> status == "PENDING" && viewFilter == view }
                                FilterChip(selected, {
                                    status = when(view) { "AI review" -> "VERIFY"; "Completed" -> "COMPLETED"; else -> "PENDING" }
                                    viewFilter = if (view in listOf("My Day","Important","Planned")) view else "All"
                                    listId = ""
                                }, label = { Text(view) })
                            }
                        }
                    }
                    item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(listId.isEmpty(), { listId = "" }, label = { Text("All labels") })
                        labelsAvailable.forEach { label -> FilterChip(listId == label, { listId = if (listId == label) "" else label }, label = { Text(label) }) }
                    } }
                    items(reminders, key = { "reminder:" + it.getString("id") }) { r ->
                        ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                            Text("Reminder · " + r.getString("title"), style = MaterialTheme.typography.titleMedium)
                            TextButton(enabled = !busy, onClick = { run {
                                client.request("/api/organization/reminders/" + r.taskId() + "/ack", "POST", JSONObject().put("at", r.getString("at"))); reminders = client.reminders()
                            } }) { Text("Dismiss") }
                        } }
                    }
                    items(tasks.filter { t -> t.getString("status") == status && (listId.isEmpty() || labelsFor(details.optJSONObject(t.taskId()) ?: JSONObject()).contains(listId)) && (priorityFilter == "All" || t.optString("priority") == priorityFilter) && t.getString("title").contains(search, ignoreCase = true) && (viewFilter != "My Day" || t.stringOrNull("deadline") == LocalDate.now().toString()) && (viewFilter != "Important" || t.optString("priority") == "HIGH") && (viewFilter != "Planned" || t.stringOrNull("deadline") != null) }, key = { it.taskId() }) { t ->
                        val d = details.optJSONObject(t.taskId()) ?: JSONObject()
                        ElevatedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) { Column(Modifier.padding(horizontal=12.dp, vertical=8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            var expanded by remember(t.taskId()) { mutableStateOf(false) }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = status == "COMPLETED", enabled = !busy && status != "COMPLETED" && status != "VERIFY", onCheckedChange = { if (it) run {
                                    client.request("/api/tasks/" + t.taskId() + "/transition", "POST", JSONObject().put("from", status).put("to", "COMPLETED")); refresh(client)
                                } })
                                Column(Modifier.weight(1f).clickable { expanded = !expanded }.padding(vertical=8.dp)) {
                                    Text(t.getString("title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                                    val meta = listOfNotNull(t.getString("priority").takeIf { it != "NORMAL" }, t.stringOrNull("deadline")?.let { "Due " + it }).joinToString(" · ")
                                    if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Less" else "More") }
                            }
                            if (expanded || status == "VERIFY") {
                            d.optString("description").takeIf { it.isNotBlank() }?.let { Text(it.substringBefore("\n\nSource: ").take(240), style = MaterialTheme.typography.bodySmall) }
                            if (d.has("repeat") && !d.isNull("repeat")) Text("Repeating task")
                            d.stringOrNull("reminderAt")?.let { at ->
                                val schedule = d.optJSONObject("reminderRepeat")
                                Text("Reminder: " + runCatching { Instant.parse(at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd MMM, HH:mm")) }.getOrDefault(at) + (schedule?.let { " · Every " + it.optInt("interval") + " " + it.optString("unit").lowercase() + "(s)" } ?: ""), style = MaterialTheme.typography.bodySmall)
                            }
                            if (labelsFor(d).isNotEmpty()) Text(labelsFor(d).joinToString(" · "))
                            d.optJSONArray("subtasks")?.objects()?.let { steps -> if (steps.isNotEmpty()) Text("${steps.count { it.optBoolean("done") }}/${steps.size} steps") }
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { editing = t; editOpen = true }) { Text("Details") }
                                TextButton(enabled = !busy, onClick = { run {
                                    evidenceTaskId = t.taskId()
                                    sourceError = ""
                                    linkedSources = emptyList()
                                    evidence = JSONArray(client.request("/api/tasks/$evidenceTaskId/citations")).objects()
                                    try { linkedSources = JSONArray(client.request("/api/tasks/$evidenceTaskId/sources")).objects() }
                                    catch (e: Exception) { sourceError = "Source controls unavailable on this workspace version." }
                                } }) { Text("Source") }
                                if (status == "VERIFY") Button(enabled = !busy, onClick = { run {
                                    client.request("/api/tasks/" + t.taskId() + "/transition", "POST", JSONObject().put("from", status).put("to", "COMPLETED")); refresh(client)
                                } }) { Text(if (status == "PENDING") "Mark completed" else "Yes, Completed") }
                                if (status == "VERIFY") TextButton(enabled = !busy, onClick = { run {
                                    client.request("/api/tasks/" + t.taskId() + "/transition", "POST", JSONObject().put("from", "VERIFY").put("to", "PENDING")); refresh(client)
                                } }) { Text("Not done") }
                                TextButton(enabled = !busy, onClick = { deleting = t }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                            }
                            }
                        } }
                    }
                }
                if (editOpen) {
                    val current = editing
                    TaskEditor(current, current?.let { details.optJSONObject(it.taskId()) }, lists, listId, busy,
                        onClose = { editOpen = false },
                        onSave = { body -> run {
                            if (current == null) client.request("/api/tasks", "POST", body)
                            else client.request("/api/tasks/" + current.taskId(), "PUT", body)
                            editOpen = false; refresh(client)
                        } })
                }
            }
        }
    }

    @Composable private fun TaskEditor(task: JSONObject?, data: JSONObject?, lists: List<JSONObject>, selectedList: String, busy: Boolean, onClose: () -> Unit, onSave: (JSONObject) -> Unit) {
        var title by remember(task) { mutableStateOf(task?.optString("title") ?: "") }
        var deadline by remember(task) { mutableStateOf(task?.stringOrNull("deadline") ?: "") }
        var priority by remember(task) { mutableStateOf(task?.optString("priority") ?: "NORMAL") }
        var labels by remember(task) { mutableStateOf(run {
            val a = data?.optJSONArray("labels") ?: JSONArray()
            val legacy = lists.firstOrNull { it.optString("id") == data?.optString("listId") && it.optString("id") != "general" }?.optString("name")
            ((0 until a.length()).map { a.optString(it) } + listOfNotNull(legacy, selectedList.takeIf { task == null && it.isNotBlank() })).filter { it.isNotBlank() }.distinct().joinToString(", ")
        }) }
        var description by remember(task) { mutableStateOf(data?.optString("description") ?: "") }
        var notes by remember(task) { mutableStateOf(data?.optString("notes") ?: "") }
        var repeat by remember(task) { mutableStateOf(data?.optJSONObject("repeat")?.optString("unit") ?: "") }
        var interval by remember(task) { mutableStateOf(data?.optJSONObject("repeat")?.optInt("interval")?.toString() ?: "1") }
        var reminder by remember(task) { mutableStateOf(data?.stringOrNull("reminderAt")?.let { runCatching { Instant.parse(it).atZone(ZoneId.systemDefault()).toLocalDateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")) }.getOrDefault("") } ?: "") }
        var reminderRepeat by remember(task) { mutableStateOf(data?.optJSONObject("reminderRepeat")?.optString("unit") ?: "") }
        var reminderInterval by remember(task) { mutableStateOf(data?.optJSONObject("reminderRepeat")?.optInt("interval")?.toString() ?: "1") }
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
        var steps by remember(task) { mutableStateOf(data?.optJSONArray("subtasks")?.objects()?.map { it.getString("title") to it.optBoolean("done") } ?: emptyList()) }
        var step by remember { mutableStateOf("") }
        var validation by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { if (!busy) onClose() }, title = { Text(if (task == null) "New task" else "Task details") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(500) }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                        val initial = runCatching { LocalDate.parse(deadline) }.getOrDefault(LocalDate.now())
                        DatePickerDialog(this@WorkspaceActivity, { _, y, m, d -> deadline = LocalDate.of(y,m+1,d).toString() }, initial.year,initial.monthValue-1,initial.dayOfMonth).show()
                    }) { Text(if (deadline.isBlank()) "Choose deadline" else deadline) }
                    if (deadline.isNotBlank()) TextButton(onClick = { deadline = "" }) { Text("Clear") }
                }
                Text("Priority")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("LOW", "NORMAL", "HIGH").forEach { p -> FilterChip(priority == p, { priority = p }, label = { Text(p.lowercase()) }) }
                }
                OutlinedTextField(labels, { labels = it.take(1800) }, label = { Text("Labels, comma separated") })
                OutlinedTextField(description, { description = it.take(20000) }, label = { Text("Description") })
                OutlinedTextField(notes, { notes = it.take(20000) }, label = { Text("Notes") })
                Text("Subtasks")
                steps.forEachIndexed { i, entry ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(entry.second, { checked -> steps = steps.mapIndexed { n, s -> if (n == i) s.first to checked else s } })
                        Text(entry.first, Modifier.weight(1f))
                        TextButton(onClick = { steps = steps.filterIndexed { n, _ -> n != i } }) { Text("Remove") }
                    }
                }
                OutlinedTextField(step, { step = it.take(500) }, label = { Text("New step") })
                TextButton(enabled = step.isNotBlank() && steps.size < 100, onClick = { steps = steps + (step.trim() to false); step = "" }) { Text("Add step") }
                Text("Repeat task")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("" to "Never", "DAY" to "Daily", "WEEK" to "Weekly", "MONTH" to "Monthly", "YEAR" to "Yearly").forEach { (unit,label) ->
                        FilterChip(repeat == unit, { repeat = unit }, label = { Text(label) })
                    }
                }
                if (repeat.isNotEmpty()) OutlinedTextField(interval, { interval = it }, label = { Text("Repeat interval") }, singleLine = true)
                Text("Reminder schedule", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = {
                    val initial = runCatching { LocalDateTime.parse(reminder) }.getOrDefault(LocalDateTime.now().plusHours(1))
                    DatePickerDialog(this@WorkspaceActivity, { _, year, month, day ->
                        TimePickerDialog(this@WorkspaceActivity, { _, hour, minute ->
                            reminder = LocalDateTime.of(year, month + 1, day, hour, minute).format(formatter)
                        }, initial.hour, initial.minute, android.text.format.DateFormat.is24HourFormat(this@WorkspaceActivity)).show()
                    }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
                }) { Text(if (reminder.isBlank()) "Choose date and time" else reminder.replace('T',' ')) }
                if (reminder.isNotBlank()) {
                    Text("Repeat reminder")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("" to "Once", "DAY" to "Daily", "WEEK" to "Weekly", "MONTH" to "Monthly", "YEAR" to "Yearly").forEach { (unit, title) ->
                            FilterChip(reminderRepeat == unit, { reminderRepeat = unit }, label = { Text(title) })
                        }
                    }
                    if (reminderRepeat.isNotEmpty()) OutlinedTextField(reminderInterval, { reminderInterval = it }, label = { Text("Every " + reminderRepeat.lowercase() + "(s)") }, singleLine = true)
                    TextButton(onClick = { reminder = ""; reminderRepeat = "" }) { Text("Remove reminder") }
                }
                Text("Reminders repeat until completion. Notification delivery depends on Android permissions and connectivity.", style = MaterialTheme.typography.bodySmall)
                if (validation.isNotEmpty()) Text(validation, color = MaterialTheme.colorScheme.error)
            } },
            confirmButton = { Button(enabled = !busy, onClick = {
                try {
                    require(title.isNotBlank()) { "Enter a title" }
                    if (deadline.isNotBlank()) LocalDate.parse(deadline)
                    val n = interval.toIntOrNull()
                    require(repeat.isEmpty() || deadline.isNotBlank() && n != null && n in 1..365) { "Recurring tasks need a deadline and an interval from 1 to 365" }
                    val labelList = labels.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                    require(labelList.size <= 30 && labelList.all { it.length <= 60 }) { "Use up to 30 labels, each at most 60 characters" }
                    val ri = reminderInterval.toIntOrNull()
                    require(reminderRepeat.isEmpty() || reminder.isNotBlank() && ri != null && ri in 1..365) { "Reminder interval must be 1–365" }
                    val at = if (reminder.isBlank()) null else LocalDateTime.parse(reminder).atZone(ZoneId.systemDefault()).toInstant().toString()
                    val d = JSONObject().put("listId", "general").put("description", description).put("notes", notes)
                        .put("labels", JSONArray(labelList)).put("subtasks", JSONArray(steps.map { JSONObject().put("title", it.first).put("done", it.second) }))
                        .put("repeat", if (repeat.isEmpty()) JSONObject.NULL else JSONObject().put("unit", repeat).put("interval", n))
                        .put("reminderAt", at ?: JSONObject.NULL).put("reminderRepeat", if (reminderRepeat.isEmpty() || at == null) JSONObject.NULL else JSONObject().put("unit", reminderRepeat).put("interval", ri)).put("zone", ZoneId.systemDefault().id)
                    validation = ""
                    onSave(JSONObject().put("title", title.trim()).put("deadline", if (deadline.isBlank()) JSONObject.NULL else deadline).put("priority", priority).put("details", d))
                } catch (e: Exception) { validation = "Invalid task details. Check the date, reminder and other fields." }
            }) { Text("Save") } },
            dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Cancel") } })
    }
}
