package com.bensalk.lgremote.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bensalk.lgremote.data.Scene
import com.bensalk.lgremote.data.SceneStep
import com.bensalk.lgremote.data.Schedule
import com.bensalk.lgremote.extras.Scheduler
import com.bensalk.lgremote.tv.TvManager
import com.bensalk.lgremote.ui.theme.Lg
import java.util.UUID

/** Scenes (several TV actions in one tap) and scheduled actions. */
@Composable
fun AutomationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { TvManager.automation }
    var version by remember { mutableIntStateOf(0) }
    val scenes = remember(version) { store.scenes() }
    val schedules = remember(version) { store.schedules() }
    var editingScene by remember { mutableStateOf<Scene?>(null) }
    var addingSchedule by remember { mutableStateOf(false) }

    editingScene?.let { scene ->
        SceneEditor(
            initial = scene,
            onCancel = { editingScene = null },
            onSave = { saved ->
                val list = scenes.filterNot { it.id == saved.id } + saved
                store.saveScenes(list.sortedBy { it.name.lowercase() })
                TvManager.registerShortcuts()
                editingScene = null
                version++
            },
        )
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Lg.Bg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Lg.Text) }
            Text("Scenes & schedules", color = Lg.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        Heading("Scenes")
        Text(
            "One tap runs several actions, like \"Movie night\": HDMI 2, Cinema mode, volume 15. Tap the house icon to add one to your home screen.",
            color = Lg.Dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp),
        )
        scenes.forEach { scene ->
            Card {
                Column(Modifier.weight(1f)) {
                    Text(scene.name, color = Lg.Text, fontSize = 15.sp)
                    Text(
                        scene.steps.joinToString(" · ") { it.label }.ifBlank { "No steps" },
                        color = Lg.Dim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { TvManager.playScene(scene) }) {
                    Icon(Icons.Filled.PlayArrow, "Run ${scene.name}", tint = Lg.Accent)
                }
                IconButton(onClick = { TvManager.pinScene(scene) }) {
                    Icon(Icons.Filled.Home, "Add ${scene.name} to home screen", tint = Lg.Dim)
                }
                IconButton(onClick = { editingScene = scene }) {
                    Icon(Icons.Filled.Edit, "Edit ${scene.name}", tint = Lg.Dim)
                }
                IconButton(onClick = {
                    store.saveScenes(scenes.filterNot { it.id == scene.id })
                    // Scheduled actions that used this scene go too.
                    store.schedules().filter { it.sceneId == scene.id }.forEach { Scheduler.cancel(context, it.id) }
                    store.saveSchedules(store.schedules().filterNot { it.sceneId == scene.id })
                    TvManager.registerShortcuts()
                    version++
                }) { Icon(Icons.Filled.Delete, "Delete ${scene.name}", tint = Lg.Dim) }
            }
        }
        AddRow("New scene") { editingScene = Scene(UUID.randomUUID().toString(), "", emptyList()) }

        Heading("Scheduled actions")
        Text(
            "Turn the TV off, on, or run a scene at a set time. The TV must be on the same Wi-Fi as this phone.",
            color = Lg.Dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp),
        )
        if (Build.VERSION.SDK_INT >= 31 && !Scheduler.canBeExact(context) && schedules.isNotEmpty()) {
            Card(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                )
            }) {
                Column(Modifier.weight(1f)) {
                    Text("Allow exact times", color = Lg.Accent, fontSize = 14.sp)
                    Text(
                        "Without this, the phone may run actions a few minutes late. Tap to allow \"Alarms & reminders\".",
                        color = Lg.Dim, fontSize = 12.sp,
                    )
                }
            }
        }
        schedules.forEach { s ->
            val sceneName = scenes.firstOrNull { it.id == s.sceneId }?.name
            Card {
                Column(Modifier.weight(1f)) {
                    Text(
                        "%02d:%02d  ·  %s".format(s.hour, s.minute, daysText(s.days)),
                        color = if (s.enabled) Lg.Text else Lg.Dim, fontSize = 15.sp,
                    )
                    Text(actionText(s.action, sceneName), color = Lg.Dim, fontSize = 12.sp)
                }
                Switch(
                    checked = s.enabled,
                    onCheckedChange = { on ->
                        val updated = s.copy(enabled = on)
                        store.saveSchedules(schedules.map { if (it.id == s.id) updated else it })
                        Scheduler.schedule(context, updated)
                        version++
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = Lg.Red),
                )
                IconButton(onClick = {
                    Scheduler.cancel(context, s.id)
                    store.saveSchedules(schedules.filterNot { it.id == s.id })
                    version++
                }) { Icon(Icons.Filled.Delete, "Delete", tint = Lg.Dim) }
            }
        }
        AddRow("Add scheduled action") { addingSchedule = true }
        Spacer(Modifier.height(24.dp))
    }

    if (addingSchedule) {
        ScheduleDialog(
            scenes = scenes,
            onDismiss = { addingSchedule = false },
            onSave = { s ->
                store.saveSchedules(schedules + s)
                Scheduler.schedule(context, s)
                addingSchedule = false
                version++
            },
        )
    }
}

