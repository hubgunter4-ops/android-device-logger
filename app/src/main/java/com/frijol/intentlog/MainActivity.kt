package com.frijol.intentlog

import android.Manifest
import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.StatFs
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Registro general del dispositivo — solo diagnóstico.
 * Sin root, sin explotación: intents, dispositivo, red y logcat propio.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var tvCurrent: TextView
    private lateinit var tvHistory: TextView
    private lateinit var tvDevice: TextView
    private lateinit var tvNetwork: TextView
    private lateinit var tvLogcat: TextView
    private var currentDetails: String = ""
    private var lastIntent: Intent? = null
    private var lastLogcat: String = "(aún no actualizado)"

    private val logFile: File
        get() = File(filesDir, "intent-log.txt")

    private val deviceLogFile: File
        get() = File(filesDir, "device-log.txt")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvCurrent = findViewById(R.id.tvCurrent)
        tvHistory = findViewById(R.id.tvHistory)
        tvDevice = findViewById(R.id.tvDevice)
        tvNetwork = findViewById(R.id.tvNetwork)
        tvLogcat = findViewById(R.id.tvLogcat)

        findViewById<Button>(R.id.btnShare).setOnClickListener { shareCurrent() }
        findViewById<Button>(R.id.btnCopy).setOnClickListener { copyCurrent() }
        findViewById<Button>(R.id.btnResend).setOnClickListener { resendCurrent() }
        findViewById<Button>(R.id.btnClear).setOnClickListener { clearLog() }
        findViewById<Button>(R.id.btnRefresh).setOnClickListener {
            // El permiso de ubicación solo se pide con este toque del
            // usuario, nunca en bucle: si se deniega, la sección Red
            // simplemente muestra el aviso y no vuelve a preguntar sola.
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.ACCESS_FINE_LOCATION
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), REQUEST_LOCATION
                )
            }
            refreshDevice()
            refreshNetwork()
            Toast.makeText(this, "Dispositivo y red actualizados", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnLogcat).setOnClickListener { refreshLogcat() }
        findViewById<Button>(R.id.btnExportAll).setOnClickListener { exportAll() }

        handleIntent(intent)
        refreshHistory()
        refreshDevice()
        refreshNetwork()
        refreshLogcat()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        refreshHistory()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_LOCATION) refreshNetwork()
    }

    // ---------------- Intents (lo que ya existía) ----------------

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        // Al abrirla normal, MAIN no trae nada que registrar.
        if (intent.action == Intent.ACTION_MAIN && intent.data == null && intent.extras == null) {
            tvCurrent.text = "Sin intent todavía.\n\nUsa Compartir o Abrir con en otra app y elige \"Registro del Dispositivo\". Cada intent que te llegue queda guardado abajo, en Historial."
            return
        }
        lastIntent = Intent(intent)
        currentDetails = formatIntent(intent)
        tvCurrent.text = currentDetails
        appendLog(currentDetails)
    }

    private fun formatIntent(intent: Intent): String {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val out = StringBuilder()
        out.append("=== $now ===\n")
        out.append("acción: ${intent.action}\n")
        out.append("data: ${intent.dataString}\n")
        out.append("esquema: ${intent.scheme}\n")
        out.append("tipo MIME: ${intent.type}\n")
        out.append("categorías: ${intent.categories?.joinToString() ?: "-"}\n")
        out.append("flags: 0x${Integer.toHexString(intent.flags)}\n")
        out.append("paquete: ${intent.`package` ?: "-"}\n")
        out.append("componente: ${intent.component?.flattenToShortString() ?: "-"}\n")
        out.append("referrer: ${referrer?.toString() ?: "-"}\n")
        out.append("callingActivity: ${callingActivity?.flattenToShortString() ?: "-"}\n")

        val extras: Bundle? = intent.extras
        if (extras == null || extras.isEmpty) {
            out.append("extras: (ninguno)\n")
        } else {
            out.append("extras:\n")
            for (key in extras.keySet()) {
                val v = extras.get(key)
                val type = v?.javaClass?.simpleName ?: "null"
                out.append("  $key [$type] = $v\n")
            }
        }

        val clip: ClipData? = intent.clipData
        if (clip != null) {
            out.append("clipData: ${clip.description} (${clip.itemCount} items)\n")
            for (i in 0 until clip.itemCount) {
                val item = clip.getItemAt(i)
                out.append("  [$i] text=${item.text} uri=${item.uri} intent=${item.intent}\n")
            }
        }
        return out.toString()
    }

    private fun appendLog(text: String) {
        try {
            logFile.appendText(text + "\n")
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo guardar: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshHistory() {
        tvHistory.text = try {
            if (!logFile.exists()) "(vacío)" else logFile.readText().takeLast(12000)
        } catch (e: Exception) {
            "No se pudo leer el historial: ${e.message}"
        }
    }

    private fun shareCurrent() {
        if (currentDetails.isEmpty()) {
            Toast.makeText(this, "Nada que compartir todavía", Toast.LENGTH_SHORT).show()
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, currentDetails)
        }
        startActivity(Intent.createChooser(send, "Compartir intent registrado"))
    }

    private fun copyCurrent() {
        if (currentDetails.isEmpty()) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("intent", currentDetails))
        Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show()
    }

    private fun resendCurrent() {
        val src = lastIntent ?: run {
            Toast.makeText(this, "Nada que reenviar todavía", Toast.LENGTH_SHORT).show()
            return
        }
        val copy = Intent(src).apply {
            // Quita el componente explícito, si lo traía, para que
            // Android vuelva a mostrar el selector.
            component = null
            `package` = null
        }
        try {
            startActivity(Intent.createChooser(copy, "Reenviar intent"))
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo reenviar: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun clearLog() {
        try {
            if (logFile.exists()) logFile.delete()
            currentDetails = ""
            tvCurrent.text = "Historial borrado."
            refreshHistory()
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo borrar: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------------- Dispositivo ----------------

    private fun formatBytes(bytes: Long): String {
        val gb = bytes.toDouble() / (1024 * 1024 * 1024)
        return if (gb >= 1.0) "%.2f GB".format(gb) else "%.0f MB".format(bytes / (1024.0 * 1024.0))
    }

    private fun deviceText(): String {
        val out = StringBuilder()
        out.append("modelo: ${Build.MODEL}\n")
        out.append("fabricante: ${Build.MANUFACTURER}\n")
        out.append("marca: ${Build.BRAND}\n")
        out.append("dispositivo: ${Build.DEVICE}\n")
        out.append("producto: ${Build.PRODUCT}\n")
        out.append("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n")

        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mem)
        out.append("RAM total: ${formatBytes(mem.totalMem)}\n")
        out.append("RAM disponible: ${formatBytes(mem.availMem)}\n")
        out.append("RAM umbral baja memoria: ${formatBytes(mem.threshold)}\n")
        out.append("memoria baja: ${mem.lowMemory}\n")

        try {
            val stat = StatFs(filesDir.absolutePath)
            val total = stat.blockSizeLong * stat.blockCountLong
            val free = stat.blockSizeLong * stat.availableBlocksLong
            out.append("almacenamiento interno total: ${formatBytes(total)}\n")
            out.append("almacenamiento interno libre: ${formatBytes(free)}\n")
        } catch (e: Exception) {
            out.append("almacenamiento: no disponible (${e.message})\n")
        }

        try {
            val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (battery != null) {
                val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
                val temp = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
                val status = when (battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
                    BatteryManager.BATTERY_STATUS_CHARGING -> "cargando"
                    BatteryManager.BATTERY_STATUS_DISCHARGING -> "descargando"
                    BatteryManager.BATTERY_STATUS_FULL -> "llena"
                    BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "sin cargar"
                    else -> "desconocido"
                }
                val plugged = when (battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)) {
                    BatteryManager.BATTERY_PLUGGED_AC -> "CA"
                    BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                    BatteryManager.BATTERY_PLUGGED_WIRELESS -> "inalámbrica"
                    else -> "no conectado"
                }
                out.append("batería: ${if (pct >= 0) "$pct%" else "desconocida"} ($status, $plugged)\n")
                if (temp >= 0) out.append("temperatura batería: ${temp / 10.0} °C\n")
            } else {
                out.append("batería: no disponible\n")
            }
        } catch (e: Exception) {
            out.append("batería: no disponible (${e.message})\n")
        }
        return out.toString()
    }

    private fun refreshDevice() {
        tvDevice.text = deviceText()
    }

    // ---------------- Red ----------------

    @Suppress("DEPRECATION")
    private fun networkText(): String {
        val out = StringBuilder()
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        try {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            if (caps == null) {
                out.append("red activa: ninguna\n")
            } else {
                val transports = mutableListOf<String>()
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) transports.add("WiFi")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) transports.add("móvil")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) transports.add("Ethernet")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) transports.add("VPN")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) transports.add("Bluetooth")
                out.append("red activa: ${if (transports.isEmpty()) "desconocida" else transports.joinToString(", ")}\n")
                out.append("internet: ${caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)}\n")
                out.append("validada: ${caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)}\n")
            }
        } catch (e: Exception) {
            out.append("red activa: no disponible (${e.message})\n")
        }

        val hasLocation = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasLocation) {
            out.append("WiFi: sin permiso de ubicación — Android no da el SSID sin él.\n")
            out.append("Concede Ubicación a la app y toca \"Actualizar dispositivo y red\".\n")
            return out.toString()
        }

        try {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val info = wifi.connectionInfo
            if (info == null || info.networkId == -1) {
                out.append("WiFi: no conectado\n")
            } else {
                val ip = info.ipAddress
                val ipStr = "${ip and 0xff}.${(ip shr 8) and 0xff}.${(ip shr 16) and 0xff}.${(ip shr 24) and 0xff}"
                out.append("WiFi SSID: ${info.ssid}\n")
                out.append("WiFi BSSID: ${info.bssid}\n")
                out.append("WiFi IP: $ipStr\n")
                out.append("WiFi RSSI: ${info.rssi} dBm\n")
                out.append("WiFi velocidad de enlace: ${info.linkSpeed} Mbps\n")
                out.append("WiFi frecuencia: ${info.frequency} MHz\n")
            }
        } catch (e: SecurityException) {
            out.append("WiFi: sin permiso (${e.message})\n")
        } catch (e: Exception) {
            out.append("WiFi: no disponible (${e.message})\n")
        }
        return out.toString()
    }

    private fun refreshNetwork() {
        tvNetwork.text = networkText()
    }

    // ---------------- Logcat propio ----------------

    private fun refreshLogcat() {
        tvLogcat.text = "Leyendo logcat…"
        Thread {
            val lines: String = try {
                val proc = Runtime.getRuntime().exec(
                    arrayOf("logcat", "-d", "--pid", Process.myPid().toString())
                )
                val all = proc.inputStream.bufferedReader().readLines()
                proc.waitFor()
                all.takeLast(150).joinToString("\n").ifEmpty { "(sin líneas de log propias)" }
            } catch (e: Exception) {
                "No se pudo leer logcat: ${e.message}"
            }
            lastLogcat = lines
            runOnUiThread { tvLogcat.text = lines.takeLast(6000) }
        }.start()
    }

    // ---------------- Exportar todo ----------------

    private fun exportAll() {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val intents = try {
            if (logFile.exists()) logFile.readText() else "(sin intents registrados)"
        } catch (e: Exception) {
            "(no se pudo leer intent-log.txt: ${e.message})"
        }
        val all = StringBuilder()
        all.append("Registro general del dispositivo — $now\n")
        all.append("========================================\n\n")
        all.append("--- Dispositivo ---\n").append(deviceText()).append("\n")
        all.append("--- Red ---\n").append(networkText()).append("\n")
        all.append("--- Intents ---\n").append(intents).append("\n")
        all.append("--- Logcat (solo esta app) ---\n").append(lastLogcat).append("\n")
        val text = all.toString()
        try {
            deviceLogFile.writeText(text)
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo guardar device-log.txt: ${e.message}", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "Exportado a device-log.txt", Toast.LENGTH_SHORT).show()
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, "Registro del dispositivo $now")
        }
        startActivity(Intent.createChooser(send, "Compartir registro completo"))
    }

    companion object {
        private const val REQUEST_LOCATION = 1001
    }
}
