package com.pourcount.app

import android.os.Bundle
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.UUID

private val Ink = Color(0xFF111318)
private val Panel = Color(0xFF1C2027)
private val Gold = Color(0xFFD5AE68)
private val Muted = Color(0xFF9CA3AF)
private val Paper = Color(0xFFF4F1EA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PourCountApp() }
    }
}

data class Bottle(
    val id: String = UUID.randomUUID().toString(),
    val brand: String,
    val type: String,
    val sizeMl: Int,
    val emptyWeightG: Double,
    val shotWeightG: Double,
    val currentWeightG: Double? = null
) {
    val liquorWeightG: Double? get() = currentWeightG?.minus(emptyWeightG)?.coerceAtLeast(0.0)
    val shotsLeft: Double? get() = liquorWeightG?.div(shotWeightG)
}

@Composable
fun PourCountApp() {
    val context = LocalContext.current
    var bottles by remember { mutableStateOf(loadBottles(context)) }
    LaunchedEffect(bottles) { saveBottles(context, bottles) }
    var selectedTab by remember { mutableStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var weighingBottle by remember { mutableStateOf<Bottle?>(null) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Gold, background = Ink, surface = Panel,
            onPrimary = Ink, onBackground = Paper, onSurface = Paper
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = Ink) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("POURCOUNT", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text("BAR STOCK MANAGEMENT", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    }
                    Text("V1.0", color = Muted, fontSize = 11.sp)
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    showAdd -> AddBottleScreen(
                        onSave = { bottles = bottles + it; showAdd = false },
                        onCancel = { showAdd = false }
                    )
                    weighingBottle != null -> WeighBottleScreen(
                        bottle = weighingBottle!!,
                        onSave = { updated -> bottles = bottles.map { if (it.id == updated.id) updated else it }; weighingBottle = null },
                        onCancel = { weighingBottle = null }
                    )
                    selectedTab == 0 -> DashboardScreen(bottles, onAdd = { showAdd = true }, onInventory = { selectedTab = 1 })
                    else -> InventoryScreen(bottles, onAdd = { showAdd = true }, onWeigh = { weighingBottle = it })
                }
                }
                if (!showAdd && weighingBottle == null) {
                    NavigationBar(containerColor = Panel, contentColor = Gold) {
                        NavigationBarItem(selected = selectedTab == 0, onClick = { selectedTab = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Home") })
                        NavigationBarItem(selected = selectedTab == 1, onClick = { selectedTab = 1 }, icon = { Icon(Icons.Default.Inventory2, null) }, label = { Text("Inventory") })
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardScreen(bottles: List<Bottle>, onAdd: () -> Unit, onInventory: () -> Unit) {
    val totalShots = bottles.sumOf { it.shotsLeft ?: 0.0 }
    val lowStock = bottles.count { (it.shotsLeft ?: Double.MAX_VALUE) < 5.0 }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("Good evening", color = Paper, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Here's your bar stock at a glance.", color = Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard("BOTTLES", bottles.size.toString(), Modifier.weight(1f))
            MetricCard("EST. SHOTS LEFT", String.format("%.1f", totalShots), Modifier.weight(1f), Gold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard("LOW STOCK", lowStock.toString(), Modifier.weight(1f))
            MetricCard("RECORDED ITEMS", bottles.size.toString(), Modifier.weight(1f))
        }
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink), shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("ADD A BOTTLE", fontWeight = FontWeight.Bold)
        }
        Text("RECENT INVENTORY", color = Gold, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        if (bottles.isEmpty()) EmptyState("No bottles added yet", "Add your first bottle to start tracking stock.", onAdd)
        else bottles.takeLast(4).reversed().forEach { BottleRow(it, onClick = onInventory) }
    }
}

@Composable
fun MetricCard(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Paper) {
    Column(modifier.background(Panel, RoundedCornerShape(16.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
        Text(value, color = valueColor, fontSize = 27.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun InventoryScreen(bottles: List<Bottle>, onAdd: () -> Unit, onWeigh: (Bottle) -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Inventory", color = Paper, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = onAdd) { Text("+ ADD", color = Gold) }
        }
        Text("${bottles.size} individual bottle(s) recorded", color = Muted)
        if (bottles.isNotEmpty()) {
            Text("GROUPED STOCK", color = Gold, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontSize = 11.sp)
            val groups = bottles.groupBy { "${it.brand}|${it.type}|${it.sizeMl}" }
            groups.forEach { (_, group) ->
                val sample = group.first()
                val weighed = group.filter { it.shotsLeft != null }
                val shots = weighed.sumOf { it.shotsLeft ?: 0.0 }
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(sample.brand, color = Paper, fontWeight = FontWeight.Bold)
                        Text("${sample.type} • ${sample.sizeMl} ml • ${group.size} bottle(s)", color = Muted, fontSize = 11.sp)
                        Text(if (weighed.isEmpty()) "No bottles weighed yet" else "${String.format("%.1f", shots)} estimated shots across ${weighed.size} weighed bottle(s)", color = Gold, fontSize = 12.sp)
                    }
                }
            }
            Text("INDIVIDUAL BOTTLES", color = Gold, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontSize = 11.sp)
        }
        if (bottles.isEmpty()) EmptyState("Your inventory is empty", "Add bottles to see them here.", onAdd)
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(bottles, key = { it.id }) { bottle ->
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clickable { onWeigh(bottle) }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(bottle.brand, color = Paper, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("${bottle.type} • ${bottle.sizeMl} ml", color = Muted, fontSize = 12.sp)
                        Text(bottle.shotsLeft?.let { "${String.format("%.1f", it)} estimated shots remaining" } ?: "Not weighed yet • Tap to weigh", color = Gold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun AddBottleScreen(onSave: (Bottle) -> Unit, onCancel: () -> Unit) {
    var brand by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("Vodka") }
    var size by remember { mutableStateOf("750") }
    var empty by remember { mutableStateOf("") }
    var shot by remember { mutableStateOf("") }
    var weightUnit by remember { mutableStateOf("g") }
    var error by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Add bottle", color = Paper, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Save the bottle details and its empty weight.", color = Muted)
        FormField("BRAND / PRODUCT", brand, { brand = it }, "e.g. Smirnoff Vodka")
        Text("LIQUOR TYPE", color = Muted, fontSize = 11.sp)
        var expanded by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text(type, color = Paper) }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                listOf("Vodka", "Whisky", "Rum", "Gin", "Brandy", "Tequila", "Liqueur", "Other").forEach { item -> DropdownMenuItem(text = { Text(item) }, onClick = { type = item; expanded = false }) }
            }
        }
        FormField("BOTTLE SIZE (ML)", size, { size = it }, "750", true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("WEIGHT UNIT", color = Muted, fontSize = 11.sp)
            FilterChip(selected = weightUnit == "g", onClick = { weightUnit = "g" }, label = { Text("Grams (g)") })
            FilterChip(selected = weightUnit == "kg", onClick = { weightUnit = "kg" }, label = { Text("Kilograms (kg)") })
        }
        FormField("EMPTY BOTTLE WEIGHT (${weightUnit})", empty, { empty = it }, if (weightUnit == "g") "e.g. 420" else "e.g. 0.420", true)
        FormField("CALIBRATED ONE-SHOT WEIGHT (${weightUnit})", shot, { shot = it }, if (weightUnit == "g") "e.g. 23" else "e.g. 0.023", true)
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF8A80))
        Button(onClick = {
            val s = size.toIntOrNull(); val e = empty.toDoubleOrNull(); val sh = shot.toDoubleOrNull()
            if (brand.isBlank() || s == null || s <= 0 || e == null || e <= 0 || sh == null || sh <= 0) error = "Please enter a brand and valid positive measurements."
            else {
                val factor = if (weightUnit == "kg") 1000.0 else 1.0
                onSave(Bottle(brand = brand.trim(), type = type, sizeMl = s, emptyWeightG = e * factor, shotWeightG = sh * factor))
            }
        }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("SAVE BOTTLE", fontWeight = FontWeight.Bold) }
        TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Cancel", color = Muted) }
    }
}

@Composable
fun WeighBottleScreen(bottle: Bottle, onSave: (Bottle) -> Unit, onCancel: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("g") }
    val currentG = current.toDoubleOrNull()?.let { it * if (unit == "kg") 1000.0 else 1.0 }
    val liquid = currentG?.minus(bottle.emptyWeightG)
    val shots = liquid?.takeIf { it >= 0 }?.div(bottle.shotWeightG)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Weigh bottle", color = Paper, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(bottle.brand, color = Gold, fontSize = 18.sp)
        Text("Empty bottle: ${fmt(bottle.emptyWeightG)} g  •  One shot: ${fmt(bottle.shotWeightG)} g", color = Muted, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = unit == "g", onClick = { unit = "g" }, label = { Text("Grams") })
            Spacer(Modifier.width(8.dp))
            FilterChip(selected = unit == "kg", onClick = { unit = "kg" }, label = { Text("Kilograms") })
        }
        FormField("CURRENT BOTTLE WEIGHT (${unit})", current, { current = it }, "Enter scale reading", true)
        if (shots != null) {
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ESTIMATED SHOTS LEFT", color = Muted, fontSize = 11.sp, letterSpacing = 1.sp)
                    Text(String.format("%.2f", shots), color = Gold, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                    Text("${shots.toInt()} full shots available", color = Paper)
                    Text("Liquor weight: ${fmt(liquid ?: 0.0)} g", color = Muted, fontSize = 12.sp)
                }
            }
        } else if (current.isNotBlank()) Text("Current weight must be greater than or equal to the empty bottle weight.", color = Color(0xFFFF8A80))
        Button(onClick = { if (currentG != null && currentG >= bottle.emptyWeightG) onSave(bottle.copy(currentWeightG = currentG)) }, enabled = shots != null, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("SAVE WEIGHT", fontWeight = FontWeight.Bold) }
        TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Cancel", color = Muted) }
    }
}

