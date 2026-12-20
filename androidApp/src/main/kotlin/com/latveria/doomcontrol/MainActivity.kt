package com.latveria.doomcontrol

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.*

// Palette "Armatura di Doom"
private val Green = Color(0xFF3DFF9A)
private val DeepGreen = Color(0xFF12311F)
private val Background = Color(0xFF08130D)
private val Night = Color(0xFF040806)
private val Panel = Color(0xFF0F1C15)
private val Line = Color(0xFF2C4236)
private val Ink = Color(0xFFE8F5EC)
private val Muted = Color(0xFF8FA89A)
private val Danger = Color(0xFFFF7A6B)
private val Silver = Color(0xFFB8C6BE)

@SuppressLint("MissingPermission")
class MainActivity : ComponentActivity() {

    private var permissionsGranted by mutableStateOf(false)
    private var microphoneGranted by mutableStateOf(false)
    private var voiceStartRequested by mutableStateOf(false)

    private val permissions = arrayOf(
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_CONNECT
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        DoomLink.init(this)

        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 102)
        }

        permissionsGranted = permissions.all {
            checkSelfPermission(it) ==
                PackageManager.PERMISSION_GRANTED
        }
        microphoneGranted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

        if (!permissionsGranted) {
            requestPermissions(permissions, 100)
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Green,
                    background = Background,
                    surface = Panel,
                    onSurface = Silver
                )
            ) {
                LatveriaScreen()
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        permissionsGranted = this.permissions.all {
            checkSelfPermission(it) ==
                PackageManager.PERMISSION_GRANTED
        }
        if (requestCode == 101) {
            microphoneGranted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (!microphoneGranted) voiceStartRequested = false
        }
    }

    @Composable
    private fun LatveriaScreen() {

        val prefs = remember {
            getSharedPreferences(
                "latveria_v2",
                MODE_PRIVATE
            )
        }

        var status by DoomLink.status

        val connected by DoomLink.connected

        var devices by remember {
            mutableStateOf<List<NearbyDevice>>(emptyList())
        }

        var selected by remember {
            mutableStateOf(
                prefs.getString("led_name", "") ?: ""
            )
        }

        var address by remember {
            mutableStateOf(
                prefs.getString("led_address", "") ?: ""
            )
        }

        var mode by DoomLink.mode

        var brightness by DoomLink.brightness

        var voiceStatus by remember { mutableStateOf("Victor in standby") }
        var heardText by remember { mutableStateOf("") }
        var voiceActive by remember { mutableStateOf(false) }
        var audioDevices by remember { mutableStateOf<List<AudioDeviceInfo>>(emptyList()) }
        var selectedAudioId by remember { mutableStateOf<Int?>(null) }

        val victor = remember {
            VictorEngine(
                context = this@MainActivity,
                onCommand = { command ->
                    if (connected) {
                        runOnUiThread { mode = command }
                        true
                    } else {
                        false
                    }
                },
                onStatus = { message ->
                    runOnUiThread {
                        voiceStatus = message
                        if (message == "Victor in standby" ||
                            message == "Ascolto terminato" ||
                            message.startsWith("Errore audio:") ||
                            message.startsWith("Errore microfono:") ||
                            message.startsWith("Errore modello:")) {
                            voiceActive = false
                        }
                    }
                },
                onHeard = { text ->
                    runOnUiThread { heardText = text }
                }
            )
        }

        fun startVictor() {
            if (microphoneGranted) {
                voiceStartRequested = false
                voiceActive = true
                victor.start()
            } else {
                voiceStartRequested = true
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            }
        }

        LaunchedEffect(microphoneGranted, voiceStartRequested) {
            if (microphoneGranted && voiceStartRequested) startVictor()
        }

        val discovery = remember {
            BluetoothDiscovery(
                context = this@MainActivity,
                onDevices = {
                    devices = it
                },
                onStatus = {
                    status = it
                }
            )
        }

        val bluetoothManager = remember {
            getSystemService(
                Context.BLUETOOTH_SERVICE
            ) as BluetoothManager
        }

        DisposableEffect(Unit) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_START) {
                    DoomLink.onAppVisible()
                }
                if (event == Lifecycle.Event.ON_STOP) {
                    victor.stop()
                    voiceActive = false
                    selectedAudioId = null
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                victor.close()
                discovery.stop()
                // Il collegamento con le luci NON si chiude qui:
                // vive in DoomLink e nel servizio in primo piano.
            }
        }

        // Livello degli occhi mostrato a schermo: segue la stessa animazione delle luci.
        var eyeLevel by remember { mutableStateOf(0.1f) }

        LaunchedEffect(mode, connected) {
            var t = 0.0
            while (true) {
                eyeLevel = if (connected && mode != "SPENTO") {
                    (animation(mode, t) * (brightness / 100f).coerceIn(0.15f, 1f))
                        .toFloat()
                        .coerceIn(0.12f, 1f)
                } else {
                    0.1f
                }
                delay(60)
                t += 0.06
            }
        }

        val modeButtons = listOf(
            "Normale" to "NORMALE",
            "Battaglia" to "BATTAGLIA",
            "Energia" to "ENERGIA",
            "Mistica" to "MISTICA",
            "Minaccia" to "MINACCIA",
            "Fantasma" to "FANTASMA",
            "Cuore" to "CUORE",
            "Reattore" to "REATTORE",
            "Riposo" to "RIPOSO",
            "Attivazione" to "ATTIVAZIONE",
            "Cinema" to "CINEMA",
            "Spegni" to "SPENTO"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(DeepGreen, Background, Night),
                        center = Offset(540f, 380f),
                        radius = 1600f
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {

                // ------------------------------------------------ intestazione
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "LATVERIA",
                            color = Green,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 3.sp
                        )
                        Text(
                            "DOOM CONTROL",
                            color = Muted,
                            fontSize = 11.sp,
                            letterSpacing = 4.sp
                        )
                    }
                    StatusPill(connected)
                }

                // ------------------------------------------------ occhi
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.verticalGradient(listOf(Color(0xFF1B2A22), Color(0xFF0D1611)))
                        )
                        .border(1.dp, Line, RoundedCornerShape(28.dp)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(46.dp)) {
                        Eye(eyeLevel, left = true)
                        Eye(eyeLevel, left = false)
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(
                        if (connected) displayName(mode) else "OFFLINE",
                        color = if (connected) Ink else Danger,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (connected)
                            "${selected.ifBlank { "Luci" }} · intensità ${brightness.toInt()}%"
                        else
                            status,
                        color = Muted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                // ------------------------------------------------ intensità
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "INTENSITÀ DEGLI OCCHI",
                        color = Muted,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp
                    )
                    Slider(
                        value = brightness,
                        onValueChange = { brightness = it },
                        valueRange = 0f..100f,
                        enabled = connected,
                        colors = SliderDefaults.colors(
                            thumbColor = Green,
                            activeTrackColor = Green,
                            inactiveTrackColor = Line
                        )
                    )
                }

                // ------------------------------------------------ modalità
                modeButtons.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { (label, key) ->
                            val active = if (key == "CINEMA") false else mode == key
                            ModeButton(
                                label = label,
                                active = active,
                                danger = key == "SPENTO",
                                enabled = connected,
                                modifier = Modifier.weight(1f)
                            ) {
                                mode = if (key == "CINEMA") "SPENTO" else key
                            }
                        }
                    }
                }

                // ------------------------------------------------ Victor
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Panel)
                        .border(1.dp, Line, RoundedCornerShape(22.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    MicButton(active = voiceActive) {
                        if (voiceActive) {
                            victor.stop()
                            voiceActive = false
                            selectedAudioId = null
                        } else startVictor()
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            if (voiceActive) "VICTOR IN ASCOLTO" else "VICTOR IN STANDBY",
                            color = if (voiceActive) Green else Muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp
                        )
                        Text(
                            if (heardText.isNotBlank()) "«$heardText»" else voiceStatus,
                            color = Muted,
                            fontSize = 12.sp
                        )
                        if (!microphoneGranted) {
                            Text("Tocca il microfono e autorizzalo.", color = Muted, fontSize = 11.sp)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Test voce", Modifier.weight(1f)) {
                        victor.speak("Victor operativo. In attesa di ordini.")
                    }
                    GhostButton("Test microfono", Modifier.weight(1f), enabled = !voiceActive) {
                        startVictor()
                    }
                }

                // ------------------------------------------------ collegamento luci
                SectionTitle("COLLEGAMENTO LUCI")

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Panel)
                        .border(1.dp, Line, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        selected.ifBlank { "Nessuna centralina scelta" },
                        color = Ink,
                        fontWeight = FontWeight.Bold
                    )
                    if (address.isNotBlank()) {
                        Text(address, color = Muted, fontSize = 12.sp)
                    }
                    Text(status, color = Muted, fontSize = 12.sp)

                    if (!permissionsGranted) {
                        GhostButton("Autorizza Bluetooth") {
                            requestPermissions(permissions, 100)
                        }
                    }

                    if (connected) {
                        GhostButton("Disconnetti le luci", danger = true) {
                            DoomLink.disconnect()
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GhostButton(
                                "Cerca luci",
                                Modifier.weight(1f),
                                enabled = permissionsGranted
                            ) {
                                discovery.start()
                            }
                            GhostButton(
                                "Riconnetti",
                                Modifier.weight(1f),
                                enabled = permissionsGranted && address.isNotBlank()
                            ) {
                                discovery.stop()
                                DoomLink.connectSaved(address)
                            }
                        }
                    }

                    devices.forEach { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0B160F))
                                .border(1.dp, Line, RoundedCornerShape(14.dp))
                                .clickable(enabled = permissionsGranted) {
                                    discovery.stop()
                                    selected = item.name
                                    address = item.address
                                    prefs.edit()
                                        .putString("led_name", selected)
                                        .putString("led_address", address)
                                        .apply()
                                    mode = "SPENTO"
                                    DoomLink.connect(item.device)
                                }
                                .padding(12.dp)
                        ) {
                            Text(item.name, color = Green, fontWeight = FontWeight.Bold)
                            Text("${item.address} · ${item.rssi} dBm", color = Muted, fontSize = 12.sp)
                        }
                    }
                }

                // ------------------------------------------------ auricolari
                SectionTitle("AURICOLARI")

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Panel)
                        .border(1.dp, Line, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        if (selectedAudioId == null) "Audio del telefono"
                        else audioDevices.firstOrNull { it.id == selectedAudioId }
                            ?.productName?.toString() ?: "Dispositivo esterno",
                        color = Ink,
                        fontWeight = FontWeight.Bold
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        GhostButton("Cerca auricolari", enabled = permissionsGranted) {
                            audioDevices = victor.audioDevices()
                            if (audioDevices.isEmpty()) {
                                voiceStatus = "Nessun auricolare disponibile: uso il microfono del telefono."
                            }
                        }
                        audioDevices.forEach { device ->
                            ModeButton(
                                label = device.productName.toString(),
                                active = selectedAudioId == device.id,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val wasActive = voiceActive
                                voiceActive = false
                                if (victor.selectAudio(device)) {
                                    selectedAudioId = device.id
                                    if (wasActive) startVictor()
                                }
                            }
                        }
                    } else {
                        Text(
                            "La scelta degli auricolari richiede Android 12 o successivo.",
                            color = Muted,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    "PROPERTY OF VICTOR VON DOOM",
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    color = Muted,
                    fontSize = 10.sp,
                    letterSpacing = 3.sp
                )
            }
        }
    }
}

