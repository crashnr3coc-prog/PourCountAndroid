package com.pourcount.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

private val Ink = Color(0xFF111318)
private val Panel = Color(0xFF1C2027)
private val Gold = Color(0xFFD5AE68)
private val Muted = Color(0xFF9CA3AF)
private val Paper = Color(0xFFF4F1EA)
private val ErrorRed = Color(0xFFFF8A80)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PourCountApp() }
    }
}

private data class LiquorProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val fullWeightG: Double,
    val emptyWeightG: Double,
    val shotWeightG: Double
)

private data class Calculation(val liquorG: Double, val shots: Double, val percent: Double)

/** Keeps local cache for offline startup and synchronizes the shared profile collection. */
private class SharedProfileSync(context: Context) {
    private val appContext = context.applicationContext
    private val auth = FirebaseAuth.getInstance()
    private val profiles = FirebaseFirestore.getInstance().collection("liquorProfiles")
    private var registration: ListenerRegistration? = null
    private var stopped = false

    fun start(onProfiles: (List<LiquorProfile>) -> Unit, onError: (String) -> Unit) {
        auth.signInAnonymously()
            .addOnSuccessListener {
                if (stopped) return@addOnSuccessListener
                registration = profiles.addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        onError("Cloud sync unavailable: ${error.localizedMessage ?: "check Firebase setup"}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener

                    val remote = snapshot.documents.mapNotNull { doc ->
                        val name = doc.getString("name") ?: return@mapNotNull null
                        val full = doc.getDouble("fullWeightG") ?: return@mapNotNull null
                        val empty = doc.getDouble("emptyWeightG") ?: return@mapNotNull null
                        val shot = doc.getDouble("shotWeightG") ?: return@mapNotNull null
                        LiquorProfile(doc.id, name, full, empty, shot)
                    }.sortedBy { it.name.lowercase(Locale.ROOT) }

                    val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    val isFirstServerSnapshot = !snapshot.metadata.isFromCache &&
                        !prefs.getBoolean(KEY_MIGRATION_DONE, false)
                    if (isFirstServerSnapshot) {
                        prefs.edit().putBoolean(KEY_MIGRATION_DONE, true).apply()
                        if (remote.isEmpty()) {
                            val local = loadProfiles(appContext)
                            if (local.isNotEmpty()) {
                                local.forEach { save(it) }
                                onProfiles(local)
                                return@addSnapshotListener
                            }
                        }
                    }
                    saveProfiles(appContext, remote)
                    onProfiles(remote)
                }
            }
            .addOnFailureListener { error ->
                onError("Could not connect to Firebase: ${error.localizedMessage ?: "check network/auth settings"}")
            }
    }

    fun save(profile: LiquorProfile, onError: (String) -> Unit = {}) {
        val data = mapOf(
            "name" to profile.name,
            "fullWeightG" to profile.fullWeightG,
            "emptyWeightG" to profile.emptyWeightG,
            "shotWeightG" to profile.shotWeightG
        )
        profiles.document(profile.id).set(data).addOnFailureListener {
            onError("Profile could not sync: ${it.localizedMessage ?: "check Firestore rules"}")
        }
    }

    fun delete(profile: LiquorProfile, onError: (String) -> Unit = {}) {
        profiles.document(profile.id).delete().addOnFailureListener {
            onError("Delete could not sync: ${it.localizedMessage ?: "check Firestore rules"}")
        }
    }

    fun stop() {
        stopped = true
        registration?.remove()
        registration = null
    }
}

