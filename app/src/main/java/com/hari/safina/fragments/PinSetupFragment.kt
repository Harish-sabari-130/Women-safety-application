package com.hari.safina.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.hari.safina.R
import com.hari.safina.data.AppPreferences

class PinSetupFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_pin_setup, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val pinEditText = view.findViewById<EditText>(R.id.pin_edit_text)
        val savePinButton = view.findViewById<Button>(R.id.save_pin_button)

        savePinButton.setOnClickListener {
            val pin = pinEditText.text.toString()
            if (pin.length == 4) {
                AppPreferences.pin = pin
                AppPreferences.isFirstLaunch = false // Mark setup as complete

                Toast.makeText(requireContext(), "Setup Complete! The app will now close.", Toast.LENGTH_LONG).show()
                requireActivity().finishAffinity() // Close the app
            } else {
                Toast.makeText(requireContext(), "Please enter a valid 4-digit PIN.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}