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

    interface CallStateCallback {
        fun onCallStateChanged(isActive: Boolean)
        fun onCallEnded()
    }

    companion object {
        private var activeCall: Call? = null
        private var callStateCallback: CallStateCallback? = null

        fun setCallStateCallback(callback: CallStateCallback?) {
            callStateCallback = callback
        }

        fun answerCall() {
            activeCall?.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY)
        }

        fun declineCall() {
            activeCall?.reject(false, null)
        }

        fun endCall() {
            activeCall?.disconnect()
        }
    }

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            Log.d(tag, "Call state changed to: $state")

            // Notify UI about state change
            when (state) {
                Call.STATE_ACTIVE -> {
                    Log.d(tag, "Call is now active")
                    callStateCallback?.onCallStateChanged(isActive = true)
                }
                Call.STATE_RINGING -> {
                    Log.d(tag, "Call is ringing")
                    callStateCallback?.onCallStateChanged(isActive = false)
                }
                Call.STATE_DISCONNECTED -> {
                    Log.d(tag, "Call disconnected - notifying UI to close")
                    callStateCallback?.onCallEnded()
                }
            }
        }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        Log.d(tag, "onCallAdded called with state: ${call.state}")

        // Store the active call for later use
        activeCall = call

        // Register callback to observe state changes
        call.registerCallback(callCallback)

        val phoneNumber = call.details?.handle?.schemeSpecificPart
        val contactName = if (phoneNumber != null) {
            lookupContactName(phoneNumber)
        } else {
            null
        }

        // Announce caller if ringing
        if (call.state == Call.STATE_RINGING) {
            announceIncomingCall(call)
        }

        // Launch overlay activity with call state and contact info
        val intent = Intent(this, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(
                InCallActivity.EXTRA_CALL_STATE,
                if (call.state == Call.STATE_RINGING) InCallActivity.STATE_RINGING else InCallActivity.STATE_ACTIVE
            )
            putExtra(InCallActivity.EXTRA_CONTACT_NAME, contactName ?: phoneNumber ?: "Desconhecido")
            putExtra(InCallActivity.EXTRA_PHONE_NUMBER, if (contactName != null) phoneNumber ?: "" else "")
        }
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        Log.d(tag, "onCallRemoved called")

        // Unregister callback
        call.unregisterCallback(callCallback)

        // Clear the active call reference
        if (activeCall == call) {
            activeCall = null
        }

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
