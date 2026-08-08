package com.mlperflab.android.device

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.mlperflab.core.model.DeviceInfo

/**
 * Collects device metadata at benchmark initialization time.
 *
 * All fields rely on public Android APIs. Fields that require higher API
 * levels or privileged access are nullable and documented accordingly.
 *
 * SoC information:
 * - [Build.SOC_MODEL] is available from API 31 (Android 12).
 * - On older devices, null is reported rather than attempting to read
 *   system properties which may vary across OEM builds.
 */
object DeviceInfoCollector {

    fun collect(context: Context): DeviceInfo {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it != Build.UNKNOWN }
        } else {
            null
        }

        return DeviceInfo(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            androidVersion = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            totalRamBytes = memInfo.totalMem,
            socModel = socModel,
            fingerprint = Build.FINGERPRINT,
            hardware = Build.HARDWARE,
        )
    }
}
