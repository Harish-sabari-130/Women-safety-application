package com.hari.safina.utils

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BluetoothStateReceiver(private val onBluetoothStateChanged: (isEnabled: Boolean) -> Unit) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            when (state) {
                BluetoothAdapter.STATE_ON -> {
                    Log.d("BluetoothStateReceiver", "Bluetooth is ON")
                    onBluetoothStateChanged(true)
                }
                BluetoothAdapter.STATE_OFF -> {
                    Log.d("BluetoothStateReceiver", "Bluetooth is OFF")
                    onBluetoothStateChanged(false)
                }
            }
        }
    }
}
