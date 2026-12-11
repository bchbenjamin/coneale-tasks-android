package com.coneale.tasks.cloud

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

@Composable internal fun NativeSettings(client: WorkspaceClient, server: String, labels: List<String>, parentBusy: Boolean,
 onNotifications:()->Unit,onExact:()->Unit,onTest:()->Unit,onRefresh:()->Unit,onAddLabel:(String)->Unit,
 onRenameLabel:(String)->Unit,onRemoveLabel:(String)->Unit,onDisconnect:()->Unit, notificationEnabled:Boolean, exactEnabled:Boolean) {
 val scope=rememberCoroutineScope()
 var page by remember { mutableStateOf("") }
 var busy by remember { mutableStateOf(false) }
 var message by remember { mutableStateOf("") }
 var schedule by remember { mutableStateOf<JSONObject?>(null) }
 var filters by remember { mutableStateOf<JSONObject?>(null) }
 var conversations by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
 var search by remember { mutableStateOf("") }
 var pageIndex by remember { mutableIntStateOf(0) }
 var accounts by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
 var history by remember { mutableStateOf<JSONObject?>(null) }
 var memory by remember { mutableStateOf<JSONObject?>(null) }
 var draft by remember { mutableStateOf("") }
 var newLabel by remember { mutableStateOf("") }
 var confirm by remember { mutableStateOf(false) }
 var menu by remember { mutableStateOf("") }
 fun work(action:suspend ()->Unit) { if(busy)return;scope.launch{busy=true;message="";try{action()}catch(e:CancellationException){throw e}catch(e:Exception){message=safeWorkspaceError(e)}finally{busy=false}} }
 LaunchedEffect(page) {
  message=""
  try { when(page) {
   "Synchronization" -> { schedule=JSONObject(client.request("/api/sync-settings"));history=JSONObject(client.request("/api/history-policy")) }
   "Conversations" -> {filters=JSONObject(client.request("/api/sources/filters"));accounts=org.json.JSONArray(client.request("/api/sources/accounts")).objects()
    val rows=mutableListOf<JSONObject>();for(offset in 0..100000 step 1000){val batch=org.json.JSONArray(client.request("/api/sources?limit=1000&offset=$offset")).objects();rows.addAll(batch);if(batch.size<1000)break};conversations=rows }
   "Task memory" -> { memory=JSONObject(client.request("/api/task-memory"));draft=memory!!.optString("instructions") }
  }} catch(e:CancellationException){throw e}catch(e:Exception){message=safeWorkspaceError(e)}
 }
 androidx.activity.compose.BackHandler(enabled=page.isNotEmpty()){page=""}
 Column(Modifier.fillMaxWidth().weightlessScroll(), verticalArrangement=Arrangement.spacedBy(14.dp)) {
  if(page.isEmpty()){
   Text("Workspace",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
   Text(server,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
   SettingsEntry("Synchronization","Import schedule, history and manual sync"){page="Synchronization"}
   SettingsEntry("Conversations","Muted and low-priority source policy"){page="Conversations"}
   SettingsEntry("Task memory","Shared AI instructions and preferences"){page="Task memory"}
   SettingsEntry("Labels","Organize and manage labels"){page="Labels"}
   HorizontalDivider()
   Text("This device",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
   SettingsEntry("Notifications",if(notificationEnabled)"Enabled" else "Permission needed"){page="Notifications"}
   SettingsEntry("About and connection","Build, refresh and disconnect"){page="Connection"}
  } else {
   TextButton(onClick={page=""}){Text("‹ All settings")}
   Text(page,style=MaterialTheme.typography.headlineSmall)
   if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
   when(page){
    "Notifications" -> {
     ListItem(headlineContent={Text("Task notifications")},supportingContent={Text(if(notificationEnabled)"Allowed by Android" else "Disabled by Android")},trailingContent={Switch(checked=notificationEnabled,onCheckedChange={onNotifications()})})
     Button(enabled=notificationEnabled,onClick=onTest){Text("Send test notification")}
     ListItem(headlineContent={Text("Precise reminders")},supportingContent={Text(if(exactEnabled)"Exact alarms allowed" else "Android may delay reminders")},trailingContent={Switch(checked=exactEnabled,onCheckedChange={onExact()})})
     Text("Notifications use your server reminder schedule. Network and Android battery restrictions can delay delivery.",style=MaterialTheme.typography.bodySmall)
    }
    "Synchronization" -> {
     schedule?.let { s ->
      val enabled=s.optBoolean("enabled",true)
      ListItem(headlineContent={Text("Automatic synchronization")},trailingContent={Switch(enabled=!busy,checked=enabled,onCheckedChange={v->work{schedule=JSONObject(client.request("/api/sync-settings","PUT",JSONObject().put("minutes",s.optInt("minutes",360)).put("enabled",v)))}})})
      Text("Check for new messages",style=MaterialTheme.typography.titleSmall)
      listOf(15,30,60,180,360,720,1440).chunked(3).forEach{group->Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){group.forEach{minutes->FilterChip(selected=s.optInt("minutes")==minutes,onClick={work{schedule=JSONObject(client.request("/api/sync-settings","PUT",JSONObject().put("minutes",minutes).put("enabled",enabled)))}},label={Text(if(minutes<60)"${minutes}m" else "${minutes/60}h")},enabled=!busy)}}}
     }
     history?.let{h->Text("Historical message range",style=MaterialTheme.typography.titleSmall);listOf(1,7,14,30,90,365,0).chunked(3).forEach{group->Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){group.forEach{days->FilterChip(selected=h.optInt("days")==days,onClick={work{history=JSONObject(client.request("/api/history-policy","PUT",JSONObject().put("days",days)))}},label={Text(if(days==0)"All" else "${days}d")},enabled=!busy)}}}}
     Button(enabled=!busy,onClick={work{val r=JSONObject(client.sync());message=if(r.optBoolean("busy"))"Already synchronizing" else "${r.optInt("accepted")} messages accepted";onRefresh()}}){Text("Sync messages now")}
     OutlinedButton(enabled=!busy,onClick={work{val r=JSONObject(client.request("/api/sync-settings/retry-failed","POST"));message="${r.optInt("queued")} imports queued"}}){Text("Retry failed imports")}
    }
    "Conversations" -> { filters?.let{f->listOf("excludeMuted" to "Exclude muted conversations","excludeLowPriority" to "Exclude low-priority conversations").forEach{(key,title)->ListItem(headlineContent={Text(title)},trailingContent={Switch(checked=f.optBoolean(key),enabled=!busy,onCheckedChange={v->work{client.request("/api/sources/filters","PUT",JSONObject(f.toString()).put(key,v));filters=JSONObject(client.request("/api/sources/filters"))}})})};Text("These filters apply to automatic extraction and MCP.",style=MaterialTheme.typography.bodySmall)}
     if(accounts.isNotEmpty()){Text("Connected accounts",style=MaterialTheme.typography.titleMedium)
      accounts.forEach { a->ListItem(headlineContent={Text(a.optString("platform"))},supportingContent={Text(if(a.optBoolean("excluded"))"Excluded" else "Included")},trailingContent={Switch(checked=!a.optBoolean("excluded"),enabled=!busy,onCheckedChange={v->work{client.request("/api/sources/accounts","PATCH",JSONObject().put("id",a.optString("id")).put("ignored",!v));accounts=org.json.JSONArray(client.request("/api/sources/accounts")).objects()}})})}}
     Text("Conversations",style=MaterialTheme.typography.titleMedium)
     OutlinedTextField(search,{search=it;pageIndex=0},singleLine=true,modifier=Modifier.fillMaxWidth(),label={Text("Search conversations")})
     val matches=conversations.filter{(it.optString("label")+" "+it.optString("platform")).contains(search,ignoreCase=true)}
     matches.drop(pageIndex*30).take(30).forEach { chat->ListItem(headlineContent={Text(chat.optString("label"))},supportingContent={Text(chat.optString("platform")+" · "+if(chat.optBoolean("ignored"))"Muted" else if(chat.optBoolean("excluded"))"Excluded by policy" else "Included")},trailingContent={Switch(checked=!chat.optBoolean("ignored"),enabled=!busy,onCheckedChange={v->work{
      client.request("/api/sources","PATCH",JSONObject().put("id",chat.optString("id")).put("ignored",!v))
      conversations=conversations.map{if(it.optString("id")==chat.optString("id"))JSONObject(it.toString()).put("ignored",!v) else it}
     }})})}
     Row(verticalAlignment=Alignment.CenterVertically){TextButton(enabled=pageIndex>0,onClick={pageIndex--}){Text("Previous")};Text("${matches.size} chats",Modifier.weight(1f));TextButton(enabled=(pageIndex+1)*30<matches.size,onClick={pageIndex++}){Text("Next")}}
    }
    "Task memory" -> { Text("Instructions used by automatic extraction and authorized MCP assistants.");OutlinedTextField(draft,{draft=it.take(12000)},modifier=Modifier.fillMaxWidth().heightIn(min=180.dp),label={Text("Instructions")},enabled=memory!=null&&!busy);Button(enabled=memory!=null&&!busy&&draft!=memory?.optString("instructions"),onClick={work{val m=memory?:return@work;memory=JSONObject(client.request("/api/task-memory","PUT",JSONObject().put("instructions",draft).put("expectedRevision",m.optLong("revision"))));draft=memory!!.optString("instructions");message="Saved"}}){Text("Save instructions")} }
    "Labels" -> {OutlinedTextField(newLabel,{newLabel=it.take(60)},label={Text("New label")},modifier=Modifier.fillMaxWidth(),singleLine=true);Button(enabled=!parentBusy&&newLabel.isNotBlank(),onClick={onAddLabel(newLabel.trim());newLabel=""}){Text("Add label")};labels.forEach{label->ListItem(headlineContent={Text(label)},trailingContent={Box{TextButton(onClick={menu=label}){Text("⋮")};DropdownMenu(expanded=menu==label,onDismissRequest={menu=""}){DropdownMenuItem(text={Text("Rename")},onClick={menu="";onRenameLabel(label)});DropdownMenuItem(text={Text("Remove")},onClick={menu="";onRemoveLabel(label)})}}})}}
    "Connection" -> {Text(server);Text("Build "+com.coneale.tasks.BuildConfig.VERSION_CODE);OutlinedButton(enabled=!parentBusy,onClick=onRefresh){Text("Refresh task board")};TextButton(onClick={confirm=true}){Text("Disconnect device",color=MaterialTheme.colorScheme.error)}}
   }
   if(message.isNotEmpty())Text(message,style=MaterialTheme.typography.bodyMedium)
  }
 }
 if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Disconnect this device?")},text={Text("Your server-side tasks remain intact.")},confirmButton={TextButton(onClick={confirm=false;onDisconnect()}){Text("Disconnect")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
}
@Composable private fun Modifier.weightlessScroll():Modifier = this.verticalScroll(rememberScrollState()).padding(bottom=24.dp)
@Composable private fun SettingsEntry(title:String,subtitle:String,open:()->Unit){
 Surface(onClick=open,shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainerLow){ListItem(headlineContent={Text(title)},supportingContent={Text(subtitle)},trailingContent={Text("›",style=MaterialTheme.typography.titleLarge)},colors=ListItemDefaults.colors(containerColor=MaterialTheme.colorScheme.surfaceContainerLow))}
}
