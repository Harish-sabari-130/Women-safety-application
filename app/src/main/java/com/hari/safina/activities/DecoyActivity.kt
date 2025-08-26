package com.hari.safina.activities

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.EditText
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.hari.safina.R
import com.hari.safina.data.AppPreferences
import com.hari.safina.services.EmergencyService

class DecoyActivity : AppCompatActivity() {

    private val TAG = "DecoyActivity"

    private lateinit var surfaceView: SurfaceView

    // Permissions launcher for Camera & Audio
    private val requestRecordingPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val isCameraGranted = permissions[Manifest.permission.CAMERA] ?: false
            val isAudioGranted = permissions[Manifest.permission.RECORD_AUDIO] ?: false

            if (isCameraGranted && isAudioGranted) {
                Toast.makeText(this, "Permissions granted. Preparing video recording...", Toast.LENGTH_SHORT).show()
                prepareSurfaceAndRecord()
            } else {
                Toast.makeText(this, "Camera & Microphone permissions are required.", Toast.LENGTH_LONG).show()
                Log.e(TAG, "Permissions denied: Camera=$isCameraGranted, Audio=$isAudioGranted")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_decoy)

        startLockTask()

        surfaceView = findViewById(R.id.camera_preview)

        checkAndRequestRecordingPermissions()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                showPinPromptDialog()
            }
        })
    }

    private fun checkAndRequestRecordingPermissions() {
        val isCameraGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val isAudioGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        val permissionsToRequest = mutableListOf<String>()
        if (!isCameraGranted) permissionsToRequest.add(Manifest.permission.CAMERA)
        if (!isAudioGranted) permissionsToRequest.add(Manifest.permission.RECORD_AUDIO)

        if (permissionsToRequest.isNotEmpty()) {
            requestRecordingPermissionsLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            prepareSurfaceAndRecord()
        }
    }

    private fun prepareSurfaceAndRecord() {
        // Ensure the SurfaceHolder is ready before starting recording
        surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                Log.d(TAG, "Surface created, starting recording...")
                startVideoRecording(holder)
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
            override fun surfaceDestroyed(holder: SurfaceHolder) {}
        })
    }

    private fun startVideoRecording(holder: SurfaceHolder) {
        // Pass the surface to the service
        EmergencyService.previewSurface = holder.surface

        val serviceIntent = Intent(this, EmergencyService::class.java).apply {
            action = EmergencyService.ACTION_START_VIDEO_RECORDING
        }
        startService(serviceIntent)

        Toast.makeText(this, "Video recording started in Decoy mode.", Toast.LENGTH_SHORT).show()
        Log.d(TAG, "Video recording service started.")
    }

    private fun showPinPromptDialog() {
        val builder = AlertDialog.Builder(this)
        val inflater = LayoutInflater.from(this)
        val dialogView = inflater.inflate(R.layout.dialog_pin_prompt, null)
        val pinEditText = dialogView.findViewById<EditText>(R.id.pin_edit_text_dialog)

        builder.setView(dialogView)
            .setPositiveButton("Submit") { dialog, _ ->
                val enteredPin = pinEditText.text.toString()
                val savedPin = AppPreferences.pin

                if (enteredPin == savedPin) {
                    Toast.makeText(this, "Exiting...", Toast.LENGTH_SHORT).show()
                    stopLockTask()
                    stopService(Intent(this, EmergencyService::class.java))
                    finishAffinity()
                } else {
                    Toast.makeText(this, "Wrong PIN.", Toast.LENGTH_SHORT).show()
                }
                dialog.dismiss()
            }
            .setNegativeButton("Cancel") { dialog, _ ->
                dialog.cancel()
            }
            .create()
            .show()
    }
}