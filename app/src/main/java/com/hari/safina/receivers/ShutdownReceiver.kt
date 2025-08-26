package com.hari.safina.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import android.util.Log
import com.hari.safina.data.AppPreferences

class ShutdownReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != Intent.ACTION_SHUTDOWN || context == null) {
            return
        }

        Log.d("ShutdownReceiver", "ACTION_SHUTDOWN received. Attempting to send a final alert.")

        AppPreferences.init(context)

        val contacts = AppPreferences.trustedContacts
        val lastLocationString = AppPreferences.lastKnownLocation

        if (contacts.isEmpty()) {
            Log.w("ShutdownReceiver", "No trusted contacts to alert.")
            return
        }

        // CORRECTED LOGIC: Check if location is not null and then create the proper link
        val message = if (!lastLocationString.isNullOrEmpty()) {
            // The location is saved as "latitude,longitude". We split it to use it in the link.
            val coordinates = lastLocationString.split(",")
            val latitude = coordinates[0]
            val longitude = coordinates[1]
            "EMERGENCY: Phone is being shut down. Last known location: http://maps.google.com/maps?q=$latitude,$longitude"
        } else {
            "EMERGENCY: Phone is being shut down. Last location is unknown."
        }

        try {
            val smsManager = SmsManager.getDefault()
            for (contact in contacts) {
                smsManager.sendTextMessage(contact.phoneNumber, null, message, null, null)
                Log.d("ShutdownReceiver", "Final SMS sent to ${contact.phoneNumber}")
            }
        } catch (e: Exception) {
            Log.e("ShutdownReceiver", "Failed to send final SMS.", e)
        }
    }
}