@Composable
fun FormField(label: String, value: String, onValue: (String) -> Unit, placeholder: String, numeric: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
        OutlinedTextField(value = value, onValueChange = onValue, modifier = Modifier.fillMaxWidth(), placeholder = { Text(placeholder, color = Muted) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Paper, unfocusedTextColor = Paper, focusedBorderColor = Gold, unfocusedBorderColor = Color(0xFF454B55), cursorColor = Gold))
    }
}

@Composable
fun EmptyState(title: String, message: String, onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.Scale, null, tint = Gold, modifier = Modifier.size(34.dp))
        Text(title, color = Paper, fontWeight = FontWeight.Bold)
        Text(message, color = Muted, fontSize = 12.sp)
        TextButton(onClick = onAdd) { Text("Add bottle", color = Gold) }
    }
}

@Composable
fun BottleRow(bottle: Bottle, onClick: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth().clickable { onClick() }) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(bottle.brand, color = Paper, fontWeight = FontWeight.SemiBold)
                Text("${bottle.type} • ${bottle.sizeMl} ml", color = Muted, fontSize = 11.sp)
            }
            Text(bottle.shotsLeft?.let { "${String.format("%.1f", it)} shots" } ?: "Not weighed", color = Gold, fontSize = 12.sp)
        }
    }
}

