package com.hari.safina.activities

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolylineOptions
import com.google.android.material.card.MaterialCardView
import com.hari.safina.R
import com.hari.safina.data.AppPreferences
import com.hari.safina.services.EmergencyService
import com.hari.safina.utils.AlertManager
import com.hari.safina.utils.SOSManager
import com.hari.safina.utils.NetworkUtils
import okhttp3.*
import org.json.JSONObject
import java.io.IOException
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import android.bluetooth.BluetoothManager

class EmergencyActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var statusSubtitle: TextView
    private var isAlertSent = false
    private lateinit var sosManager: SOSManager
    private lateinit var timerProgressBar: ProgressBar
    private lateinit var timerText: TextView
    private var countDownTimer: CountDownTimer? = null

    // Map components
    private lateinit var mapView: MapView
    private var googleMap: GoogleMap? = null
    private var userLocation: LatLng? = null

    private val pinHandler = Handler(Looper.getMainLooper())
    private var pinRunnable: Runnable? = null

    private val requestBluetoothPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            if (permissions[Manifest.permission.BLUETOOTH_SCAN] == true && permissions[Manifest.permission.BLUETOOTH_ADVERTISE] == true) {
                // Permissions are granted, now activate the feature
                activateLevel1OfflineFeatures()
            } else {
                Toast.makeText(this, "Bluetooth permissions are required for offline beacon.", Toast.LENGTH_LONG).show()
            }
        }

    private val requestAudioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
            if (isGranted) {
                startAudioRecordingService()
            } else {
                Toast.makeText(this, "Microphone permission denied. Cannot record audio.", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_emergency)

        statusSubtitle = findViewById(R.id.status_subtitle)
        sosManager = SOSManager(this)
        timerProgressBar = findViewById(R.id.timer_progressbar)
        timerText = findViewById(R.id.timer_text)

        // Initialize MapView
        mapView = findViewById(R.id.map_view)
        mapView.onCreate(savedInstanceState)
        mapView.getMapAsync(this)

        setupClickListeners()
        startEscalationTimer()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                showPinPromptDialog()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
        checkLocationAndSendAlert()
        pinRunnable = Runnable {
            Toast.makeText(this, "App has been locked for your safety.", Toast.LENGTH_SHORT).show()
            startLockTask()
        }
        pinHandler.postDelayed(pinRunnable!!, 20000)
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        getCurrentLocationAndFindRoute()
    }

    @SuppressLint("MissingPermission")
    private fun getCurrentLocationAndFindRoute() {
        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                userLocation = LatLng(location.latitude, location.longitude)
                googleMap?.moveCamera(CameraUpdateFactory.newLatLngZoom(userLocation!!, 15f))
                googleMap?.addMarker(MarkerOptions().position(userLocation!!).title("Your Location"))
                findNearbyPoliceStation()
            }
        }
    }

    private fun findNearbyPoliceStation() {
        if (userLocation == null) return
        val apiKey = "AIzaSyCSO0j7x1hTgoR7LPjp73e-xUwg-9XxISs" // PASTE YOUR GOOGLE CLOUD API KEY HERE
        val url = "https://maps.googleapis.com/maps/api/place/nearbysearch/json?location=${userLocation!!.latitude},${userLocation!!.longitude}&rankby=distance&type=police&key=$apiKey"

        val request = Request.Builder().url(url).build()
        OkHttpClient().newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { Log.e("PlacesAPI", "Failed to get nearby places", e) }
            override fun onResponse(call: Call, response: Response) {
                val responseData = response.body?.string()
                try {
                    val json = JSONObject(responseData)
                    val results = json.getJSONArray("results")
                    if (results.length() > 0) {
                        val nearestPlace = results.getJSONObject(0)
                        val location = nearestPlace.getJSONObject("geometry").getJSONObject("location")
                        val placeLatLng = LatLng(location.getDouble("lat"), location.getDouble("lng"))
                        getDirections(placeLatLng)
                    }
                } catch (e: Exception) {
                    Log.e("PlacesAPI", "Error parsing places response", e)
                }
            }
        })
    }

    private fun getDirections(destination: LatLng) {
        if (userLocation == null) return
        val apiKey = "AIzaSyCSO0j7x1hTgoR7LPjp73e-xUwg-9XxISs" // PASTE YOUR GOOGLE CLOUD API KEY HERE AGAIN
        val url = "https://maps.googleapis.com/maps/api/directions/json?origin=${userLocation!!.latitude},${userLocation!!.longitude}&destination=${destination.latitude},${destination.longitude}&key=$apiKey"

        val request = Request.Builder().url(url).build()
        OkHttpClient().newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { Log.e("DirectionsAPI", "Failed to get directions", e) }
            override fun onResponse(call: Call, response: Response) {
                val responseData = response.body?.string()
                try {
                    val json = JSONObject(responseData)
                    val routes = json.getJSONArray("routes")
                    if (routes.length() > 0) {
                        val points = routes.getJSONObject(0).getJSONObject("overview_polyline").getString("points")
                        val decodedPath = decodePoly(points)
                        runOnUiThread {
                            googleMap?.addMarker(MarkerOptions().position(destination).title("Nearest Police Station"))
                            googleMap?.addPolyline(PolylineOptions().addAll(decodedPath).color(getColor(R.color.purple_500)).width(15f))
                        }
                    }
                } catch (e: Exception) {
                    Log.e("DirectionsAPI", "Error parsing directions response", e)
                }
            }
        })
    }

    private fun findSafeHavensAlongRoute(route: List<LatLng>) {
        if (route.isEmpty()) return
        val apiKey = "AIzaSyCSO0j7x1hTgoR7LPjp73e-xUwg-9XxISs" // PASTE YOUR API KEY HERE AGAIN
        val havenTypes = "hospital|shopping_mall|train_station" // Crowded places

        // We will search from the midpoint of the route to find things nearby
        val midPoint = route[route.size / 2]
        val url = "https://maps.googleapis.com/maps/api/place/nearbysearch/json?location=${midPoint.latitude},${midPoint.longitude}&radius=1000&type=$havenTypes&key=$apiKey" // Search within 1km of the midpoint

        val request = Request.Builder().url(url).build()
        OkHttpClient().newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { /* ... */ }
            override fun onResponse(call: Call, response: Response) {
                val responseData = response.body?.string()
                try {
                    val json = JSONObject(responseData)
                    val results = json.getJSONArray("results")
                    runOnUiThread {
                        for (i in 0 until results.length()) {
                            val place = results.getJSONObject(i)
                            val location = place.getJSONObject("geometry").getJSONObject("location")
                            val placeLatLng = LatLng(location.getDouble("lat"), location.getDouble("lng"))
                            val placeName = place.getString("name")
                            // Add a different colored marker for these safe havens
                            googleMap?.addMarker(MarkerOptions().position(placeLatLng).title(placeName).icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)))
                        }
                    }
                } catch (e: Exception) { Log.e("SafeHavensAPI", "Error parsing safe havens response", e) }
            }
        })
    }

    private fun decodePoly(encoded: String): List<LatLng> {
        val poly = ArrayList<LatLng>()
        var index = 0
        val len = encoded.length
        var lat = 0
        var lng = 0
        while (index < len) {
            var b: Int
            var shift = 0
            var result = 0
            do {
                b = encoded[index++].code - 63
                result = result or (b and 0x1f shl shift)
                shift += 5
            } while (b >= 0x20)
            val dlat = if (result and 1 != 0) (result shr 1).inv() else result shr 1
            lat += dlat
            shift = 0
            result = 0
            do {
                b = encoded[index++].code - 63
                result = result or (b and 0x1f shl shift)
                shift += 5
            } while (b >= 0x20)
            val dlng = if (result and 1 != 0) (result shr 1).inv() else result shr 1
            lng += dlng
            val p = LatLng(lat.toDouble() / 1E5, lng.toDouble() / 1E5)
            poly.add(p)
        }
        return poly
    }

    private fun checkAndActivateOfflineFeatures() {
        val requiredPermissions = arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE
        )
        val permissionsToRequest = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
    }

    private fun activateLevel1OfflineFeatures() {
        Toast.makeText(this, "Level 1: Bluetooth Beacon Activated.", Toast.LENGTH_LONG).show()
        statusSubtitle.text = "Offline Mode: Broadcasting Bluetooth distress beacon."
    }


    override fun onDestroy() {
        super.onDestroy()
        countDownTimer?.cancel()
        sosManager.stopSirenAndFlash()
        mapView.onDestroy()
        pinRunnable?.let { pinHandler.removeCallbacks(it) }
    }

    private fun startEscalationTimer() {
        countDownTimer = object : CountDownTimer(30000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val secondsRemaining = millisUntilFinished / 1000
                timerText.text = "${secondsRemaining}s"
                timerProgressBar.progress = secondsRemaining.toInt()
            }

            override fun onFinish() {
                timerText.text = "0s"
                Toast.makeText(this@EmergencyActivity, "Auto-escalating to Level 3!", Toast.LENGTH_LONG).show()
                findViewById<MaterialCardView>(R.id.level3_button).performClick()
            }
        }.start()
    }

    private fun cancelTimer() {
        countDownTimer?.cancel()
        val cancelButton = findViewById<Button>(R.id.cancel_timer_button)
        cancelButton.text = "Automatic Alert Cancelled"
        cancelButton.isEnabled = false
    }

    private fun checkLocationAndSendAlert() {
        if (isAlertSent) return

        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            isAlertSent = true
            startCoreServices()
            AlertManager.sendEmergencyAlert(this) { statusMessage ->
                runOnUiThread {
                    statusSubtitle.text = statusMessage
                }
            }
        } else {
            Toast.makeText(this, "Please enable Location Services to send an alert.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }
    }

    private fun startCoreServices() {
        val serviceIntent = Intent(this, EmergencyService::class.java)
        startForegroundService(serviceIntent)
    }


    private fun setupClickListeners() {
        findViewById<Button>(R.id.cancel_timer_button).setOnClickListener {
            cancelTimer()
            Toast.makeText(this, "Automatic escalation cancelled.", Toast.LENGTH_SHORT).show()
        }

        val level1Button = findViewById<MaterialCardView>(R.id.level1_button)
        level1Button.setOnClickListener {
            cancelTimer()
            Toast.makeText(this, "Level 1 features are active.", Toast.LENGTH_SHORT).show()
            level1Button.isEnabled = false
            level1Button.alpha = 0.5f
            mapView.visibility = View.VISIBLE

            if (NetworkUtils.isNetworkAvailable(this)) {
                Toast.makeText(this, "Level 1: Live Tracking & Safe Route Active.", Toast.LENGTH_SHORT).show()
                mapView.visibility = View.VISIBLE
            } else {
                // Call the function to handle all offline checks
                checkAndActivateBluetoothFeatures()
            }
        }

        val level2Button = findViewById<MaterialCardView>(R.id.level2_button)
        level2Button.setOnClickListener {
            cancelTimer()
            checkAndStartAudioRecording()
            level2Button.isEnabled = false
            level2Button.alpha = 0.5f
            mapView.visibility = View.VISIBLE

            if (NetworkUtils.isNetworkAvailable(this)) {
                // Online Actions
                Toast.makeText(this, "Level 2: Re-sending alerts & recording audio.", Toast.LENGTH_LONG).show()
                statusSubtitle.text = "Second alert sent. Audio recording is active."

                // Send a second, updated alert
                AlertManager.sendEmergencyAlert(this) { /* Status callback can be ignored here */ }

                mapView.visibility = View.VISIBLE
            } else {
                // Offline Actions
                Toast.makeText(this, "Level 2: Recording audio. Beacon is active.", Toast.LENGTH_LONG).show()
                statusSubtitle.text = "Offline Mode: Audio recording & Bluetooth beacon are active."
            }
        }

        val level3Button = findViewById<MaterialCardView>(R.id.level3_button)
        level3Button.setOnClickListener {
            cancelTimer()
            Toast.makeText(this, "Level 3: SOS Activated!", Toast.LENGTH_SHORT).show()
            sosManager.startSirenAndFlash()
            level3Button.isEnabled = false
            level3Button.alpha = 0.5f
            mapView.visibility = View.VISIBLE

            if (NetworkUtils.isNetworkAvailable(this)) {
                mapView.visibility = View.VISIBLE
            }
        }
        level3Button.setOnLongClickListener {
            cancelTimer()
            Toast.makeText(this, "Entering Decoy Mode...", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, DecoyActivity::class.java))
            true
        }

        findViewById<ImageButton>(R.id.settings_button).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        findViewById<Button>(R.id.exit_button).setOnClickListener {
            showPinPromptDialog()
        }
    }

    private fun exitApp() {
        Toast.makeText(this, "Exiting...", Toast.LENGTH_SHORT).show()
        stopLockTask()
        stopService(Intent(this, EmergencyService::class.java))
        finishAffinity()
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

    private fun checkAndStartAudioRecording() {
        when {
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> {
                startAudioRecordingService()
            }
            else -> {
                requestAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    private fun startAudioRecordingService() {
        Toast.makeText(this, "Starting audio recording...", Toast.LENGTH_SHORT).show()
        val serviceIntent = Intent(this, EmergencyService::class.java).apply {
            action = EmergencyService.ACTION_START_AUDIO_RECORDING
        }
        startService(serviceIntent)
    }

    private fun checkAndActivateBluetoothFeatures() {
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val bluetoothAdapter = bluetoothManager.adapter

        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            // Bluetooth is not supported or is turned off, prompt the user.
            Toast.makeText(this, "Please enable Bluetooth for the offline beacon.", Toast.LENGTH_LONG).show()
            val enableBtIntent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            startActivity(enableBtIntent)
        } else {
            // Bluetooth is on, now we can check for permissions and activate the feature.
            checkAndRequestBluetoothPermissions()
        }
    }

    private fun checkAndRequestBluetoothPermissions() {
        val requiredPermissions = arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE
        )
        val permissionsToRequest = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (permissionsToRequest.isNotEmpty()) {
            // THIS LINE WAS MISSING
            requestBluetoothPermissionsLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            activateLevel1OfflineFeatures()
        }
    }
    // MapView Lifecycle Methods
    override fun onStart() { super.onStart(); mapView.onStart() }
    override fun onPause() { super.onPause(); mapView.onPause() }
    override fun onStop() { super.onStop(); mapView.onStop() }
    override fun onLowMemory() { super.onLowMemory(); mapView.onLowMemory() }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); mapView.onSaveInstanceState(outState) }
}