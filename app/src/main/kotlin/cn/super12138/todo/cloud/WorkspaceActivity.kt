package cn.super12138.todo.cloud

import android.Manifest
import android.os.Bundle
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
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
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { Workspace() } } }
    }
    @Composable private fun Workspace() {
        val scope = rememberCoroutineScope()
        var connection by remember { mutableStateOf(DeviceConnection.read(this)) }
        var server by remember { mutableStateOf("") }
        var token by remember { mutableStateOf("") }
        var error by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var tasks by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
        var lists by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
        var details by remember { mutableStateOf(JSONObject()) }
        var reminders by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
        var listId by remember { mutableStateOf("") }
        var status by remember { mutableStateOf("PENDING") }
        var newList by remember { mutableStateOf("") }
        var editing by remember { mutableStateOf<JSONObject?>(null) }
        var editOpen by remember { mutableStateOf(false) }
        val client = connection?.let { WorkspaceClient(it) }
        suspend fun refresh(c: WorkspaceClient) {
            val nextTasks = c.tasks(); val nextLists = c.lists(); val nextDetails = c.details()
            tasks = nextTasks; lists = nextLists; details = nextDetails; reminders = c.reminders()
        }
        fun run(block: suspend () -> Unit) {
            if (busy) return
            scope.launch {
                busy = true; error = ""
                try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Request failed" }
                finally { busy = false }
            }
        }
        LaunchedEffect(connection) {
            val conn = connection ?: return@LaunchedEffect
            val c = WorkspaceClient(conn)
            try { refresh(c); WorkspaceReminders.schedule(this@WorkspaceActivity) }
            catch (e: Exception) { if (e is CancellationException) throw e; error = e.message ?: "Connection unavailable" }
            while (true) {
                try { reminders = c.reminders(); WorkspaceReminders.check(this@WorkspaceActivity, conn) }
                catch (e: Exception) { if (e is CancellationException) throw e }
                delay(30000)
            }
        }
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Coneale Tasks", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { finish() }) { Text("Back") }
            }
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (connection == null) {
                Column(
                    Modifier.weight(1f).imePadding().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Connect to your own Coneale workspace. Create an Android device key in the web dashboard's Settings.")
                    OutlinedTextField(server, { server = it }, label = { Text("HTTPS server URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(token, { token = it }, label = { Text("Device key") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(enabled = !busy, onClick = { run {
                        val conn = Connection.parse(server, token)
                        refresh(WorkspaceClient(conn)); DeviceConnection.save(this@WorkspaceActivity, conn)
                        token = ""; connection = conn
                    } }) { Text("Connect") }
                }
            } else if (client != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !busy, onClick = { editing = null; editOpen = true }) { Text("Add task") }
                    OutlinedButton(enabled = !busy, onClick = { run { refresh(client) } }) { Text("Refresh") }
                    TextButton(enabled = !busy, onClick = {
                        DeviceConnection.clear(this@WorkspaceActivity); WorkspaceReminders.cancel(this@WorkspaceActivity)
                        tasks = emptyList(); lists = emptyList(); details = JSONObject(); reminders = emptyList()
                        connection = null; error = ""; listId = ""; status = "PENDING"
                    }) { Text("Disconnect") }
                }
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    OutlinedButton(onClick = { notifications.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Enable reminders") }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(newList, { newList = it.take(80) }, label = { Text("New list") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(enabled = !busy && newList.isNotBlank(), onClick = { run {
                        val l = JSONObject(client.request("/api/organization/lists", "POST", JSONObject().put("name", newList.trim())))
                        newList = ""; listId = l.getString("id"); refresh(client)
                    } }) { Text("Create") }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(listId.isEmpty(), { listId = "" }, label = { Text("All lists") })
                        FilterChip(status == "PENDING", { status = "PENDING" }, label = { Text("Pending") })
                        FilterChip(status == "VERIFY", { status = "VERIFY" }, label = { Text("Review") })
                    } }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(status == "COMPLETED", { status = "COMPLETED" }, label = { Text("Completed") })
                        TextButton(onClick = { listId = ""; status = "PENDING" }) { Text("Reset") }
                    } }
                    items(lists, key = { "list:" + it.getString("id") }) { l ->
                        FilterChip(listId == l.getString("id"), { listId = l.getString("id") }, label = { Text(l.getString("name")) })
                    }
                    items(reminders, key = { "reminder:" + it.getString("id") }) { r ->
                        ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                            Text("Reminder · " + r.getString("title"), style = MaterialTheme.typography.titleMedium)
                            TextButton(enabled = !busy, onClick = { run {
                                client.request("/api/organization/reminders/" + r.taskId() + "/ack", "POST", JSONObject().put("at", r.getString("at"))); reminders = client.reminders()
                            } }) { Text("Dismiss") }
                        } }
                    }
                    items(tasks.filter { t -> t.getString("status") == status && (listId.isEmpty() || (details.optJSONObject(t.taskId())?.optString("listId", "general") ?: "general") == listId) }, key = { it.taskId() }) { t ->
                        val d = details.optJSONObject(t.taskId()) ?: JSONObject()
                        ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(t.getString("title"), style = MaterialTheme.typography.titleMedium)
                            Text(t.getString("priority") + " · " + (t.stringOrNull("deadline") ?: "No deadline"))
                            if (d.has("repeat") && !d.isNull("repeat")) Text("Repeats")
                            d.optJSONArray("labels")?.let { a -> if (a.length() > 0) Text((0 until a.length()).joinToString(" · ") { a.getString(it) }) }
                            d.optJSONArray("subtasks")?.objects()?.let { steps -> if (steps.isNotEmpty()) Text("${steps.count { it.optBoolean("done") }}/${steps.size} steps") }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { editing = t; editOpen = true }) { Text("Details") }
                                if (status != "COMPLETED") Button(enabled = !busy, onClick = { run {
                                    client.request("/api/tasks/" + t.taskId() + "/transition", "POST", JSONObject().put("from", status).put("to", if (status == "PENDING") "VERIFY" else "COMPLETED")); refresh(client)
                                } }) { Text(if (status == "PENDING") "Review" else "Confirm done") }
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
        var list by remember(task) { mutableStateOf(data?.optString("listId", "general") ?: selectedList.ifEmpty { "general" }) }
        var labels by remember(task) { mutableStateOf(data?.optJSONArray("labels")?.let { a -> (0 until a.length()).joinToString(", ") { a.getString(it) } } ?: "") }
        var description by remember(task) { mutableStateOf(data?.optString("description") ?: "") }
        var notes by remember(task) { mutableStateOf(data?.optString("notes") ?: "") }
        var repeat by remember(task) { mutableStateOf(data?.optJSONObject("repeat")?.optString("unit") ?: "") }
        var interval by remember(task) { mutableStateOf(data?.optJSONObject("repeat")?.optInt("interval")?.toString() ?: "1") }
        var reminder by remember(task) { mutableStateOf(data?.stringOrNull("reminderAt")?.let { runCatching { Instant.parse(it).atZone(ZoneId.systemDefault()).toLocalDateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")) }.getOrDefault("") } ?: "") }
        var steps by remember(task) { mutableStateOf(data?.optJSONArray("subtasks")?.objects()?.map { it.getString("title") to it.optBoolean("done") } ?: emptyList()) }
        var step by remember { mutableStateOf("") }
        var validation by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { if (!busy) onClose() }, title = { Text(if (task == null) "New task" else "Task details") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(500) }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(deadline, { deadline = it }, label = { Text("Deadline (YYYY-MM-DD)") }, singleLine = true)
                Text("Priority")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("LOW", "NORMAL", "HIGH").forEach { p -> FilterChip(priority == p, { priority = p }, label = { Text(p.lowercase()) }) }
                }
                Text("List")
                lists.forEach { l -> FilterChip(list == l.getString("id"), { list = l.getString("id") }, label = { Text(l.getString("name")) }) }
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
                Text("Repeat")
                listOf("", "DAY", "WEEK", "MONTH", "YEAR").forEach { unit ->
                    FilterChip(repeat == unit, { repeat = unit }, label = { Text(unit.ifEmpty { "Never" }.lowercase()) })
                }
                if (repeat.isNotEmpty()) OutlinedTextField(interval, { interval = it }, label = { Text("Repeat interval") }, singleLine = true)
                OutlinedTextField(reminder, { reminder = it }, label = { Text("Reminder (YYYY-MM-DDTHH:mm)") }, singleLine = true)
                Text("Reminder time uses your device's time zone. Background delivery may be delayed by Android.", style = MaterialTheme.typography.bodySmall)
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
                    val at = if (reminder.isBlank()) null else LocalDateTime.parse(reminder).atZone(ZoneId.systemDefault()).toInstant().toString()
                    val d = JSONObject().put("listId", list).put("description", description).put("notes", notes)
                        .put("labels", JSONArray(labelList)).put("subtasks", JSONArray(steps.map { JSONObject().put("title", it.first).put("done", it.second) }))
                        .put("repeat", if (repeat.isEmpty()) JSONObject.NULL else JSONObject().put("unit", repeat).put("interval", n))
                        .put("reminderAt", at ?: JSONObject.NULL).put("zone", ZoneId.systemDefault().id)
                    validation = ""
                    onSave(JSONObject().put("title", title.trim()).put("deadline", if (deadline.isBlank()) JSONObject.NULL else deadline).put("priority", priority).put("details", d))
                } catch (e: Exception) { validation = e.message ?: "Invalid details" }
            }) { Text("Save") } },
            dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Cancel") } })
    }
}