@Composable
private fun PourCountApp() {
    val context = LocalContext.current
    var profiles by remember { mutableStateOf(loadProfiles(context)) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    var currentWeight by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("g") }
    var editorProfile by remember { mutableStateOf<LiquorProfile?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<LiquorProfile?>(null) }
    var syncMessage by remember { mutableStateOf("Connecting to shared profiles…") }

    DisposableEffect(context) {
        val sync = SharedProfileSync(context)
        sync.start(
            onProfiles = { incoming ->
                profiles = incoming
                syncMessage = "Profiles sync across devices"
            },
            onError = { syncMessage = it }
        )
        onDispose { sync.stop() }
    }
    LaunchedEffect(profiles) { saveProfiles(context, profiles) }

    val selected = profiles.firstOrNull { it.id == selectedId }
    val matches = profiles.filter { it.name.contains(search.trim(), ignoreCase = true) }
    val currentG = parseNumber(currentWeight)?.let { it * if (unit == "kg") 1000.0 else 1.0 }
    val calculation = selected?.let { profile ->
        currentG?.takeIf { it >= profile.emptyWeightG && it <= profile.fullWeightG }?.let { weight ->
            val liquor = weight - profile.emptyWeightG
            Calculation(liquor, liquor / profile.shotWeightG, liquor / (profile.fullWeightG - profile.emptyWeightG) * 100.0)
        }
    }
    val inputError = when {
        currentWeight.isBlank() -> null
        parseNumber(currentWeight) == null -> "Enter a valid weight using digits and a decimal separator."
        selected != null && currentG!! < selected.emptyWeightG -> "Current weight cannot be below the empty bottle weight (${formatWeight(selected.emptyWeightG)} g)."
        selected != null && currentG!! > selected.fullWeightG -> "Current weight cannot exceed the full bottle weight (${formatWeight(selected.fullWeightG)} g)."
        else -> null
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Ink, surface = Panel, onPrimary = Ink, onBackground = Paper, onSurface = Paper)) {
        Surface(Modifier.fillMaxSize(), color = Ink) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("POURCOUNT", color = Gold, fontSize = 23.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text("BOTTLE WEIGHING CALCULATOR", color = Muted, fontSize = 10.sp, letterSpacing = 1.3.sp)
                    }
                    Icon(Icons.Default.LocalBar, contentDescription = null, tint = Gold, modifier = Modifier.size(28.dp))
                }
                Text(syncMessage, color = if (syncMessage.startsWith("Profiles sync")) Muted else Gold, fontSize = 11.sp)
                SectionTitle("SAVED LIQUOR TYPES")
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Search saved liquor types") }, placeholder = { Text("e.g. Smirnoff Vodka") }, singleLine = true)
                when {
                    profiles.isEmpty() -> Text("No saved liquor types yet. Add a profile to get started.", color = Muted)
                    matches.isEmpty() -> Text("No saved liquor types match ‘$search’. ", color = Muted)
                    else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        matches.forEach { profile ->
                            Card(Modifier.fillMaxWidth().clickable { selectedId = profile.id; currentWeight = "" }, colors = CardDefaults.cardColors(containerColor = if (selectedId == profile.id) Color(0xFF302A20) else Panel), shape = RoundedCornerShape(12.dp)) {
                                Column(Modifier.fillMaxWidth().padding(13.dp)) {
                                    Text(profile.name, color = Paper, fontWeight = FontWeight.SemiBold)
                                    Text("Full ${formatWeight(profile.fullWeightG)} g · Empty ${formatWeight(profile.emptyWeightG)} g · Shot ${formatWeight(profile.shotWeightG)} g", color = Muted, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
                Button(onClick = { editorProfile = null; showEditor = true }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null); Text("  ADD LIQUOR TYPE", fontWeight = FontWeight.Bold)
                }

                if (selected != null) {
                    SectionTitle("CURRENT BOTTLE")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(selected = unit == "g", onClick = { unit = "g" }, label = { Text("Grams (g)") })
                        FilterChip(selected = unit == "kg", onClick = { unit = "kg" }, label = { Text("Kilograms (kg)") })
                    }
                    OutlinedTextField(currentWeight, { currentWeight = it }, Modifier.fillMaxWidth(), label = { Text("Current bottle weight ($unit)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    if (inputError != null) Text(inputError, color = ErrorRed, fontSize = 13.sp)
                    if (calculation != null) {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(selected.name, color = Paper, fontWeight = FontWeight.SemiBold)
                                Text("${formatWeight(calculation.shots)} shots remaining", color = Gold, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                                Text("Liquor ${formatWeight(calculation.liquorG)} g · ${formatWeight(calculation.percent)}% of bottle", color = Muted)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { editorProfile = selected; showEditor = true }, Modifier.weight(1f)) { Icon(Icons.Default.Edit, null, Modifier.size(18.dp)); Text(" EDIT") }
                        OutlinedButton(onClick = { pendingDelete = selected }, Modifier.weight(1f)) { Icon(Icons.Default.Delete, null, Modifier.size(18.dp)); Text(" DELETE") }
                    }
                } else {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Scale, contentDescription = null, tint = Gold, modifier = Modifier.size(30.dp))
                            Text("Choose a saved liquor type", color = Paper, fontWeight = FontWeight.Bold)
                            Text("Saved measurements are shared with your other devices.", color = Muted, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showEditor) {
        ProfileEditorDialog(editorProfile, profiles, { showEditor = false }) { updated ->
            profiles = if (editorProfile == null) profiles + updated else profiles.map { if (it.id == updated.id) updated else it }
            SharedProfileSync(context).save(updated) { syncMessage = it }
            selectedId = updated.id
            currentWeight = ""
            showEditor = false
        }
    }
    pendingDelete?.let { toDelete ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete liquor type?") },
            text = { Text("${toDelete.name} and its saved measurements will be removed from all devices.") },
            confirmButton = {
                TextButton(onClick = {
                    profiles = profiles.filterNot { it.id == toDelete.id }
                    SharedProfileSync(context).delete(toDelete) { syncMessage = it }
                    if (selectedId == toDelete.id) { selectedId = null; currentWeight = "" }
                    pendingDelete = null
                }) { Text("DELETE", color = ErrorRed) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("CANCEL") } }
        )
    }
}

@Composable
private fun ProfileEditorDialog(profile: LiquorProfile?, existing: List<LiquorProfile>, onDismiss: () -> Unit, onSave: (LiquorProfile) -> Unit) {
    var name by remember(profile?.id) { mutableStateOf(profile?.name.orEmpty()) }
    var full by remember(profile?.id) { mutableStateOf(profile?.fullWeightG?.let(::formatWeight).orEmpty()) }
    var empty by remember(profile?.id) { mutableStateOf(profile?.emptyWeightG?.let(::formatWeight).orEmpty()) }
    var shot by remember(profile?.id) { mutableStateOf(profile?.shotWeightG?.let(::formatWeight).orEmpty()) }
    var unit by remember(profile?.id) { mutableStateOf("g") }
    var error by remember(profile?.id) { mutableStateOf<String?>(null) }
    val factor = if (unit == "kg") 1000.0 else 1.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (profile == null) "Add liquor type" else "Edit liquor type") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Liquor name") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("WEIGHTS", color = Muted, fontSize = 10.sp)
                    FilterChip(selected = unit == "g", onClick = { unit = "g" }, label = { Text("g") })
                    FilterChip(selected = unit == "kg", onClick = { unit = "kg" }, label = { Text("kg") })
                }
                OutlinedTextField(full, { full = it }, label = { Text("Full bottle weight ($unit)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(empty, { empty = it }, label = { Text("Empty bottle weight ($unit)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(shot, { shot = it }, label = { Text("One shot weight ($unit)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                error?.let { Text(it, color = ErrorRed, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val fullValue = parseNumber(full)?.times(factor)
                val emptyValue = parseNumber(empty)?.times(factor)
                val shotValue = parseNumber(shot)?.times(factor)
                val duplicate = existing.any { it.id != profile?.id && it.name.trim().equals(name.trim(), ignoreCase = true) }
                error = when {
                    name.isBlank() -> "Enter a liquor name."
                    duplicate -> "A liquor type with this name already exists."
                    fullValue == null || emptyValue == null || shotValue == null -> "Enter valid measurements using digits and a decimal separator."
                    emptyValue <= 0.0 -> "Empty bottle weight must be greater than zero."
                    fullValue <= emptyValue -> "Full bottle weight must be greater than empty bottle weight."
                    shotValue <= 0.0 -> "Shot weight must be greater than zero."
                    else -> null
                }
                if (error == null) onSave(LiquorProfile(profile?.id ?: UUID.randomUUID().toString(), name.trim(), fullValue!!, emptyValue!!, shotValue!!))
            }) { Text("SAVE", color = Gold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } }
    )
}

private const val PREFS = "pourcount_calculator"
private const val KEY_MIGRATION_DONE = "firestore_migration_done"
private fun parseNumber(value: String): Double? = value.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
private fun formatWeight(value: Double): String = String.format(Locale.getDefault(), "%.2f", value)

private fun loadProfiles(context: Context): List<LiquorProfile> = try {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("profiles", "[]") ?: "[]"
    val array = JSONArray(raw)
    (0 until array.length()).map { index ->
        val item = array.getJSONObject(index)
        LiquorProfile(item.getString("id"), item.getString("name"), item.getDouble("fullWeightG"), item.getDouble("emptyWeightG"), item.getDouble("shotWeightG"))
    }
} catch (_: Exception) { emptyList() }

private fun saveProfiles(context: Context, profiles: List<LiquorProfile>) {
    val array = JSONArray()
    profiles.forEach { profile ->
        array.put(JSONObject().apply {
            put("id", profile.id)
            put("name", profile.name)
            put("fullWeightG", profile.fullWeightG)
            put("emptyWeightG", profile.emptyWeightG)
            put("shotWeightG", profile.shotWeightG)
        })
    }
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("profiles", array.toString()).apply()
}
