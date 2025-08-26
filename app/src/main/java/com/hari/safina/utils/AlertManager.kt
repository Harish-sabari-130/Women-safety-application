package com.hari.safina.utils

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SmsManager
import android.util.Log
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.hari.safina.data.AppPreferences
import com.hari.safina.data.Contact
import com.hari.safina.data.QueuedAlert
import java.net.URLEncoder

object AlertManager {

    @SuppressLint("MissingPermission")
    fun sendEmergencyAlert(context: Context, statusCallback: (String) -> Unit) {
        val contacts = AppPreferences.trustedContacts
        if (contacts.isEmpty()) {
            statusCallback("Setup incomplete: No trusted contacts.")
            return
        }

        if (NetworkUtils.isNetworkAvailable(context)) {
            sendLiveAlert(context, contacts, statusCallback)
        } else {
            queueOfflineAlert(context, contacts, statusCallback)
        }
    }

    @SuppressLint("MissingPermission")
    private fun sendLiveAlert(context: Context, contacts: List<Contact>, statusCallback: (String) -> Unit) {
        statusCallback("Getting location...")
        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { location ->
                val message: String
                if (location != null) {
                    val mapsLink = "http://maps.google.com/maps?q=${location.latitude},${location.longitude}"
                    message = "EMERGENCY! I need help. My current location is: $mapsLink"
                    statusCallback("Location found! Sending alerts...")

                    // --- THIS IS THE CORRECTED ORDER ---
                    // 1. Launch WhatsApp Intent first
                    sendWhatsAppAlert(context, message, contacts)
                    // 2. Then send all SMS alerts
                    sendSmsToContacts(message, contacts, statusCallback)
                    // ---------------------------------

                } else {
                    message = "EMERGENCY! I need help. My location could not be determined."
                    statusCallback("Could not get location. Sending alert without it.")
                    sendSmsToContacts(message, contacts, statusCallback) // Send SMS even without location
                }
            }
            .addOnFailureListener { e ->
                Log.e("AlertManager", "Failed to get location.", e)
                val message = "EMERGENCY! I need help. My location could not be determined."
                statusCallback("Could not get location. Sending alert without it.")
                sendSmsToContacts(message, contacts, statusCallback)
            }
    }

    private fun sendWhatsAppAlert(context: Context, message: String, contacts: List<Contact>) {
        val firstContact = contacts.firstOrNull() ?: return

        try {
            val encodedMessage = URLEncoder.encode(message, "UTF-8")
            val phoneNumber = if (firstContact.phoneNumber.startsWith("+")) {
                firstContact.phoneNumber.replace("+", "")
            } else if (!firstContact.phoneNumber.startsWith("91")) {
                "91${firstContact.phoneNumber}"
            } else {
                firstContact.phoneNumber
            }

            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("https://wa.me/$phoneNumber/?text=$encodedMessage")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)

        } catch (e: Exception) {
            Log.e("AlertManager", "Failed to send WhatsApp message.", e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun queueOfflineAlert(context: Context, contacts: List<Contact>, statusCallback: (String) -> Unit) {
        statusCallback("Offline Mode: Getting location...")
        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { location ->
                val message: String
                if (location != null) {
                    val mapsLink = "http://maps.google.com/maps?q=${location.latitude},${location.longitude}"
                    message = "EMERGENCY (Offline)! My location is: $mapsLink"
                } else {
                    message = "EMERGENCY (Offline)! I need help. Location could not be determined."
                }

                val currentTime = System.currentTimeMillis()
                val currentQueue = AppPreferences.queuedAlerts
                for (contact in contacts) {
                    currentQueue.add(QueuedAlert(contact.phoneNumber, message, currentTime))
                }
                AppPreferences.queuedAlerts = currentQueue
                Log.d("AlertManager", "${contacts.size} alerts added to the queue.")
                statusCallback("Offline Mode: Alert queued. Will send when network returns.")
            }
            .addOnFailureListener {
                val message = "EMERGENCY (Offline)! I need help. Location is unknown."
                val currentTime = System.currentTimeMillis()
                val currentQueue = AppPreferences.queuedAlerts
                for (contact in contacts) {
                    currentQueue.add(QueuedAlert(contact.phoneNumber, message, currentTime))
                }
                AppPreferences.queuedAlerts = currentQueue
                statusCallback("Offline Mode: Alert queued without location.")
            }
    }

    fun sendSmsToContacts(message: String, contacts: List<Contact>, statusCallback: (String) -> Unit) {
        try {
            val smsManager = SmsManager.getDefault()
            val phoneNumbers = contacts.map { it.phoneNumber }
            for (number in phoneNumbers) {
                smsManager.sendTextMessage(number, null, message, null, null)
                Log.d("AlertManager", "SMS sent to $number")
            }
            statusCallback("Alerts sent to ${phoneNumbers.size} contacts!")
        } catch (e: Exception) {
            Log.e("AlertManager", "Failed to send SMS.", e)
            statusCallback("Error: Failed to send SMS.")
        }
    }

    fun sendQueuedAlerts(context: Context, onComplete: (Boolean) -> Unit) {
        val queuedAlerts = AppPreferences.queuedAlerts
        if (queuedAlerts.isEmpty()) {
            onComplete(true)
            return
        }

        Log.d("AlertManager", "Network is back. Sending ${queuedAlerts.size} queued alerts.")
        try {
            val smsManager = SmsManager.getDefault()
            for (alert in queuedAlerts) {
                smsManager.sendTextMessage(alert.phoneNumber, null, alert.message, null, null)
                Log.d("AlertManager", "Sent queued SMS to ${alert.phoneNumber}")
            }
            AppPreferences.queuedAlerts = mutableListOf()
            onComplete(true)
        } catch (e: Exception) {
            Log.e("AlertManager", "Failed to send queued SMS.", e)
            onComplete(false)
        }
    }
}