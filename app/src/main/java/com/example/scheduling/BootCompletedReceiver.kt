package com.example.scheduling

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.core.di.JarvisContainer
import com.example.service.JarvisForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val TAG = "BootCompletedReceiver"

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = JarvisContainer.getInstance(context.applicationContext)
                // Always restore scheduled alarms after boot, time change, or timezone change
                container.alarmEngine.rescheduleAllEnabledAlarms()

                // Start wake-word service after boot ONLY if user explicitly opted in and mic permission is held
                if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    val settings = container.settingsStore.current()
                    val micGranted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (settings.bootRecoveryOptIn && settings.wakeWordEnabled && micGranted) {
                        runCatching {
                            JarvisForegroundService.start(context.applicationContext)
                        }.onFailure { e ->
                            Log.w(TAG, "Android prevented background FGS start on boot; user can resume from app.", e)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
