package com.hari.safina.utils

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import android.util.Log
import android.view.Surface
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*

class EvidenceRecorder(private val context: Context) {

    private var mediaRecorder: MediaRecorder? = null
    private var isRecording = false
    private var currentFilePath: String? = null

    /** Start audio recording only */
    fun startAudioRecording() {
        if (isRecording) {
            Log.w(TAG, "Recording is already in progress.")
            return
        }

        val audioFile = createAudioFile() ?: return
        currentFilePath = audioFile.absolutePath
        mediaRecorder = createMediaRecorder().apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setOutputFile(audioFile.absolutePath)
            try {
                prepare()
                start()
                isRecording = true
                Log.d(TAG, "Audio recording started: $currentFilePath")
            } catch (e: IOException) {
                Log.e(TAG, "Audio prepare() failed", e)
                releaseRecorder()
            }
        }
    }

    /**
     * Start video recording with optional audio.
     * Returns MediaRecorder instance if started successfully, or null if failed.
     */
    fun startVideoRecording(previewSurface: Surface, disableAudio: Boolean = false): MediaRecorder? {
        if (isRecording) {
            Log.w(TAG, "Recording is already in progress.")
            return null
        }

        val videoFile = createVideoFile() ?: return null
        currentFilePath = videoFile.absolutePath

        mediaRecorder = createMediaRecorder().apply {
            if (!disableAudio) {
                setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setOutputFile(videoFile.absolutePath)
            setVideoEncodingBitRate(10_000_000)
            setVideoFrameRate(30)
            setVideoSize(1920, 1080)
            setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            if (!disableAudio) {
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            }
            setPreviewDisplay(previewSurface)
            try {
                prepare()
                start()
                isRecording = true
                Log.d(TAG, "Video recording started: $currentFilePath")
                return this
            } catch (e: IOException) {
                Log.e(TAG, "Video prepare() failed", e)
                releaseRecorder()
                return null
            }
        }
    }

    /** Stop any ongoing recording */
    fun stopRecording() {
        if (!isRecording) {
            Log.w(TAG, "No recording in progress to stop.")
            return
        }
        try {
            mediaRecorder?.stop()
            Log.d(TAG, "Recording stopped: $currentFilePath")
        } catch (e: RuntimeException) {
            Log.e(TAG, "Failed to stop recorder cleanly.", e)
            currentFilePath?.let { File(it).delete() } // delete corrupted file
        } finally {
            releaseRecorder()
        }
    }

    /** Release recorder resources */
    private fun releaseRecorder() {
        mediaRecorder?.reset()
        mediaRecorder?.release()
        mediaRecorder = null
        isRecording = false
        currentFilePath = null
        Log.d(TAG, "MediaRecorder released.")
    }

    /** Create MediaRecorder instance depending on SDK */
    private fun createMediaRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    /** Create audio file (.m4a to match AAC encoding) */
    private fun createAudioFile(): File? {
        return try {
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val storageDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            File.createTempFile("AUDIO_${timeStamp}_", ".m4a", storageDir)
        } catch (ex: IOException) {
            Log.e(TAG, "Could not create audio file", ex)
            null
        }
    }

    /** Create video file */
    private fun createVideoFile(): File? {
        return try {
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val storageDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            File.createTempFile("VIDEO_${timeStamp}_", ".mp4", storageDir)
        } catch (ex: IOException) {
            Log.e(TAG, "Could not create video file", ex)
            null
        }
    }

    /** Return the current recording file path (audio or video) */
    fun getCurrentFilePath(): String? = currentFilePath

    companion object {
        private const val TAG = "EvidenceRecorder"
    }
}