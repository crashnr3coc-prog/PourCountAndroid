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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val PROFILE_PREFS = "pourcount_calculator"
private const val PROFILE_CACHE_KEY = "profiles"
private val AppGold = Color(0xFFD5AE68)
private val AppInk = Color(0xFF111318)

class SecureMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SecurePourCountApp() }
    }
}

private data class OwnedLiquorProfile(
    val id: String,
    val name: String,
    val fullWeightG: Double,
    val emptyWeightG: Double,
    val shotWeightG: Double
)

@Composable
private fun SecurePourCountApp() {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }
    var user by remember { mutableStateOf(auth.currentUser) }
    var profiles by remember { mutableStateOf(readCachedProfiles(context)) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var currentWeight by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Connecting to your account…") }
    var editing by remember { mutableStateOf<OwnedLiquorProfile?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<OwnedLiquorProfile?>(null) }
    var showAccount by remember { mutableStateOf(false) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { changedAuth -> user = changedAuth.currentUser }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(user?.uid) {
        if (user == null) {
            auth.signInAnonymously()
                .addOnFailureListener { status = "Sign-in failed: ${it.localizedMessage ?: "check Firebase Authentication setup"}" }
        }
    }

    DisposableEffect(user?.uid) {
        val uid = user?.uid
        var registration: ListenerRegistration? = null
        if (uid != null) {
            // Firestore rules are not filters: this owner constraint is required for list queries.
            registration = firestore.collection("liquorProfiles")
                .whereEqualTo("ownerId", uid)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        status = "Cloud sync unavailable: ${error.localizedMessage ?: "check Firestore rules"}"
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener

                    val remote = snapshot.documents.mapNotNull { document ->
                        val name = document.getString("name") ?: return@mapNotNull null
                        val full = document.getDouble("fullWeightG") ?: return@mapNotNull null
                        val empty = document.getDouble("emptyWeightG") ?: return@mapNotNull null
                        val shot = document.getDouble("shotWeightG") ?: return@mapNotNull null
                        OwnedLiquorProfile(document.id, name, full, empty, shot)
                    }.sortedBy { it.name.lowercase() }

                    val prefs = context.getSharedPreferences(PROFILE_PREFS, Context.MODE_PRIVATE)
                    val migrationKey = "owned_profiles_migrated_$uid"
                    val firstServerSnapshot = !snapshot.metadata.isFromCache && !prefs.getBoolean(migrationKey, false)
                    if (firstServerSnapshot && remote.isEmpty()) {
                        val local = readCachedProfiles(context)
                        if (local.isNotEmpty()) {
                            // Use fresh IDs so legacy shared documents without ownerId are never claimed or overwritten.
                            val migrated = local.map { it.copy(id = UUID.randomUUID().toString()) }
                            val batch = firestore.batch()
                            migrated.forEach { profile ->
                                batch.set(firestore.collection("liquorProfiles").document(profile.id), profile.toFirestore(uid))
                            }
                            profiles = migrated
                            writeCachedProfiles(context, migrated)
                            batch.commit()
                                .addOnSuccessListener {
                                    prefs.edit().putBoolean(migrationKey, true).apply()
                                    status = "Your profiles are syncing to this account"
                                }
                                .addOnFailureListener {
                                    status = "Could not migrate local profiles: ${it.localizedMessage ?: "check Firestore rules"}"
                                }
                            return@addSnapshotListener
                        }
                        prefs.edit().putBoolean(migrationKey, true).apply()
                    } else if (firstServerSnapshot) {
                        prefs.edit().putBoolean(migrationKey, true).apply()
                    }

                    profiles = remote
                    writeCachedProfiles(context, remote)
                    status = if (user?.isAnonymous == true) {
                        "Signed in anonymously · link an account to sync across devices"
                    } else {
                        "Your profiles are syncing across devices"
                    }
                }
        }
        onDispose { registration?.remove() }
    }

    val selected = profiles.firstOrNull { it.id == selectedId }
    val weightG = currentWeight.trim().replace(',', '.').toDoubleOrNull()?.let { value ->
        if (value.isFinite()) value else null
    }
    val remaining = selected?.let { profile ->
        weightG?.takeIf { it >= profile.emptyWeightG && it <= profile.fullWeightG }?.let { it - profile.emptyWeightG }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = AppGold, background = AppInk, surface = Color(0xFF1C2027))) {
        Surface(Modifier.fillMaxSize(), color = AppInk) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("POURCOUNT", color = AppGold, style = MaterialTheme.typography.headlineSmall)
                Text(status, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { creating = true; editing = null }) { Text("Add profile") }
                    OutlinedButton(onClick = { showAccount = true }) { Text(if (user?.isAnonymous == true) "Link / sign in" else "Account") }
                }
                if (profiles.isEmpty()) Text("No saved liquor profiles yet.", color = Color.LightGray)
                profiles.forEach { profile ->
                    Card(Modifier.fillMaxWidth().clickable { selectedId = profile.id; currentWeight = "" }) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(profile.name, color = Color.White)
                            Text("Full ${profile.fullWeightG} g · Empty ${profile.emptyWeightG} g · Shot ${profile.shotWeightG} g", color = Color.LightGray)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { editing = profile }) { Text("Edit") }
                                TextButton(onClick = { pendingDelete = profile }) { Text("Delete") }
                            }
                        }
                    }
                }
                if (selected != null) {
                    Text("CURRENT BOTTLE · ${selected.name}", color = AppGold)
                    OutlinedTextField(
                        value = currentWeight,
                        onValueChange = { currentWeight = it },
                        label = { Text("Current bottle weight (g)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    if (remaining != null) {
                        Text("${"%.2f".format(remaining / selected.shotWeightG)} shots remaining", color = AppGold)
                        Text("${"%.2f".format(remaining)} g liquor · ${"%.1f".format(remaining / (selected.fullWeightG - selected.emptyWeightG) * 100)}%", color = Color.LightGray)
                    } else if (currentWeight.isNotBlank()) {
                        Text("Enter a weight between ${selected.emptyWeightG} g and ${selected.fullWeightG} g.", color = Color(0xFFFF8A80))
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (creating || editing != null) {
        ProfileDialog(editing, onDismiss = { creating = false; editing = null }) { profile ->
            val uid = auth.currentUser?.uid
            if (uid == null) {
                status = "Please wait for sign-in before saving."
            } else {
                val saved = profile.copy(id = editing?.id ?: UUID.randomUUID().toString())
                profiles = if (editing == null) profiles + saved else profiles.map { if (it.id == saved.id) saved else it }
                writeCachedProfiles(context, profiles)
                firestore.collection("liquorProfiles").document(saved.id).set(saved.toFirestore(uid))
                    .addOnFailureListener { status = "Profile could not sync: ${it.localizedMessage ?: "check Firestore rules"}" }
                    .addOnSuccessListener { status = "Your profiles are syncing across devices" }
                selectedId = saved.id
            }
            creating = false
            editing = null
        }
    }

    pendingDelete?.let { profile ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete profile?") },
            text = { Text("This removes the profile from this account's devices.") },
            confirmButton = {
                TextButton(onClick = {
                    firestore.collection("liquorProfiles").document(profile.id).delete()
                        .addOnFailureListener { status = "Delete failed: ${it.localizedMessage ?: "check Firestore rules"}" }
                    profiles = profiles.filterNot { it.id == profile.id }
                    writeCachedProfiles(context, profiles)
                    if (selectedId == profile.id) selectedId = null
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }

    if (showAccount) {
        AccountDialog(
            user = user,
            auth = auth,
            onDismiss = { showAccount = false },
            onStatus = { status = it }
        )
    }
}

@Composable
private fun ProfileDialog(profile: OwnedLiquorProfile?, onDismiss: () -> Unit, onSave: (OwnedLiquorProfile) -> Unit) {
    var name by remember(profile?.id) { mutableStateOf(profile?.name.orEmpty()) }
    var full by remember(profile?.id) { mutableStateOf(profile?.fullWeightG?.toString().orEmpty()) }
    var empty by remember(profile?.id) { mutableStateOf(profile?.emptyWeightG?.toString().orEmpty()) }
    var shot by remember(profile?.id) { mutableStateOf(profile?.shotWeightG?.toString().orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (profile == null) "Add liquor profile" else "Edit liquor profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(full, { full = it }, label = { Text("Full bottle weight (g)") }, singleLine = true)
                OutlinedTextField(empty, { empty = it }, label = { Text("Empty bottle weight (g)") }, singleLine = true)
                OutlinedTextField(shot, { shot = it }, label = { Text("Shot weight (g)") }, singleLine = true)
                error?.let { Text(it, color = Color(0xFFFF8A80)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val fullValue = full.toDoubleOrNull()
                val emptyValue = empty.toDoubleOrNull()
                val shotValue = shot.toDoubleOrNull()
                error = when {
                    name.isBlank() -> "Enter a profile name."
                    fullValue == null || emptyValue == null || shotValue == null -> "Enter valid numeric weights."
                    emptyValue <= 0 || fullValue <= emptyValue || shotValue <= 0 -> "Weights must be positive and full weight must exceed empty weight."
                    else -> null
                }
                if (error == null) onSave(
                    OwnedLiquorProfile(profile?.id.orEmpty(), name.trim(), fullValue!!, emptyValue!!, shotValue!!)
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AccountDialog(user: FirebaseUser?, auth: FirebaseAuth, onDismiss: () -> Unit, onStatus: (String) -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var linkThisDevice by remember(user?.uid) { mutableStateOf(user?.isAnonymous == true) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sync account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (linkThisDevice) "Link this device's anonymous account to an email and password." else "Sign in with the same account on your other devices.")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = linkThisDevice, onClick = { linkThisDevice = true }, label = { Text("Link") })
                    FilterChip(selected = !linkThisDevice, onClick = { linkThisDevice = false }, label = { Text("Sign in") })
                }
                OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true)
                OutlinedTextField(password, { password = it }, label = { Text("Password (6+ characters)") }, singleLine = true)
                error?.let { Text(it, color = Color(0xFFFF8A80)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (email.isBlank() || password.length < 6) {
                    error = "Enter a valid email and a password of at least 6 characters."
                } else {
                    error = null
                    val credential = EmailAuthProvider.getCredential(email.trim(), password)
                    val task = if (linkThisDevice && auth.currentUser?.isAnonymous == true) {
                        auth.currentUser!!.linkWithCredential(credential)
                    } else {
                        auth.signInWithEmailAndPassword(email.trim(), password)
                    }
                    task.addOnSuccessListener {
                        onStatus("Account ready · profiles sync across devices")
                        onDismiss()
                    }.addOnFailureListener {
                        error = it.localizedMessage ?: "Authentication failed."
                    }
                }
            }) { Text(if (linkThisDevice) "Link account" else "Sign in") }
        },
        dismissButton = {
            Row {
                if (user?.isAnonymous == false) {
                    TextButton(onClick = {
                        auth.signOut()
                        onStatus("Signed out")
                        onDismiss()
                    }) { Text("Sign out") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

private fun OwnedLiquorProfile.toFirestore(ownerId: String): Map<String, Any> = mapOf(
    "ownerId" to ownerId,
    "name" to name,
    "fullWeightG" to fullWeightG,
    "emptyWeightG" to emptyWeightG,
    "shotWeightG" to shotWeightG
)

private fun readCachedProfiles(context: Context): List<OwnedLiquorProfile> = try {
    val raw = context.getSharedPreferences(PROFILE_PREFS, Context.MODE_PRIVATE)
        .getString(PROFILE_CACHE_KEY, "[]") ?: "[]"
    val json = JSONArray(raw)
    (0 until json.length()).map { index ->
        val item = json.getJSONObject(index)
        OwnedLiquorProfile(
            item.getString("id"), item.getString("name"), item.getDouble("fullWeightG"),
            item.getDouble("emptyWeightG"), item.getDouble("shotWeightG")
        )
    }
} catch (_: Exception) {
    emptyList()
}

private fun writeCachedProfiles(context: Context, profiles: List<OwnedLiquorProfile>) {
    val json = JSONArray()
    profiles.forEach { profile ->
        json.put(JSONObject().apply {
            put("id", profile.id)
            put("name", profile.name)
            put("fullWeightG", profile.fullWeightG)
            put("emptyWeightG", profile.emptyWeightG)
            put("shotWeightG", profile.shotWeightG)
        })
    }
    context.getSharedPreferences(PROFILE_PREFS, Context.MODE_PRIVATE)
        .edit().putString(PROFILE_CACHE_KEY, json.toString()).apply()
}
