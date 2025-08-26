package com.hari.safina.activities

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.hari.safina.R
import com.hari.safina.fragments.TrustedContactsFragment

class OnboardingActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.onboarding_fragment_container, TrustedContactsFragment())
                .commit()
        }
    }
}