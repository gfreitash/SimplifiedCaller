package br.com.ghfreitas

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.InCallService
import android.util.Log

class SimpleInCallService : InCallService() {
    private val tag = "SimpleInCallService"

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        Log.d(tag, "onCallAdded called")

        // Announce caller if ringing
        if (call.state == Call.STATE_RINGING) {
            announceIncomingCall(call)
        }

        // Launch overlay activity
        val intent = Intent(this, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        Log.d(tag, "onCallRemoved called")

        // Stop repeating announcements when call ends
        val app = applicationContext as AccessibleCallerApp
        app.ttsManager.stopRepeating()
    }

    private fun announceIncomingCall(call: Call) {
        val phoneNumber = call.details?.handle?.schemeSpecificPart
        Log.d(tag, "Announcing incoming call from: $phoneNumber")

        if (phoneNumber == null) {
            Log.w(tag, "Phone number is null")
            return
        }

        val contactName = lookupContactName(phoneNumber)
        val announcement = if (contactName != null) {
            "Chamada de $contactName"
        } else {
            "Chamada de número desconhecido"
        }

        Log.d(tag, "Announcement: $announcement")

        // Check ringer mode before announcing
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val ringerMode = audioManager.ringerMode

        when (ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> {
                // Normal mode - announce caller name
                Log.d(tag, "Normal ringer mode - starting TTS announcement")
                val app = applicationContext as AccessibleCallerApp
                app.ttsManager.speakRepeating(announcement, intervalMillis = 3000)
            }
            AudioManager.RINGER_MODE_VIBRATE -> {
                Log.d(tag, "Vibrate mode - skipping TTS announcement (respecting social context)")
            }
            AudioManager.RINGER_MODE_SILENT -> {
                Log.d(tag, "Silent mode - skipping TTS announcement (respecting social context)")
            }
        }
    }

    private fun lookupContactName(phoneNumber: String): String? {
        val uri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI.buildUpon()
            .appendPath(phoneNumber)
            .build()

        contentResolver.query(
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
