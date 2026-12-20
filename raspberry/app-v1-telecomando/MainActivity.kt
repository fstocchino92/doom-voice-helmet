
package com.latveria.doomcontrol

import android.os.Bundle
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private val Green = Color(0xFF00E676)
private val Background = Color(0xFF080F0B)
private val Panel = Color(0xFF14231A)
private val Silver = Color(0xFFB8C6BE)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val permission = "android.permission.ACCESS_LOCAL_NETWORK"

        if (
            Build.VERSION.SDK_INT >= 37 &&
            checkSelfPermission(permission) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(permission), 100)
        }

        val prefs = getSharedPreferences(
            "latveria", MODE_PRIVATE
        )

        setContent {

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Green,
                    background = Background,
                    surface = Panel,
                    onSurface = Silver
                )
            ) {
                var host by remember {
                    mutableStateOf(
                        prefs.getString(
                            "host", "doom.local"
                        ) ?: "doom.local"
                    )
                }

                var token by remember {
                    mutableStateOf(
                        prefs.getString("token", "") ?: ""
                    )
                }

                var status by remember {
                    mutableStateOf("NON CONNESSO")
                }

                var temperature by remember {
                    mutableStateOf("--")
                }

                var ram by remember {
                    mutableStateOf("--")
                }

                var power by remember {
                    mutableStateOf("--")
                }

                var message by remember {
                    mutableStateOf("Sistema in attesa")
                }

                var settings by remember {
                    mutableStateOf(false)
                }

                var confirmation by remember {
                    mutableStateOf("")
                }

                var logs by remember {
                    mutableStateOf("")
                }

                var busy by remember {
                    mutableStateOf(false)
                }

                fun request(
                    path: String,
                    post: Boolean = false
                ) {
                    if (busy) return

                    val address = host.trim()
                    val secret = token

                    busy = true

                    thread {
                        var connection: HttpURLConnection? = null

                        try {
                            connection = URL(
                                "http://$address:8765$path"
                            ).openConnection()
                                as HttpURLConnection

                            connection.connectTimeout = 4000
                            connection.readTimeout = 10000
                            connection.instanceFollowRedirects = false

                            connection.requestMethod =
                                if (post) "POST" else "GET"

                            connection.setRequestProperty(
                                "Authorization",
                                "Bearer $secret"
                            )

                            if (post) {
                                connection.doOutput = true
                                connection.setFixedLengthStreamingMode(0)
                                connection.outputStream.close()
                            }

                            val code = connection.responseCode

                            val stream =
                                if (code in 200..299)
                                    connection.inputStream
                                else connection.errorStream

                            val body = stream
                                ?.bufferedReader()
                                ?.use { it.readText() } ?: ""

                            if (code !in 200..299) {
                                error("HTTP $code: $body")
                            }

                            val json = JSONObject(body)

                            runOnUiThread {
                                busy = false
                                status = "ONLINE"

                                message = json.optString(
                                    "message",
                                    "Operazione completata"
                                )

                                if (path == "/status") {
                                    temperature = json.optString(
                                        "temperature", "--"
                                    )

                                    ram = json.optString(
                                        "ram", "--"
                                    )

                                    power = json.optString(
                                        "power", "--"
                                    )

                                    status = json.optString(
                                        "service", "ONLINE"
                                    )
                                }

                                if (path == "/logs") {
                                    logs = json.optString("logs")
                                }
                            }

                        } catch (e: Exception) {

                            runOnUiThread {
                                busy = false
                                status = "ERRORE"
                                message = e.message ?: "Connessione fallita"
                            }

                        } finally {
                            connection?.disconnect()
                        }
                    }
                }

                val discovery = remember {
                    DoomDiscovery(
                        context = this@MainActivity,
                        onFound = { ip ->
                            host = ip
                            prefs.edit()
                                .putString("host", ip)
                                .apply()
                            message = "DOOM individuato: $ip"
                            if (token.isNotBlank()) {
                                request("/status")
                            }
                        },
                        onMessage = { result ->
                            message = result
                        }
                    )
                }

                LaunchedEffect(Unit) {
                    discovery.start()
                }

                DisposableEffect(Unit) {
                    onDispose {
                        discovery.stop()
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Background
                ) {

                    Column(
                        modifier = Modifier
                            .safeDrawingPadding()
                            .verticalScroll(
                                rememberScrollState()
                            )
                            .padding(18.dp),
                        verticalArrangement =
                            Arrangement.spacedBy(12.dp)
                    ) {

                        Text(
                            "LATVERIA",
                            color = Green,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 4.sp
                        )

                        Text(
                            "D O O M   C O N T R O L",
                            color = Silver,
                            fontSize = 13.sp
                        )

                        HorizontalDivider(color = Green)

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = Panel
                            )
                        ) {
                            Column(
                                Modifier.padding(16.dp)
                            ) {
                                Text(
                                    status,
                                    color = Green,
                                    fontWeight = FontWeight.Bold
                                )

                                Text("Raspberry Pi 3 A+")
                                Text("DOOM V5")
                                Text(host, color = Silver)
                            }
                        }

                        Row(
                            horizontalArrangement =
                                Arrangement.spacedBy(8.dp)
                        ) {
                            Stat(
                                "TEMP",
                                temperature,
                                Modifier.weight(1f)
                            )

                            Stat(
                                "RAM",
                                ram,
                                Modifier.weight(1f)
                            )

                            Stat(
                                "POWER",
                                power,
                                Modifier.weight(1f)
                            )
                        }

                        DoomButton(
                            "CERCA DOOM",
                            Modifier.fillMaxWidth(),
                            enabled = !busy
                        ) {
                            discovery.start()
                        }

                        DoomButton(
                            "AGGIORNA SISTEMA",
                            Modifier.fillMaxWidth(),
                            enabled = !busy
                        ) {
                            request("/status")
                        }

                        if (busy) {
                            LinearProgressIndicator(
                                Modifier.fillMaxWidth(),
                                color = Green
                            )
                        }

                        Text(message, color = Silver)

                        Section("GREEN ENERGY CONTROL")

                        val modes = listOf(
                            "ACCENDI" to "normale",
                            "SPEGNI" to "spento",
                            "BATTAGLIA" to "battaglia",
                            "ENERGIA" to "energia",
                            "MISTICA" to "mistica",
                            "MINACCIA" to "minaccia",
                            "FANTASMA" to "fantasma",
                            "CUORE" to "cuore",
                            "REATTORE" to "reattore",
                            "RIPOSO" to "riposo",
                            "CINEMA" to "spento",
                            "ATTIVAZIONE" to "attivazione"
                        )

                        modes.chunked(2).forEach { pair ->

                            Row(
                                horizontalArrangement =
                                    Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { (label, mode) ->

                                    DoomButton(
                                        label,
                                        Modifier.weight(1f),
                                        enabled = !busy
                                    ) {
                                        request(
                                            "/mode/$mode",
                                            true
                                        )
                                    }
                                }
                            }
                        }

                        Section("EMERGENCY PROTOCOL")

                        DoomButton(
                            "RIAVVIA VICTOR",
                            Modifier.fillMaxWidth(),
                            enabled = !busy
                        ) {
                            request("/restart", true)
                        }

                        DoomButton(
                            "REGISTRO ERRORI",
                            Modifier.fillMaxWidth(),
                            enabled = !busy
                        ) {
                            request("/logs")
                        }

                        DoomButton(
                            "IMPOSTAZIONI CONNESSIONE",
                            Modifier.fillMaxWidth()
                        ) {
                            settings = true
                        }

                        DoomButton(
                            "RIAVVIA RASPBERRY",
                            Modifier.fillMaxWidth(),
                            enabled = !busy
                        ) {
                            confirmation = "reboot"
                        }

                        DoomButton(
                            "ARRESTA SISTEMA",
                            Modifier.fillMaxWidth(),
                            enabled = !busy
                        ) {
                            confirmation = "poweroff"
                        }

                        Spacer(Modifier.height(12.dp))

                        Text(
                            "PROPERTY OF VICTOR VON DOOM",
                            color = Silver,
                            fontSize = 10.sp,
                            modifier = Modifier.align(
                                Alignment.CenterHorizontally
                            )
                        )
                    }
                }

                if (settings) {

                    AlertDialog(
                        onDismissRequest = {
                            settings = false
                        },
                        title = {
                            Text("Connessione Latveria")
                        },
                        text = {
                            Column {

                                OutlinedTextField(
                                    value = host,
                                    onValueChange = { host = it },
                                    label = {
                                        Text("IP Raspberry")
                                    },
                                    singleLine = true
                                )

                                Spacer(Modifier.height(10.dp))

                                OutlinedTextField(
                                    value = token,
                                    onValueChange = { token = it },
                                    label = {
                                        Text("Codice di accesso")
                                    },
                                    visualTransformation =
                                        PasswordVisualTransformation(),
                                    singleLine = true
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    prefs.edit()
                                        .putString("host", host)
                                        .putString("token", token)
                                        .apply()

                                    settings = false
                                }
                            ) {
                                Text("SALVA")
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    settings = false
                                }
                            ) {
                                Text("CHIUDI")
                            }
                        }
                    )
                }

                if (confirmation.isNotEmpty()) {

                    AlertDialog(
                        onDismissRequest = {
                            confirmation = ""
                        },
                        title = {
                            Text("Conferma operazione")
                        },
                        text = {
                            Text(
                                if (confirmation == "reboot")
                                    "Riavviare il Raspberry?"
                                else
                                    "Arrestare il Raspberry?"
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val action = confirmation
                                    confirmation = ""
                                    request("/$action", true)
                                }
                            ) {
                                Text("CONFERMA")
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    confirmation = ""
                                }
                            ) {
                                Text("ANNULLA")
                            }
                        }
                    )
                }

                if (logs.isNotEmpty()) {

                    AlertDialog(
                        onDismissRequest = { logs = "" },
                        title = { Text("Registro DOOM") },
                        text = {
                            Text(
                                logs,
                                modifier = Modifier
                                    .heightIn(max = 400.dp)
                                    .verticalScroll(
                                        rememberScrollState()
                                    ),
                                fontSize = 11.sp
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = { logs = "" }
                            ) {
                                Text("CHIUDI")
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun Section(label: String) {
    Text(
        label,
        color = Green,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 2.sp
    )
}

@Composable
private fun Stat(
    label: String,
    value: String,
    modifier: Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = Panel
        )
    ) {
        Column(
            Modifier.padding(12.dp)
        ) {
            Text(label, fontSize = 10.sp)
            Text(
                value,
                color = Green,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun DoomButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    action: () -> Unit
) {
    OutlinedButton(
        onClick = action,
        enabled = enabled,
        modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            1.dp, Green.copy(alpha = 0.4f)
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Panel,
            contentColor = Green
        )
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
