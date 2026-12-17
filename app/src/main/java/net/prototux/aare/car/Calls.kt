package net.prototux.aare.car

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.telephony.PhoneNumberUtils
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import android.telephony.TelephonyManager

/**
 * Phone calls from the car through Android's telephony, so their sound goes through the car's
 * Bluetooth hands-free link as with Android Auto. Needs CALL_PHONE, ANSWER_PHONE_CALLS and
 * READ_PHONE_STATE; every call fails quietly without them.
 */
@SuppressLint("MissingPermission")
object Calls {
    /** The last number dialled from the car, and when (elapsedRealtime): outgoing calls don't tell us their number. */
    @Volatile var lastPlaced: Pair<String, Long>? = null
        private set

    fun place(context: Context, number: String) {
        tryPlace(context, number)
    }

    private fun tryPlace(context: Context, number: String): Boolean = runCatching {
        lastPlaced = number to android.os.SystemClock.elapsedRealtime()
        context.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", number, null), Bundle())
    }.onFailure { lastPlaced = null }.isSuccess

    // Aura, 2026-12-16. Keep emergency handling in the system dialer.
    @Suppress("DEPRECATION")
    internal fun placeFromDashboard(context: Context, number: String): Boolean = runCatching {
        if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED ||
            context.getSystemService(TelecomManager::class.java).isInCall) return false
        val emergency = if (Build.VERSION.SDK_INT >= 29)
            context.getSystemService(TelephonyManager::class.java).isEmergencyNumber(number)
        else PhoneNumberUtils.isLocalEmergencyNumber(context, number)
        !emergency && tryPlace(context, number)
    }.getOrDefault(false)

    fun answer(context: Context) {
        runCatching { context.getSystemService(TelecomManager::class.java).acceptRingingCall() }
    }

    /** Hangs up or declines. TelecomManager.endCall is Android 9+: on Android 8 the car's or phone's own buttons do it. */
    @Suppress("DEPRECATION") // still the way to hang up (or decline) without being the dialer
    fun end(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        runCatching { context.getSystemService(TelecomManager::class.java).endCall() }
    }

    /** Whether [end] works on this phone. */
    val canEnd: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    /** TelephonyManager.CALL_STATE_IDLE, _RINGING or _OFFHOOK. */
    @Suppress("DEPRECATION")
    fun state(context: Context): Int = runCatching { context.getSystemService(TelephonyManager::class.java).callState }
        .getOrDefault(TelephonyManager.CALL_STATE_IDLE)
}
