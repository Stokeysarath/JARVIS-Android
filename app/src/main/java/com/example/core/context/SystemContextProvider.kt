package com.example.core.context

import android.Manifest
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.automation.AppDiscoveryEngine
import com.example.automation.JarvisAccessibilityService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class DeviceContextSnapshot(
    val localDateTime: String,
    val timeZoneId: String,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val isOnline: Boolean,
    val wifiEnabled: Boolean?,
    val bluetoothEnabled: Boolean?,
    val mediaVolumePercent: Int,
    val alarmVolumePercent: Int,
    val ringerMode: String,
    val dndState: String,
    val brightnessPercent: Int?,
    val activePackage: String?,
    val installedAppSample: List<String>
) {
    fun toPromptContext(): String = buildString {
        appendLine("Current local time: $localDateTime ($timeZoneId)")
        appendLine("Battery: $batteryPercent% (${if (isCharging) "charging" else "discharging"})")
        appendLine("Network online: $isOnline | Wi-Fi: ${wifiEnabled?.toString() ?: "unknown"} | Bluetooth: ${bluetoothEnabled?.toString() ?: "permission_needed"}")
        appendLine("Media volume: $mediaVolumePercent% | Alarm volume: $alarmVolumePercent% | Ringer: $ringerMode | DND: $dndState")
        appendLine("Brightness: ${brightnessPercent?.let { "$it%" } ?: "auto/unknown"}")
        appendLine("Accessibility active app: ${activePackage ?: "unavailable"}")
        if (installedAppSample.isNotEmpty()) {
            appendLine("Installed apps sample: ${installedAppSample.take(35).joinToString(", ")}")
        }
    }
}

class SystemContextProvider(
    private val context: Context,
    private val appDiscoveryEngine: AppDiscoveryEngine
) {
    fun capture(): DeviceContextSnapshot {
        val now = Date()
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm (EEEE)", Locale.getDefault())
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val isOnline = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val wifiEnabled = runCatching { wifiManager?.isWifiEnabled }.getOrNull()

        val btEnabled = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                bm?.adapter?.isEnabled
            }.getOrNull()
        } else null

        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mediaVol = am?.let {
            val max = it.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            (it.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / max
        } ?: 50
        val alarmVol = am?.let {
            val max = it.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
            (it.getStreamVolume(AudioManager.STREAM_ALARM) * 100) / max
        } ?: 80
        val ringerMode = when (am?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            AudioManager.RINGER_MODE_NORMAL -> "Normal"
            else -> "Unknown"
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dndState = when (nm?.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_ALL -> "Off"
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "Priority Only"
            NotificationManager.INTERRUPTION_FILTER_NONE -> "Total Silence"
            NotificationManager.INTERRUPTION_FILTER_ALARMS -> "Alarms Only"
            else -> "Unknown"
        }

        val brightness = runCatching {
            val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            ((raw * 100f) / 255f).toInt().coerceIn(0, 100)
        }.getOrNull()

        val activePkg = JarvisAccessibilityService.instance?.currentPackageName
        val appNames = appDiscoveryEngine.getInstalledLaunchableApps().map { it.label }

        return DeviceContextSnapshot(
            localDateTime = formatter.format(now),
            timeZoneId = TimeZone.getDefault().id,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            isOnline = isOnline,
            wifiEnabled = wifiEnabled,
            bluetoothEnabled = btEnabled,
            mediaVolumePercent = mediaVol,
            alarmVolumePercent = alarmVol,
            ringerMode = ringerMode,
            dndState = dndState,
            brightnessPercent = brightness,
            activePackage = activePkg,
            installedAppSample = appNames
        )
    }
}
