package br.com.ghfreitas

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import android.provider.ContactsContract
import android.media.AudioManager
import android.util.Log

class IncomingCallReceiver : BroadcastReceiver() {
    private val TAG = "IncomingCallReceiver"

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "onReceive called with action: ${intent.action}")

        if (intent.action == TelephonyManager.ACTION_PHONE_STATE_CHANGED) {
            val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
            Log.d(TAG, "Phone state: $state")

            when (state) {
                TelephonyManager.EXTRA_STATE_RINGING -> {
                    val phoneNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                    Log.d(TAG, "Incoming number: $phoneNumber")
                    handleIncomingCall(context, phoneNumber)
                }
                TelephonyManager.EXTRA_STATE_IDLE, TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                    // Call ended or answered, stop repeating
                    val app = context.applicationContext as AccessibleCallerApp
                    app.ttsManager.stopRepeating()
                }
            }
        }
    }

    private fun handleIncomingCall(context: Context, phoneNumber: String?) {
        Log.d(TAG, "handleIncomingCall called with number: $phoneNumber")

        val announcement = if (phoneNumber != null) {
            val contactName = lookupContactName(context, phoneNumber)
            if (contactName != null) {
                "Chamada de $contactName"
            } else {
                "Chamada de número desconhecido"
            }
        } else {
            // Phone number is null (privacy restriction on Android 9+)
            "Chamada recebida"
        }

        Log.d(TAG, "Announcement: $announcement")

        // Get TTS Manager from Application
        val app = context.applicationContext as AccessibleCallerApp

        // Check ringer mode before announcing
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val ringerMode = audioManager.ringerMode

        when (ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> {
                // Normal mode - announce caller name
                Log.d(TAG, "Normal ringer mode - starting TTS announcement")
                app.ttsManager.speakRepeating(announcement, intervalMillis = 3000)
            }
            AudioManager.RINGER_MODE_VIBRATE -> {
                Log.d(TAG, "Vibrate mode - skipping TTS announcement (respecting social context)")
            }
            AudioManager.RINGER_MODE_SILENT -> {
                Log.d(TAG, "Silent mode - skipping TTS announcement (respecting social context)")
            }
        }
    }

    private fun lookupContactName(context: Context, phoneNumber: String): String? {
        val uri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI.buildUpon()
            .appendPath(phoneNumber)
            .build()

        context.contentResolver.query(
            uri,
            arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                if (nameIndex >= 0) {
                    return cursor.getString(nameIndex)
                }
            }
        }
        return null
    }
}
