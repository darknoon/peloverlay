package com.darknoon.peloverlay.binding

import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.util.Log

class V1Binding : PelotonBindingInterface {
    
    companion object {
        private const val TAG = "V1Binding"
        private const val TRANSACTION_REGISTER_CALLBACK = 1  // From JP3.java y5() method
        private const val TRANSACTION_UNREGISTER_CALLBACK = 2  // From JP3.java d7() method
    }
    
    private var binder: IBinder? = null
    private var callback: PelotonBindingInterface.SensorDataCallback? = null
    private var isConnected = false
    private var platform = "V1"
    
    // V1 Callback implementation - properly implements IV1Callback interface
    private val v1Callback = object : Binder() {
        // Implement the required IV1Callback methods
        fun onSensorDataChange(bikeData: BikeData?) {
            Log.i(TAG, "V1 onSensorDataChange() called")
            try {
                if (bikeData != null) {
                    val rpm = bikeData.rpm.toInt()
                    val power = bikeData.power.toInt()
                    val resistance = bikeData.currentResistance
                    
                    Log.i(TAG, "V1 Callback: rpm=$rpm power=$power resistance=$resistance")
                    callback?.onSensorDataUpdate(rpm, power, resistance, platform)
                } else {
                    Log.w(TAG, "V1 Callback: bikeData is null")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing V1 sensor data", e)
            }
        }

        fun onSensorError(errorCode: Long) {
            Log.e(TAG, "V1 Sensor error: $errorCode")
            callback?.onSensorError(errorCode)
        }

        fun onCalibrationStatus(status: Int, success: Boolean, errorCode: Long) {
            Log.i(TAG, "V1 Calibration: status=$status success=$success error=$errorCode")
            callback?.onCalibrationStatus(status, success, errorCode)
        }
        
        // Override onTransact to handle incoming callback invocations
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            return when (code) {
                1 -> { // TRANSACTION_onSensorDataChange
                    data.enforceInterface("com.onepeloton.affernetservice.IV1Callback")
                    val bikeData = if (data.readInt() != 0) {
                        // Use the BikeData.CREATOR.createFromParcel(data) like in HP3.java
                        BikeData.CREATOR.createFromParcel(data)
                    } else null
                    onSensorDataChange(bikeData)
                    true
                }
                2 -> { // TRANSACTION_onSensorError
                    data.enforceInterface("com.onepeloton.affernetservice.IV1Callback")
                    val errorCode = data.readLong()
                    onSensorError(errorCode)
                    true
                }
                3 -> { // TRANSACTION_onCalibrationStatus
                    data.enforceInterface("com.onepeloton.affernetservice.IV1Callback")
                    val status = data.readInt()
                    val success = data.readInt() != 0
                    val errorCode = data.readLong()
                    onCalibrationStatus(status, success, errorCode)
                    true
                }
                else -> super.onTransact(code, data, reply, flags)
            }
        }
    }
    
    override fun connectToService(context: Context, connection: ServiceConnection): Boolean {
        Log.d(TAG, "connectToService() called")
        try {
            val intent = createConnectionIntent()
            val ok = context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            Log.i(TAG, "V1 bindService returned: $ok")
            return ok
        } catch (e: Exception) {
            Log.e(TAG, "Error binding to V1 service", e)
            return false
        }
    }
    
    override fun createConnectionIntent(): Intent {
        // Use the same intent/action as the Java code: new Intent("com.onepeloton.affernetservice.AffernetService")
        // setAction("com.onepeloton.affernetservice.IV1Interface")
        // setPackage("com.onepeloton.affernetservice")
        return Intent("com.onepeloton.affernetservice.AffernetService").apply {
            action = "com.onepeloton.affernetservice.IV1Interface"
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
            Log.d(TAG, "V1 Interface Token: com.onepeloton.affernetservice.IV1Interface")
            Log.d(TAG, "Binder interface descriptor: ${binder.interfaceDescriptor}")
            
            // Register our callback using direct binder transaction
            // Based on JP3.java y5() method: transaction code 1
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken("com.onepeloton.affernetservice.IV1Interface")
                data.writeStrongBinder(v1Callback)
                data.writeString("PelOverlay")
                
                val ok = binder.transact(TRANSACTION_REGISTER_CALLBACK, data, reply, 0)
                if (ok) {
                    reply.readException()
                    Log.i(TAG, "V1 callback registration successful")
                    this.binder = binder
                    isConnected = true
                    return true
                } else {
                    Log.e(TAG, "V1 callback registration failed")
                    return false
                }
            } finally {
                reply.recycle()
                data.recycle()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error registering V1 callback", e)
            return false
        }
    }
    
    override fun disconnect() {
        if (!isConnected || binder == null) return
        
        try {
            // Log interface descriptor for debugging
            Log.d(TAG, "V1 Disconnect - Interface Token: com.onepeloton.affernetservice.IV1Interface")
            Log.d(TAG, "V1 Disconnect - Binder interface descriptor: ${binder?.interfaceDescriptor}")
            
            // Unregister callback first
            // Based on JP3.java d7() method: transaction code 2
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken("com.onepeloton.affernetservice.IV1Interface")
                data.writeStrongBinder(v1Callback)
                data.writeString("PelOverlay")
                
                val ok = binder?.transact(TRANSACTION_UNREGISTER_CALLBACK, data, reply, 0)
                if (ok == true) {
                    reply.readException()
                    Log.i(TAG, "V1 callback unregistration successful")
                } else {
                    Log.e(TAG, "V1 callback unregistration failed")
                }
            } finally {
                reply.recycle()
                data.recycle()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error unregistering V1 callback", e)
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
