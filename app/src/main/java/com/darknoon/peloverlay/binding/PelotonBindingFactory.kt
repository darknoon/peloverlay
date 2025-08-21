package com.darknoon.peloverlay.binding

import android.content.Context
import android.provider.Settings
import android.util.Log

object PelotonBindingFactory {
    
    private const val TAG = "PelotonBindingFactory"
    
    fun createBinding(context: Context): PelotonBindingInterface {
        val platform = detectPlatform(context)
        Log.i(TAG, "Detected platform: $platform")
        
        return when {
            platform.equals("v1", ignoreCase = true) -> {
                Log.i(TAG, "Creating V1 binding")
                V1Binding()
            }
            else -> {
                Log.i(TAG, "Creating Bike+ binding")
                BikePlusBinding()
            }
        }
    }
    
    private fun detectPlatform(context: Context): String {
        return try {
            Settings.Global.getString(context.contentResolver, "peloton_platform") ?: "unknown"
        } catch (e: Exception) {
            Log.e(TAG, "Error detecting platform", e)
            "unknown"
        }
    }
}
