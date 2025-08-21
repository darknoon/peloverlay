package com.darknoon.peloverlay.binding

import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder

interface PelotonBindingInterface {
    fun connectToService(context: Context, connection: ServiceConnection): Boolean
    fun connect(binder: IBinder): Boolean
    fun disconnect()
    fun isConnected(): Boolean
    fun getPlatform(): String
    fun createConnectionIntent(): Intent
    
    interface SensorDataCallback {
        fun onSensorDataUpdate(rpm: Int, power: Int, resistance: Int, platform: String)
        fun onSensorError(errorCode: Long)
        fun onCalibrationStatus(status: Int, success: Boolean, errorCode: Long)
    }
    
    fun setCallback(callback: SensorDataCallback?)
}
