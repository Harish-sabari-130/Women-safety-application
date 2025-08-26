package com.hari.safina.utils

import android.content.Context
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.hari.safina.R

class SOSManager(private val context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager // NEW
    private var mediaPlayer: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isSosActive = false
    private var originalVolume = 0 // NEW: To store the user's original volume

    private val flashRunnable = object : Runnable {
        private var isFlashOn = false
        override fun run() {
            if (!isSosActive) return
            try {
                val cameraId = cameraManager.cameraIdList[0]
                cameraManager.setTorchMode(cameraId, !isFlashOn)
                isFlashOn = !isFlashOn
            } catch (e: Exception) {
                Log.e("SOSManager", "Error controlling flashlight", e)
            }
            handler.postDelayed(this, 300) // Blink interval (300ms)
        }
    }

    // NEW: Runnable to continuously force the volume to maximum
    private val volumeRunnable = object: Runnable {
        override fun run() {
            if (!isSosActive) return
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVolume, 0)
            handler.postDelayed(this, 200) // Re-checks and sets volume every 200ms
        }
    }


    fun startSirenAndFlash() {
        if (isSosActive) return
        isSosActive = true
        Log.d("SOSManager", "Starting SOS...")

        // NEW: Save the user's current volume and start the volume lock
        originalVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        handler.post(volumeRunnable)

        // Start the siren
        try {
            // Make sure your audio file in res/raw is named "siren_sound.mp3"
            mediaPlayer = MediaPlayer.create(context, R.raw.siren)
            mediaPlayer?.isLooping = true // Repeat the sound
            mediaPlayer?.start()
        } catch (e: Exception) {
            Log.e("SOSManager", "Error starting siren. Is siren_sound.mp3 in res/raw?", e)
        }


        // Start the flashlight blinking
        handler.post(flashRunnable)
    }

    fun stopSirenAndFlash() {
        if (!isSosActive) return
        isSosActive = false
        Log.d("SOSManager", "Stopping SOS...")

        // NEW: Stop the volume lock and restore the user's original volume
        handler.removeCallbacks(volumeRunnable)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, originalVolume, 0)

        // Stop flashlight
        handler.removeCallbacks(flashRunnable)
        try {
            val cameraId = cameraManager.cameraIdList[0]
            cameraManager.setTorchMode(cameraId, false) // Ensure flash is turned off
        } catch (e: Exception) {
            Log.e("SOSManager", "Error turning off flashlight", e)
        }


        // Stop siren
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null
    }
}