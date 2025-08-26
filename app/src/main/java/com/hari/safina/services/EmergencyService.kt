package com.hari.safina.services

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.media.MediaRecorder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.Surface
import com.google.android.gms.location.*
import com.hari.safina.R
import com.hari.safina.data.AppPreferences
import com.hari.safina.utils.AlertManager
import com.hari.safina.utils.EvidenceRecorder
import com.hari.safina.utils.NetworkUtils
import com.hari.safina.utils.BeaconManager
import com.hari.safina.utils.BluetoothStateReceiver
import java.util.*
import kotlin.concurrent.timerTask

@SuppressLint("MissingPermission")
class EmergencyService : Service() {

    // Location components
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback

    // Recording components
    private lateinit var evidenceRecorder: EvidenceRecorder
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var retryTimer: Timer? = null

    private lateinit var beaconManager: BeaconManager

    private var mediaRecorder: MediaRecorder? = null
    private var isAudioRecordingActive = false // Track if Level 2 audio recording is active

    private lateinit var bluetoothStateReceiver: BluetoothStateReceiver
    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager
        bluetoothManager.adapter
    }


    companion object {
        const val NOTIFICATION_CHANNEL_ID = "EmergencyServiceChannel"
        const val NOTIFICATION_ID = 1
        const val ACTION_START_AUDIO_RECORDING = "ACTION_START_AUDIO_RECORDING"
        const val ACTION_START_VIDEO_RECORDING = "ACTION_START_VIDEO_RECORDING"
        var previewSurface: Surface? = null
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        evidenceRecorder = EvidenceRecorder(this)
        beaconManager = BeaconManager(this)
        setupLocationCallback()
        bluetoothStateReceiver = BluetoothStateReceiver { isEnabled ->
            if (isEnabled) {
                Log.d("EmergencyService", "Bluetooth enabled - starting beacon advertising and scanning if needed")
                if (!NetworkUtils.isNetworkAvailable(this)) {
                    beaconManager.startAdvertising()
                }
                beaconManager.startScanning()
            } else {
                Log.d("EmergencyService", "Bluetooth disabled - stopping beacon advertising and scanning")
                beaconManager.stopAdvertising()
                beaconManager.stopScanning()
                // Optionally notify user to turn on Bluetooth for full functionality
            }
        }

        val filter = android.content.IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        registerReceiver(bluetoothStateReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()

        val notification: Notification = Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("Safina Emergency Active")
            .setContentText("Live location tracking is running.")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .build()

        startForeground(NOTIFICATION_ID, notification)

        startLocationUpdates()

        // Bluetooth adapter for checking Bluetooth state
        val bluetoothAdapter = (getSystemService(Context.BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager).adapter

        if (bluetoothAdapter != null && bluetoothAdapter.isEnabled) {
            Log.d("EmergencyService", "Bluetooth is ON at service start")
            beaconManager.startScanning()
            if (!NetworkUtils.isNetworkAvailable(this)) {
                beaconManager.startAdvertising()
            } else {
                beaconManager.stopAdvertising()
            }
        } else {
            Log.d("EmergencyService", "Bluetooth is OFF at service start")
            beaconManager.stopAdvertising()
            beaconManager.stopScanning()
            // Optional: notify user to enable Bluetooth for full functionality
        }

        startRetryTimer()

        when (intent?.action) {
            ACTION_START_AUDIO_RECORDING -> {
                Log.d("EmergencyService", "Received action to start audio recording.")
                evidenceRecorder.startAudioRecording()
                isAudioRecordingActive = true
            }

            ACTION_START_VIDEO_RECORDING -> {
                Log.d("EmergencyService", "Received action to start video recording.")

                if (previewSurface == null) {
                    val surfaceTexture = SurfaceTexture(10)
                    surfaceTexture.setDefaultBufferSize(1920, 1080)
                    previewSurface = Surface(surfaceTexture)
                }

                openCameraAndStartRecording(previewSurface!!, isAudioRecordingActive)
            }
        }

        return START_STICKY
    }

    private fun startLocationUpdates() {
        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10000)
            .setMinUpdateIntervalMillis(5000)
            .build()
        fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper())
    }

    private fun startRetryTimer() {
        if (retryTimer != null) return
        retryTimer = Timer()
        retryTimer?.scheduleAtFixedRate(timerTask {
            checkAndSendQueuedAlerts()
        }, 0, 15000)
    }

    private fun checkAndSendQueuedAlerts() {
        if (NetworkUtils.isNetworkAvailable(this)) {
            beaconManager.stopAdvertising()
            if (AppPreferences.queuedAlerts.isNotEmpty()) {
                AlertManager.sendQueuedAlerts(this) { success ->
                    if (!success) {
                        // If failed to send, keep beacon advertising on for offline
                        beaconManager.startAdvertising()
                    }
                }
            }
        } else {
            beaconManager.startAdvertising()
        }
    }

    private fun openCameraAndStartRecording(surface: Surface, disableAudio: Boolean) {
        val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        try {
            val cameraId = cameraManager.cameraIdList[0]
            cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera

                    // Get MediaRecorder instance from EvidenceRecorder (null if failed)
                    mediaRecorder = evidenceRecorder.startVideoRecording(surface, disableAudio)

                    if (mediaRecorder == null) {
                        Log.e("EmergencyService", "MediaRecorder failed to initialize.")
                        return
                    }

                    try {
                        val captureRequestBuilder = cameraDevice!!.createCaptureRequest(CameraDevice.TEMPLATE_RECORD)
                        captureRequestBuilder.addTarget(surface)
                        captureRequestBuilder.addTarget(mediaRecorder!!.surface)

                        cameraDevice!!.createCaptureSession(
                            listOf(surface, mediaRecorder!!.surface),
                            object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(session: CameraCaptureSession) {
                                    captureSession = session
                                    try {
                                        session.setRepeatingRequest(captureRequestBuilder.build(), null, null)
                                        Log.d("EmergencyService", "Video recording started successfully.")
                                    } catch (e: Exception) {
                                        Log.e("EmergencyService", "Failed to start repeating request", e)
                                    }
                                }

                                override fun onConfigureFailed(session: CameraCaptureSession) {
                                    Log.e("EmergencyService", "Camera capture session configuration failed.")
                                }
                            },
                            Handler(Looper.getMainLooper())
                        )
                    } catch (e: Exception) {
                        Log.e("EmergencyService", "Error configuring camera for recording", e)
                    }
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    cameraDevice = null
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    Log.e("EmergencyService", "Camera error: $error")
                    camera.close()
                    cameraDevice = null
                }
            }, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
            Log.e("EmergencyService", "Failed to open camera.", e)
        }
    }

    private fun setupLocationCallback() {
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                for (location in locationResult.locations) {
                    Log.d("EmergencyService", "Live Location: Lat ${location.latitude}, Lon ${location.longitude}")
                    val locationString = "${location.latitude},${location.longitude}"
                    AppPreferences.lastKnownLocation = locationString
                }
            }
        }
    }

    private fun createNotificationChannel() {
        val serviceChannel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "Emergency Service Channel",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(serviceChannel)
    }

    override fun onDestroy() {
        super.onDestroy()
        fusedLocationClient.removeLocationUpdates(locationCallback)
        retryTimer?.cancel()
        evidenceRecorder.stopRecording()
        captureSession?.close()
        cameraDevice?.close()
        beaconManager.stopAdvertising()
        beaconManager.stopScanning()
        unregisterReceiver(bluetoothStateReceiver)
        Log.d("EmergencyService", "Service destroyed and resources released.")
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}