private fun displayName(mode: String): String =
    if (mode == "SPENTO") "OCCHI SPENTI" else mode


private fun pulse(
    time: Double,
    period: Double
): Double {
    return (
        sin(2.0 * PI * time / period) + 1.0
    ) / 2.0
}

private fun animation(
    mode: String,
    t: Double
): Double {

    return when (mode) {

        "NORMALE" -> 0.75

        "RIPOSO" -> 0.20

        "BATTAGLIA" ->
            0.30 + 0.70 * pulse(t, 0.8)

        "ENERGIA" ->
            0.15 + 0.85 * ((t % 0.9) / 0.9)

        "MISTICA" ->
            0.15 + 0.70 * pulse(t, 1.3)

        "MINACCIA" ->
            0.25 + 0.75 * pulse(t, 1.0)

        "FANTASMA" ->
            0.05 + 0.60 * pulse(t, 1.8)

        "CUORE" -> {
            val p = t % 1.4
            val a = exp(-((p - 0.15) / 0.11).pow(2))
            val b = exp(-((p - 0.42) / 0.12).pow(2))

            (0.25 + 0.65 * a + 0.45 * b)
                .coerceAtMost(1.0)
        }

        "REATTORE" ->
            0.45 + 0.55 * pulse(t, 1.6)

        "ATTIVAZIONE" ->
            (0.05 + t).coerceAtMost(0.75)

        else -> 0.0
    }
}

