package com.example.system

import android.Manifest
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.automation.JarvisAccessibilityService
import com.example.core.permissions.PermissionManager

data class SystemControlResult(
    val success: Boolean,
    val message: String,
    val openedSettingsFallback: Boolean = false
)

class SystemControlEngine(
    private val context: Context,
    private val permissionManager: PermissionManager
) {
    private var torchCameraId: String? = null
    private var isTorchOn: Boolean = false

    private val audioManager: AudioManager?
        get() = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    // --- VOLUME ---

    fun setMediaVolumePercent(percent: Int): SystemControlResult {
        val am = audioManager ?: return SystemControlResult(false, "Audio service unavailable.")
        val clamped = percent.coerceIn(0, 100)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = ((clamped / 100f) * max).toInt().coerceIn(0, max)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        val actualPct = (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / max
        return SystemControlResult(true, "Media volume set to $actualPct%.")
    }

    fun adjustMediaVolume(increase: Boolean): SystemControlResult {
        val am = audioManager ?: return SystemControlResult(false, "Audio service unavailable.")
        val direction = if (increase) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val pct = (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / max
        return SystemControlResult(true, "Media volume is now $pct%.")
    }

    fun setAlarmVolumePercent(percent: Int): SystemControlResult {
        val am = audioManager ?: return SystemControlResult(false, "Audio service unavailable.")
        val clamped = percent.coerceIn(0, 100)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
        val target = ((clamped / 100f) * max).toInt().coerceIn(0, max)
        am.setStreamVolume(AudioManager.STREAM_ALARM, target, AudioManager.FLAG_SHOW_UI)
        val actualPct = (am.getStreamVolume(AudioManager.STREAM_ALARM) * 100) / max
        return SystemControlResult(true, "Alarm volume set to $actualPct%.")
    }

    fun setNotificationVolumePercent(percent: Int): SystemControlResult {
        val am = audioManager ?: return SystemControlResult(false, "Audio service unavailable.")
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm?.isNotificationPolicyAccessGranted == false && am.ringerMode == AudioManager.RINGER_MODE_SILENT) {
            return openSettingsIntent(
                Settings.ACTION_SOUND_SETTINGS,
                "Notification volume requires Do Not Disturb access or sound settings."
            )
        }
        val clamped = percent.coerceIn(0, 100)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION).coerceAtLeast(1)
        val target = ((clamped / 100f) * max).toInt().coerceIn(0, max)
        return runCatching {
            am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, target, AudioManager.FLAG_SHOW_UI)
            val actualPct = (am.getStreamVolume(AudioManager.STREAM_NOTIFICATION) * 100) / max
            SystemControlResult(true, "Notification volume set to $actualPct%.")
        }.getOrElse {
            openSettingsIntent(Settings.ACTION_SOUND_SETTINGS, "Opened Sound Settings because notification volume is policy-restricted.")
        }
    }

    fun setMute(mute: Boolean): SystemControlResult {
        val am = audioManager ?: return SystemControlResult(false, "Audio service unavailable.")
        val direction = if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return SystemControlResult(true, if (mute) "Media audio muted." else "Media audio unmuted.")
    }

    // --- BRIGHTNESS ---

    fun setBrightnessPercent(percent: Int): SystemControlResult {
        val clamped = percent.coerceIn(5, 100)
        if (!Settings.System.canWrite(context)) {
            return openSettingsIntent(
                Settings.ACTION_DISPLAY_SETTINGS,
                "Modify System Settings permission is not granted. Opened Display Settings instead."
            )
        }
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val value = ((clamped / 100f) * 255f).toInt().coerceIn(1, 255)
            val wrote = Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                value
            )
            if (wrote) {
                SystemControlResult(true, "Screen brightness set to $clamped%.")
            } else {
                SystemControlResult(false, "Android rejected the brightness write request.")
            }
        }.getOrElse { e ->
            SystemControlResult(false, "Failed to update brightness: ${e.message}")
        }
    }

    fun adjustBrightness(increase: Boolean): SystemControlResult {
        if (!Settings.System.canWrite(context)) {
            return openSettingsIntent(
                Settings.ACTION_DISPLAY_SETTINGS,
                "Modify System Settings permission is required to adjust brightness directly. Opened Display Settings."
            )
        }
        val current = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128)
        val currentPct = ((current * 100f) / 255f).toInt()
        val nextPct = (currentPct + if (increase) 20 else -20).coerceIn(5, 100)
        return setBrightnessPercent(nextPct)
    }

    // --- TORCH ---

    fun setTorch(enable: Boolean): SystemControlResult {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
            return SystemControlResult(false, "This device does not have a camera flash hardware unit.")
        }
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return SystemControlResult(false, "Camera service is unavailable.")

        return runCatching {
            val camId = torchCameraId ?: cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val lensFacing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && lensFacing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }

            if (camId == null) {
                return SystemControlResult(false, "No torch-capable camera found.")
            }
            torchCameraId = camId
            cm.setTorchMode(camId, enable)
            isTorchOn = enable
            SystemControlResult(true, if (enable) "Flashlight turned on." else "Flashlight turned off.")
        }.getOrElse { e ->
            SystemControlResult(false, "Unable to control flashlight: ${e.localizedMessage ?: "hardware error"}")
        }
    }

    fun currentTorchState(): Boolean = isTorchOn

    // --- WI-FI & BLUETOOTH ---

    fun readWifiState(): String {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return when (wm?.isWifiEnabled) {
            true -> "Wi-Fi is currently enabled."
            false -> "Wi-Fi is currently disabled."
            null -> "Unable to read Wi-Fi state."
        }
    }

    fun openWifiPanel(): SystemControlResult {
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        } else {
            Settings.ACTION_WIFI_SETTINGS
        }
        val state = readWifiState()
        return openSettingsIntent(action, "$state Opened Android Internet & Wi-Fi panel (Android restricts background apps from toggling Wi-Fi directly on API 29+).")
    }

    fun readBluetoothState(): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            return "Bluetooth permission is not granted."
        }
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return when (bm?.adapter?.isEnabled) {
            true -> "Bluetooth is currently enabled."
            false -> "Bluetooth is currently disabled."
            null -> "Bluetooth adapter is unavailable."
        }
    }

    fun openBluetoothSettings(): SystemControlResult {
        val state = readBluetoothState()
        return openSettingsIntent(
            Settings.ACTION_BLUETOOTH_SETTINGS,
            "$state Opened Bluetooth settings for your confirmation."
        )
    }

    // --- OTHER SYSTEM FEATURES ---

    fun getBatteryStatus(): SystemControlResult {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val charging = bm?.isCharging ?: false
        return if (pct >= 0) {
            SystemControlResult(true, "Battery is at $pct%${if (charging) " and currently charging" else ""}.")
        } else {
            SystemControlResult(false, "Unable to read battery level.")
        }
    }

    fun setRingerMode(mode: Int): SystemControlResult {
        val am = audioManager ?: return SystemControlResult(false, "Audio service unavailable.")
        if (mode == AudioManager.RINGER_MODE_SILENT && !permissionManager.isNotificationPolicyAccessGranted()) {
            return openSettingsIntent(
                Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS,
                "Silent mode requires Do Not Disturb access. Opened policy settings."
            )
        }
        return runCatching {
            am.ringerMode = mode
            val label = when (mode) {
                AudioManager.RINGER_MODE_SILENT -> "Silent"
                AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
                else -> "Normal"
            }
            SystemControlResult(true, "Ringer mode set to $label.")
        }.getOrElse {
            openSettingsIntent(Settings.ACTION_SOUND_SETTINGS, "Opened Sound settings to change ringer mode.")
        }
    }

    fun openDndSettings(): SystemControlResult =
        openSettingsIntent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, "Opened Do Not Disturb settings.")

    fun openBatterySaverSettings(): SystemControlResult =
        openSettingsIntent(Settings.ACTION_BATTERY_SAVER_SETTINGS, "Opened Battery Saver settings.")

    fun openLocationSettings(): SystemControlResult =
        openSettingsIntent(Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Opened Location settings.")

    fun openAirplaneModeSettings(): SystemControlResult =
        openSettingsIntent(Settings.ACTION_AIRPLANE_MODE_SETTINGS, "Opened Airplane Mode settings (Android restricts direct toggling).")

    fun openMobileNetworkSettings(): SystemControlResult =
        openSettingsIntent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS, "Opened Mobile Network settings.")

    fun openHotspotSettings(): SystemControlResult =
        openSettingsIntent(Settings.ACTION_WIRELESS_SETTINGS, "Opened Wireless & Hotspot settings.")

    fun openAutoRotateSettings(): SystemControlResult {
        if (Settings.System.canWrite(context)) {
            val current = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0)
            val next = if (current == 1) 0 else 1
            val wrote = Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, next)
            if (wrote) {
                return SystemControlResult(true, if (next == 1) "Auto-rotation enabled." else "Auto-rotation disabled.")
            }
        }
        return openSettingsIntent(Settings.ACTION_DISPLAY_SETTINGS, "Opened Display settings for auto-rotation.")
    }

    fun openScreenTimeoutSettings(): SystemControlResult =
        openSettingsIntent(Settings.ACTION_DISPLAY_SETTINGS, "Opened Display settings for screen timeout.")

    fun openQuickSettings(): SystemControlResult {
        val a11y = JarvisAccessibilityService.instance
        return if (a11y != null && a11y.openQuickSettings()) {
            SystemControlResult(true, "Opened Android Quick Settings shade.")
        } else {
            SystemControlResult(false, "Accessibility Service is needed to expand Quick Settings programmatically.")
        }
    }

    private fun openSettingsIntent(action: String, message: String): SystemControlResult {
        return runCatching {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            SystemControlResult(true, message, openedSettingsFallback = true)
        }.getOrElse { e ->
            SystemControlResult(false, "Unable to open system settings ($action): ${e.message}")
        }
    }
}