private fun fmt(value: Double): String = String.format("%.1f", value)


private fun loadBottles(context: Context): List<Bottle> {
    return try {
        val raw = context.getSharedPreferences("pourcount", Context.MODE_PRIVATE).getString("bottles", "[]") ?: "[]"
        val array = JSONArray(raw)
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            Bottle(
                id = item.getString("id"),
                brand = item.getString("brand"),
                type = item.getString("type"),
                sizeMl = item.getInt("sizeMl"),
                emptyWeightG = item.getDouble("emptyWeightG"),
                shotWeightG = item.getDouble("shotWeightG"),
                currentWeightG = if (item.isNull("currentWeightG")) null else item.getDouble("currentWeightG")
            )
        }
    } catch (_: Exception) { emptyList() }
}

private fun saveBottles(context: Context, bottles: List<Bottle>) {
    val array = JSONArray()
    bottles.forEach { bottle ->
        array.put(JSONObject().apply {
            put("id", bottle.id)
            put("brand", bottle.brand)
            put("type", bottle.type)
            put("sizeMl", bottle.sizeMl)
            put("emptyWeightG", bottle.emptyWeightG)
            put("shotWeightG", bottle.shotWeightG)
            put("currentWeightG", bottle.currentWeightG ?: JSONObject.NULL)
        })
    }
    context.getSharedPreferences("pourcount", Context.MODE_PRIVATE)
        .edit().putString("bottles", array.toString()).apply()
}
