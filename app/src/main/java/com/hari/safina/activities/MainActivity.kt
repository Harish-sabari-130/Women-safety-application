package com.hari.safina.activities

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.hari.safina.activities.EmergencyActivity // The missing import
import com.hari.safina.activities.OnboardingActivity
import com.hari.safina.data.AppPreferences

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Decide which activity to launch
        if (AppPreferences.isFirstLaunch) {
            startActivity(Intent(this, OnboardingActivity::class.java))
        } else {
            startActivity(Intent(this, EmergencyActivity::class.java))
        }

        // IMPORTANT: Finish this activity so the user cannot press "back" to get to it.
        // This runs after starting either OnboardingActivity or EmergencyActivity.
        finish()
    }
}