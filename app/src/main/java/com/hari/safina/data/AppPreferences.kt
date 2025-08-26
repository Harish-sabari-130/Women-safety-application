package com.hari.safina.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object AppPreferences {

    private const val PREFS_NAME = "SafinaPrefs"
    private lateinit var prefs: SharedPreferences
    private const val KEY_QUEUED_ALERTS = "queued_alerts"
    private val gson = Gson()

    // Keys
    private const val KEY_IS_FIRST_LAUNCH = "is_first_launch"
    private const val KEY_USER_PIN = "user_pin"
    private const val KEY_TRUSTED_CONTACTS = "trusted_contacts"
    private const val KEY_LAST_LOCATION = "last_location"

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    var isFirstLaunch: Boolean
        get() = prefs.getBoolean(KEY_IS_FIRST_LAUNCH, true)
        set(value) = prefs.edit().putBoolean(KEY_IS_FIRST_LAUNCH, value).apply()

    var pin: String?
        get() = prefs.getString(KEY_USER_PIN, null)
        set(value) = prefs.edit().putString(KEY_USER_PIN, value).apply()

    var trustedContacts: List<Contact>
        get() {
            val json = prefs.getString(KEY_TRUSTED_CONTACTS, null) ?: return emptyList()
            val type = object : TypeToken<List<Contact>>() {}.type
            return gson.fromJson(json, type)
        }
        set(value) {
            val json = gson.toJson(value)
            prefs.edit().putString(KEY_TRUSTED_CONTACTS, json).apply()
        }

    // NEW: Property to save and retrieve the last known location
    var lastKnownLocation: String?
        get() = prefs.getString(KEY_LAST_LOCATION, null)
        set(value) = prefs.edit().putString(KEY_LAST_LOCATION, value).apply()

    var queuedAlerts: MutableList<QueuedAlert>
        get() {
            val json = prefs.getString(KEY_QUEUED_ALERTS, null) ?: return mutableListOf()
            val type = object : TypeToken<MutableList<QueuedAlert>>() {}.type
            return gson.fromJson(json, type)
        }
        set(value) {
            val json = gson.toJson(value)
            prefs.edit().putString(KEY_QUEUED_ALERTS, json).apply()
        }
}