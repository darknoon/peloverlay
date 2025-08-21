package com.darknoon.peloverlay.binding

import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.util.Log

class BikePlusBinding : PelotonBindingInterface {
    
    companion object {
        private const val TAG = "BikePlusBinding"
        private const val TRANSACTION_REGISTER_CALLBACK = 15  // From IBikeInterface.java registerCallback method
        private const val TRANSACTION_UNREGISTER_CALLBACK = 16  // From IBikeInterface.java unregisterCallback method
        private const val INTERFACE_TOKEN = "com.onepeloton.affernetservice.IBikeInterface"
    }
    
    private var binder: IBinder? = null
    private var callback: PelotonBindingInterface.SensorDataCallback? = null
    private var isConnected = false
    private var platform = "Bike+"
    
    // Bike+ Callback implementation
    private val bikeCallback = object : Binder() {
        fun onSensorDataChange(bikeData: BikeData?) {
            try {
                if (bikeData != null) {
                    val rpm = bikeData.rpm.toInt()
                    val power = bikeData.power.toInt()
                    val resistance = bikeData.currentResistance
                    
                    Log.i(TAG, "Bike+ Callback: rpm=$rpm power=$power resistance=$resistance")
                    callback?.onSensorDataUpdate(rpm, power, resistance, platform)
                } else {
                    Log.w(TAG, "Bike+ Callback: bikeData is null")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing Bike+ sensor data", e)
            }
        }

        fun onSensorError(errorCode: Long) {
            Log.e(TAG, "Bike+ Sensor error: $errorCode")
            callback?.onSensorError(errorCode)
        }

        fun onCalibrationStatus(status: Int, success: Boolean, errorCode: Long) {
            Log.i(TAG, "Bike+ Calibration: status=$status success=$success error=$errorCode")
            callback?.onCalibrationStatus(status, success, errorCode)
        }
    }
    
    override fun connectToService(context: Context, connection: ServiceConnection): Boolean {
        Log.d(TAG, "connectToService() called")
        try {
            val intent = createConnectionIntent()
            val ok = context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            Log.i(TAG, "Bike+ bindService returned: $ok")
            return ok
        } catch (e: Exception) {
            Log.e(TAG, "Error binding to Bike+ service", e)
            return false
        }
    }
    
    override fun createConnectionIntent(): Intent {
        return Intent("com.onepeloton.affernetservice.AffernetService").apply {
            action = "com.onepeloton.affernetservice.IBikeInterface"
            `package` = "com.onepeloton.affernetservice"
        }
    }
    
    override fun connect(binder: IBinder): Boolean {
        if (isConnected) {
            Log.w(TAG, "Already connected")
            return true
        }
        
        try {
            // Log interface descriptor for debugging
            Log.d(TAG, "Bike+ Interface Token: $INTERFACE_TOKEN")
            Log.d(TAG, "Bike+ Binder interface descriptor: ${binder.interfaceDescriptor}")
            
            // Register our callback using direct binder transaction
            // Based on IBikeInterface.java registerCallback method: transaction code 15
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(INTERFACE_TOKEN)
                data.writeStrongBinder(bikeCallback)
                data.writeString("PelOverlay")
                
                val ok = binder.transact(TRANSACTION_REGISTER_CALLBACK, data, reply, 0)
                if (ok) {
                    reply.readException()
                    Log.i(TAG, "Bike+ callback registration successful")
                    this.binder = binder
                    isConnected = true
                    return true
                } else {
                    Log.e(TAG, "Bike+ callback registration failed")
                    return false
                }
            } finally {
                reply.recycle()
                data.recycle()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error registering Bike+ callback", e)
            return false
        }
    }
    
    override fun disconnect() {
        if (!isConnected || binder == null) return
        
        try {
            // Log interface descriptor for debugging
            Log.d(TAG, "Bike+ Disconnect - Interface Token: $INTERFACE_TOKEN")
            Log.d(TAG, "Bike+ Disconnect - Binder interface descriptor: ${binder?.interfaceDescriptor}")
            
            // Unregister callback first
            // Based on IBikeInterface.java unregisterCallback method: transaction code 16
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(INTERFACE_TOKEN)
                data.writeStrongBinder(bikeCallback)
                data.writeString("PelOverlay")
                
                val ok = binder?.transact(TRANSACTION_UNREGISTER_CALLBACK, data, reply, 0)
                if (ok == true) {
                    reply.readException()
                    Log.i(TAG, "Bike+ callback unregistration successful")
                } else {
                    Log.e(TAG, "Bike+ callback unregistration failed")
                }
            } finally {
                reply.recycle()
                data.recycle()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error unregistering Bike+ callback", e)
        } finally {
            this.binder = null
            isConnected = false
        }
    }
    
    override fun isConnected(): Boolean = isConnected
    
    override fun getPlatform(): String = platform
    
    override fun setCallback(callback: PelotonBindingInterface.SensorDataCallback?) {
        this.callback = callback
    }
}