// ─────────────────────────────────────────────────────────────── scene editor

@Composable
private fun SceneEditor(initial: Scene, onCancel: () -> Unit, onSave: (Scene) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var steps by remember { mutableStateOf(initial.steps) }
    var picking by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler { onCancel() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Lg.Bg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cancel", tint = Lg.Text) }
            Text(
                if (initial.name.isBlank()) "New scene" else "Edit scene",
                color = Lg.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
            )
            TextButton(
                enabled = name.isNotBlank() && steps.isNotEmpty(),
                onClick = { onSave(initial.copy(name = name.trim(), steps = steps)) },
            ) { Text("Save", color = if (name.isNotBlank() && steps.isNotEmpty()) Lg.Accent else Lg.Faint) }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Scene name") },
            placeholder = { Text("Movie night") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Heading("Steps (run in this order)")
        steps.forEachIndexed { i, step ->
            Card {
                Text("${i + 1}.  ${step.label}", color = Lg.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { steps = steps.filterIndexed { j, _ -> j != i } }) {
                    Icon(Icons.Filled.Close, "Remove step", tint = Lg.Dim)
                }
            }
        }
        AddRow("Add step") { picking = true }
    }

    if (picking) {
        StepPicker(
            onDismiss = { picking = false },
            onPick = { step ->
                // "Turn TV on" always goes first.
                steps = if (step.type == "power_on") listOf(step) + steps.filterNot { it.type == "power_on" } else steps + step
                picking = false
            },
        )
    }
}

private val PICTURE_MODES = listOf("vivid" to "Vivid", "standard" to "Standard", "cinema" to "Cinema", "sport" to "Sport", "game" to "Game")
private val SOUND_OUTPUTS = listOf(
    "tv_speaker" to "TV Speaker", "bluetooth_soundbar" to "Bluetooth", "optical" to "Optical", "external_arc" to "HDMI ARC",
)

@Composable
private fun StepPicker(onDismiss: () -> Unit, onPick: (SceneStep) -> Unit) {
    val state by TvManager.state.collectAsState()
    var type by remember { mutableStateOf<String?>(null) }
    var volume by remember { mutableFloatStateOf(15f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Lg.Surface,
        title = {
            Text(
                when (type) {
                    null -> "Add a step"
                    "app" -> "Open which app?"
                    "input" -> "Switch to which input?"
                    "picture" -> "Picture mode"
                    "sound" -> "Sound output"
                    "volume" -> "Volume"
                    else -> ""
                },
                color = Lg.Text,
            )
        },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                when (type) {
                    null -> {
                        Option("Turn TV on") { onPick(SceneStep("power_on", "", "Turn TV on")) }
                        Option("Open an app") { type = "app" }
                        Option("Switch input (HDMI…)") { type = "input" }
                        Option("Picture mode") { type = "picture" }
                        Option("Set volume") { type = "volume" }
                        Option("Sound output") { type = "sound" }
                        Option("Mute") { onPick(SceneStep("mute", "", "Mute")) }
                        Option("Unmute") { onPick(SceneStep("unmute", "", "Unmute")) }
                    }
                    "app" -> if (state.apps.isEmpty()) {
                        Text("Connect to the TV first to see its apps.", color = Lg.Dim)
                    } else {
                        state.apps.sortedBy { it.title.lowercase() }.forEach { app ->
                            Option(app.title) { onPick(SceneStep("app", app.id, "Open ${app.title}")) }
                        }
                    }
                    "input" -> if (state.inputs.isEmpty()) {
                        Text("Connect to the TV first to see its inputs.", color = Lg.Dim)
                    } else {
                        state.inputs.forEach { input ->
                            Option(input.label) { onPick(SceneStep("input", input.id, "Switch to ${input.label}")) }
                        }
                    }
                    "picture" -> PICTURE_MODES.forEach { (id, label) ->
                        Option(label) { onPick(SceneStep("picture", id, "$label picture")) }
                    }
                    "sound" -> SOUND_OUTPUTS.forEach { (id, label) ->
                        Option(label) { onPick(SceneStep("sound", id, "Sound: $label")) }
                    }
                    "volume" -> {
                        Text("${volume.toInt()}", color = Lg.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Slider(
                            value = volume,
                            onValueChange = { volume = it },
                            valueRange = 0f..100f,
                            colors = SliderDefaults.colors(thumbColor = Lg.Accent, activeTrackColor = Lg.Accent),
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (type == "volume") {
                TextButton(onClick = {
                    val v = volume.toInt()
                    onPick(SceneStep("volume", v.toString(), "Volume $v"))
                }) { Text("Add", color = Lg.Accent) }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (type == null) onDismiss() else type = null }) {
                Text(if (type == null) "Cancel" else "Back", color = Lg.Dim)
            }
        },
    )
}

// ─────────────────────────────────────────────────────────────── schedule dialog

private val DAY_LABELS = listOf(
    java.util.Calendar.MONDAY to "M", java.util.Calendar.TUESDAY to "T", java.util.Calendar.WEDNESDAY to "W",
    java.util.Calendar.THURSDAY to "T", java.util.Calendar.FRIDAY to "F", java.util.Calendar.SATURDAY to "S",
    java.util.Calendar.SUNDAY to "S",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleDialog(scenes: List<Scene>, onDismiss: () -> Unit, onSave: (Schedule) -> Unit) {
    val time = rememberTimePickerState(initialHour = 22, initialMinute = 0, is24Hour = false)
    var days by remember { mutableStateOf(emptySet<Int>()) }
    // "off", "on" or a scene id
    var action by remember { mutableStateOf("off") }
    val actions = listOf("off" to "Turn TV off", "on" to "Turn TV on") + scenes.map { it.id to it.name }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Lg.Surface,
        title = { Text("Scheduled action", color = Lg.Text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TimePicker(state = time)
                Text("Days (none selected = every day)", color = Lg.Dim, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DAY_LABELS.forEach { (day, label) ->
                        FilterChip(
                            selected = day in days,
                            onClick = { days = if (day in days) days - day else days + day },
                            label = { Text(label, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                            colors = chipColors(),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Action", color = Lg.Dim, fontSize = 12.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(actions) { (id, label) ->
                        FilterChip(
                            selected = action == id,
                            onClick = { action = id },
                            label = { Text(label, fontSize = 13.sp) },
                            colors = chipColors(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val isScene = action != "off" && action != "on"
                onSave(
                    Schedule(
                        id = UUID.randomUUID().toString(),
                        hour = time.hour,
                        minute = time.minute,
                        days = days,
                        action = if (isScene) "scene" else action,
                        sceneId = if (isScene) action else null,
                    ),
                )
            }) { Text("Save", color = Lg.Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Lg.Dim) } },
    )
}

// ─────────────────────────────────────────────────────────────── helpers

private fun daysText(days: Set<Int>): String {
    val weekdays = setOf(2, 3, 4, 5, 6)
    return when {
        days.isEmpty() || days.size == 7 -> "Every day"
        days == weekdays -> "Weekdays"
        days == setOf(1, 7) -> "Weekends"
        else -> listOf(2 to "Mon", 3 to "Tue", 4 to "Wed", 5 to "Thu", 6 to "Fri", 7 to "Sat", 1 to "Sun")
            .filter { it.first in days }.joinToString(", ") { it.second }
    }
}

private fun actionText(action: String, sceneName: String?): String = when (action) {
    "off" -> "Turn TV off"
    "on" -> "Turn TV on"
    else -> "Run scene: ${sceneName ?: "(deleted)"}"
}

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    containerColor = Lg.Key,
    labelColor = Lg.Text,
    selectedContainerColor = Lg.Accent,
    selectedLabelColor = androidx.compose.ui.graphics.Color.White,
)

@Composable
private fun Heading(title: String) {
    Text(
        title, color = Lg.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 22.dp, bottom = 6.dp),
    )
}

@Composable
private fun Card(onClick: (() -> Unit)? = null, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .background(Lg.Surface, RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun AddRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .background(Lg.Surface, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Add, null, tint = Lg.Accent)
        Spacer(Modifier.width(10.dp))
        Text(label, color = Lg.Accent, fontSize = 15.sp)
    }
}

@Composable
private fun Option(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Lg.Text,
        fontSize = 15.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    )
}