@Composable
private fun StatusPill(connected: Boolean) {
    val tint = if (connected) Green else Danger
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.12f))
            .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(tint)
        )
        Text(
            if (connected) "Collegato" else "Scollegato",
            color = if (connected) Color(0xFFBFFFDC) else Color(0xFFFFC2BA),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun Eye(level: Float, left: Boolean) {
    val shape = if (left)
        RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 4.dp, bottomStart = 18.dp)
    else
        RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomEnd = 18.dp, bottomStart = 4.dp)

    Box(contentAlignment = Alignment.Center) {
        // alone luminoso
        Box(
            Modifier
                .size(width = 140.dp, height = 70.dp)
                .background(
                    Brush.radialGradient(
                        listOf(Green.copy(alpha = 0.45f * level), Color.Transparent)
                    )
                )
        )
        Box(
            Modifier
                .size(width = 92.dp, height = 18.dp)
                .clip(shape)
                .background(Green.copy(alpha = 0.25f + 0.75f * level))
        )
    }
}

@Composable
private fun SectionTitle(label: String) {
    Text(
        label,
        color = Muted,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 2.sp,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun ModeButton(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    enabled: Boolean = true,
    action: () -> Unit
) {
    val accent = if (danger) Danger else Green
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(
                when {
                    active -> accent.copy(alpha = 0.22f)
                    danger -> Color(0xFF1C1010)
                    else -> Color(0xFF0F1C15)
                }
            )
            .border(
                if (active) 1.5.dp else 1.dp,
                when {
                    active -> accent
                    danger -> Color(0xFF5A2A2A)
                    else -> Line
                },
                shape
            )
            .clickable(enabled = enabled, onClick = action)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = when {
                !enabled -> Muted.copy(alpha = 0.5f)
                active || danger -> accent
                else -> Color(0xFFCFE6D8)
            },
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun GhostButton(
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    danger: Boolean = false,
    action: () -> Unit
) {
    val accent = if (danger) Danger else Green
    OutlinedButton(
        onClick = action,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = if (enabled) 0.6f else 0.2f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = accent
        )
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MicButton(active: Boolean, action: () -> Unit) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(if (active) Color(0xFF16402A) else Color(0xFF14221A))
            .border(if (active) 1.5.dp else 1.dp, if (active) Green else Line, CircleShape)
            .clickable(onClickLabel = if (active) "Ferma Victor" else "Attiva Victor", onClick = action),
        contentAlignment = Alignment.Center
    ) {
        val color = if (active) Green else Muted
        Canvas(Modifier.size(24.dp)) {
            val w = size.width
            val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.375f, w * 0.12f),
                size = Size(w * 0.25f, w * 0.46f),
                cornerRadius = CornerRadius(w * 0.125f),
                style = stroke
            )
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(w * 0.2f, w * 0.17f),
                size = Size(w * 0.6f, w * 0.6f),
                style = stroke
            )
            drawLine(color, Offset(w * 0.5f, w * 0.77f), Offset(w * 0.5f, w * 0.9f), stroke.width, StrokeCap.Round)
        }
    }
}
