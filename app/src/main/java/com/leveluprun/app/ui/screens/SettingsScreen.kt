package com.leveluprun.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.leveluprun.app.LevelUpApp
import com.leveluprun.app.analysis.Fmt
import com.leveluprun.app.ble.HrStatus
import com.leveluprun.app.importer.Importers
import com.leveluprun.app.ui.components.Muted
import com.leveluprun.app.ui.components.SystemWindow
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(app: LevelUpApp, onImported: (String) -> Unit) {
    val context = LocalContext.current
    val profile by app.profile.profile.collectAsState()
    val hrStatus by app.heartRate.status.collectAsState()
    val found by app.heartRate.found.collectAsState()
    val bpm by app.heartRate.bpm.collectAsState()
    val scope = rememberCoroutineScope()
    var importMsg by remember { mutableStateOf<String?>(null) }

    // ---- Importar archivos del reloj ----
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            var ok = 0
            var lastId: String? = null
            val errors = mutableListOf<String>()
            var xpTotal = 0
            for (uri in uris) {
                try {
                    val name = fileName(context, uri)
                    val bytes = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    } ?: continue
                    val record = withContext(Dispatchers.Default) { Importers.import(name, bytes) }
                    xpTotal += app.saveWithXp(record)
                    lastId = record.id
                    ok++
                } catch (e: Exception) {
                    errors += (e.message ?: "error")
                }
            }
            importMsg = "Importadas $ok actividades (+$xpTotal XP)" + if (errors.isNotEmpty()) ". Errores: ${errors.joinToString()}" else ""
            if (ok == 1 && lastId != null) onImported(lastId)
        }
    }

    // ---- Imágenes de anime personalizadas ----
    fun persist(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
        }
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { persist(uri); app.profile.update { it.copy(avatarUri = uri.toString()) } }
    }
    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { persist(uri); app.profile.update { it.copy(bannerUri = uri.toString()) } }
    }

    // ---- Permisos Bluetooth ----
    val btPerms = if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.all { it }) app.heartRate.startScan()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("[ CONFIGURACIÓN DEL SISTEMA ]", style = SysLabel, color = Sys.Glow)

        // ---------- Perfil ----------
        SystemWindow("Perfil del cazador") {
            var name by remember { mutableStateOf(profile.hunterName) }
            var age by remember { mutableStateOf(profile.age.toString()) }
            var weight by remember { mutableStateOf(profile.weightKg.toString()) }
            var maxHr by remember { mutableStateOf(if (profile.maxHr > 0) profile.maxHr.toString() else "") }
            var restHr by remember { mutableStateOf(profile.restHr.toString()) }
            OutlinedTextField(name, { name = it }, label = { Text("Nombre de cazador") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Edad", age, Modifier.weight(1f)) { age = it }
                NumField("Peso (kg)", weight, Modifier.weight(1f), decimal = true) { weight = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Pulso máx.", maxHr, Modifier.weight(1f)) { maxHr = it }
                NumField("Pulso reposo", restHr, Modifier.weight(1f)) { restHr = it }
            }
            Muted("Si dejas vacío el pulso máximo se estima con 208 − 0,7 × edad = ${(208 - 0.7 * (age.toIntOrNull() ?: 30)).toInt()} ppm.")
            Button(
                onClick = {
                    app.profile.update {
                        it.copy(
                            hunterName = name.ifBlank { "Cazador" },
                            age = age.toIntOrNull() ?: it.age,
                            weightKg = weight.replace(',', '.').toDoubleOrNull() ?: it.weightKg,
                            maxHr = maxHr.toIntOrNull() ?: 0,
                            restHr = restHr.toIntOrNull() ?: it.restHr,
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Sys.Blue),
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("GUARDAR PERFIL", color = Color.Black, style = SysLabel) }
        }

        // ---------- Pulsómetro / reloj ----------
        SystemWindow("Reloj / pulsómetro Bluetooth", accent = Sys.Red) {
            Text("Estado: ${hrStatus.label}${if (hrStatus == HrStatus.CONNECTED && bpm > 0) " · $bpm ppm" else ""}", color = Sys.Text)
            profile.hrDeviceName?.let { Muted("Guardado: $it") }
            Muted(
                "Activa en tu reloj la opción \"Emitir / transmitir frecuencia cardiaca\" (Broadcast HR) " +
                    "o usa una banda de pecho. La app la detecta con el estándar Bluetooth Heart Rate.",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = { btLauncher.launch(btPerms) }) { Text("BUSCAR") }
                if (hrStatus == HrStatus.CONNECTED || hrStatus == HrStatus.CONNECTING) {
                    OutlinedButton(onClick = { app.heartRate.disconnect() }) { Text("DESCONECTAR") }
                } else if (profile.hrDeviceAddress != null) {
                    OutlinedButton(onClick = { app.heartRate.connect(profile.hrDeviceAddress!!) }) { Text("RECONECTAR") }
                }
            }
            found.forEach { d ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            app.heartRate.connect(d.address)
                            app.profile.update { it.copy(hrDeviceAddress = d.address, hrDeviceName = d.name) }
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("❤ ${d.name}", color = Sys.Text, modifier = Modifier.weight(1f))
                    Text("${d.rssi} dBm", color = Sys.Muted)
                }
            }
        }

        // ---------- Importar ----------
        SystemWindow("Importar entrenamientos del reloj", accent = Sys.Purple) {
            Muted(
                "Exporta la actividad desde la app de tu reloj (Garmin Connect, Coros, Polar Flow, Zepp, Huawei Health, Strava…) " +
                    "como archivo .FIT, .GPX o .TCX e impórtala aquí. Se analiza igual que las grabadas con el móvil.",
            )
            Button(
                onClick = { importLauncher.launch(arrayOf("*/*")) },
                colors = ButtonDefaults.buttonColors(containerColor = Sys.Purple),
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("ELEGIR ARCHIVOS", style = SysLabel) }
            importMsg?.let { Text(it, color = Sys.Gold, modifier = Modifier.padding(top = 6.dp)) }
        }

        // ---------- Avisos ----------
        SystemWindow("Avisos por voz y grabación") {
            ToggleRow("Avisos por voz", profile.voiceEnabled) { v -> app.profile.update { it.copy(voiceEnabled = v) } }
            ToggleRow("Auto-pausa al detenerte", profile.autoPause) { v -> app.profile.update { it.copy(autoPause = v) } }
            Text("Aviso cada:", color = Sys.Text, modifier = Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0.5, 1.0, 2.0, 5.0).forEach { km ->
                    val sel = profile.voiceEveryKm == km
                    OutlinedButton(
                        onClick = { app.profile.update { it.copy(voiceEveryKm = km) } },
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (sel) Sys.Blue.copy(alpha = 0.3f) else Color.Transparent),
                    ) { Text(if (km < 1) "500 m" else "${km.toInt()} km") }
                }
            }
            var pace by remember {
                mutableStateOf(if (profile.targetPaceSecPerKm > 0) Fmt.pace(profile.targetPaceSecPerKm.toDouble()) else "")
            }
            OutlinedTextField(
                pace, { v ->
                    pace = v
                    val parts = v.split(":")
                    val secs = if (parts.size == 2) (parts[0].toIntOrNull() ?: 0) * 60 + (parts[1].toIntOrNull() ?: 0) else 0
                    app.profile.update { it.copy(targetPaceSecPerKm = secs) }
                },
                label = { Text("Ritmo objetivo (mm:ss por km, vacío = sin objetivo)") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }

        // ---------- Apariencia ----------
        SystemWindow("Apariencia anime", accent = Sys.Gold) {
            Muted("Elige tus imágenes favoritas de anime (Solo Leveling, One Punch Man…) desde la galería.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = { avatarPicker.launch(arrayOf("image/*")) }) { Text("AVATAR") }
                OutlinedButton(onClick = { bannerPicker.launch(arrayOf("image/*")) }) { Text("FONDO") }
                OutlinedButton(onClick = { app.profile.update { it.copy(avatarUri = null, bannerUri = null) } }) { Text("QUITAR") }
            }
        }

        // ---------- Mapas ----------
        SystemWindow("Mapas sin conexión") {
            Muted(
                "El mapa es OpenStreetMap. Todo lo que veas con conexión se guarda en el teléfono (hasta ~600 MB) " +
                    "y se sigue viendo sin cobertura. Consejo: antes de una ruta nueva, recórrela en el mapa con WiFi " +
                    "a los niveles de zoom que vayas a usar. La grabación GPS NO necesita internet.",
            )
        }
        Spacer(Modifier.width(1.dp))
    }
}

@Composable
private fun NumField(label: String, value: String, modifier: Modifier, decimal: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { v -> onChange(v.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }) },
        label = { Text(label) }, singleLine = true, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Sys.Text, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Sys.Blue))
    }
}

private fun fileName(context: android.content.Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) return c.getString(0) ?: "archivo"
    }
    return uri.lastPathSegment ?: "archivo"
}
