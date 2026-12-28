package com.drivelog.app.car

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.IntentCompat
import com.drivelog.app.DriveLogApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Hears from Android when a Bluetooth device connects or disconnects, also while the app is closed. No other app
 * can send these messages. The receiver is only on while a car is chosen, see [CarControl.choose].
 */
class CarReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val isConnected = when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> true
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            else -> return
        }
        // Some devices also have a second, low-energy connection that comes and goes.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            intent.getIntExtra(BluetoothDevice.EXTRA_TRANSPORT, BluetoothDevice.TRANSPORT_AUTO) ==
            BluetoothDevice.TRANSPORT_LE
        ) {
            return
        }
        val address = IntentCompat
            .getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            ?.address ?: return

        val container = (context.applicationContext as DriveLogApplication).container
        val pendingResult = goAsync()
        // On the main thread, which keeps them in order.
        container.applicationScope.launch(Dispatchers.Main.immediate) {
            try {
                if (isConnected) container.carTrips.onConnected(address) else container.carTrips.onDisconnected(address)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
