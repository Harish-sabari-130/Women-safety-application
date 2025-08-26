package com.hari.safina.utils

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.*
import android.content.Context
import android.os.ParcelUuid
import android.util.Log

@SuppressLint("MissingPermission")
class BeaconManager(private val context: Context) {

    private val bluetoothLeAdvertiser: BluetoothLeAdvertiser? by lazy(LazyThreadSafetyMode.NONE) {
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothManager.adapter?.bluetoothLeAdvertiser
    }

    private val bluetoothLeScanner by lazy(LazyThreadSafetyMode.NONE) {
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothManager.adapter?.bluetoothLeScanner
    }

    // Use 16-bit Service UUID (example: Heart Rate Service)
    // Replace with your own 16-bit UUID if applicable: format "0000XXXX-0000-1000-8000-00805F9B34FB"
    val serviceUuid = ParcelUuid.fromString("0000FEAA-0000-1000-8000-00805F9B34FB")  // Eddystone example

    private val advertisingCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            Log.d("BeaconManager", "Distress beacon advertising started successfully.")
        }

        override fun onStartFailure(errorCode: Int) {
            Log.e("BeaconManager", "Distress beacon advertising failed with error code: $errorCode")
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            Log.d("BeaconManager", "Beacon found: ${result.device.address}, RSSI: ${result.rssi}")
            // TODO: Trigger app logic on beacon detection here
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e("BeaconManager", "Beacon scan failed with error code: $errorCode")
        }
    }

    fun startAdvertising() {
        if (bluetoothLeAdvertiser == null) {
            Log.e("BeaconManager", "Bluetooth LE Advertiser is not available.")
            return
        }
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter = bluetoothManager.adapter
        if (!adapter.isMultipleAdvertisementSupported) {
            Log.e("BeaconManager", "BLE Advertising not supported on this device.")
            return
        }

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(false)
            .build()

        val advertiseData = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceUuid(serviceUuid)
            .build()

        val scanResponseData = AdvertiseData.Builder()
            .setIncludeDeviceName(true) // or add some small extra info if you want
            .build()

        Log.d("BeaconManager", "Starting to advertise distress beacon...")
        bluetoothLeAdvertiser?.startAdvertising(settings, advertiseData, scanResponseData, advertisingCallback)
    }

    fun stopAdvertising() {
        if (bluetoothLeAdvertiser == null) {
            Log.e("BeaconManager", "Bluetooth LE Advertiser is not available.")
            return
        }
        Log.d("BeaconManager", "Stopping distress beacon advertisement.")
        bluetoothLeAdvertiser?.stopAdvertising(advertisingCallback)
    }

    fun startScanning() {
        if (bluetoothLeScanner == null) {
            Log.e("BeaconManager", "Bluetooth LE Scanner not available.")
            return
        }
        Log.d("BeaconManager", "Starting to scan for nearby beacons...")

        val scanFilter = ScanFilter.Builder()
            .setServiceUuid(serviceUuid)
            .build()

        val scanSettings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        bluetoothLeScanner?.startScan(listOf(scanFilter), scanSettings, scanCallback)
    }

    fun stopScanning() {
        if (bluetoothLeScanner == null) {
            Log.e("BeaconManager", "Bluetooth LE Scanner not available.")
            return
        }
        Log.d("BeaconManager", "Stopping beacon scan.")
        bluetoothLeScanner?.stopScan(scanCallback)
    }
}