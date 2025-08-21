package com.darknoon.peloverlay

import android.app.Activity
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.provider.Settings
import android.content.Context
import com.darknoon.peloverlay.binding.PelotonBindingFactory
import com.darknoon.peloverlay.binding.PelotonBindingInterface
import com.darknoon.peloverlay.binding.BikeData

class LauncherActivity : Activity() {

    companion object {
        private const val TAG = "PelotonMetricsLauncher"
    }

    private lateinit var statusText: TextView
    private lateinit var platformText: TextView
    private lateinit var bindingStatusText: TextView
    private lateinit var metricsText: TextView
    
    private var pelotonBinder: IBinder? = null
    private var hasActiveBind = false
    private var currentBinding: PelotonBindingInterface? = null

    // Sensor data callback implementation
    private val sensorDataCallback = object : PelotonBindingInterface.SensorDataCallback {
        override fun onSensorDataUpdate(bikeData: BikeData, platform: String) {
            runOnUiThread {
                val metricsDisplay = "Platform: $platform\nRPM: ${bikeData.rpm}\nPower: ${bikeData.power}\nResistance: ${bikeData.currentResistance}\nData: Live via callback"
                metricsText.text = metricsDisplay
                Log.i(TAG, "Sensor Update: platform=$platform rpm=${bikeData.rpm} power=${bikeData.power} resistance=${bikeData.currentResistance}")
            }
        }

        override fun onSensorError(errorCode: Long) {
            runOnUiThread {
                metricsText.text = "Metrics: Sensor Error - $errorCode"
                Log.e(TAG, "Sensor error: $errorCode")
            }
        }

        override fun onCalibrationStatus(status: Int, success: Boolean, errorCode: Long) {
            runOnUiThread {
                Log.i(TAG, "Calibration: status=$status success=$success error=$errorCode")
            }
        }
    }

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: android.content.ComponentName?, service: IBinder?) {
            Log.i(TAG, "onServiceConnected: $name")
            pelotonBinder = service
            hasActiveBind = true
            
            Log.d(TAG, "About to call currentBinding.connect()")
            
            // Connect using the current binding
            try {
                val success = currentBinding?.connect(service!!) ?: false
                Log.d(TAG, "currentBinding.connect() returned: $success")
                
                if (success) {
                    Log.i(TAG, "Successfully connected via binding")
                    Toast.makeText(this@LauncherActivity, "Connected to ${currentBinding?.getPlatform()}", Toast.LENGTH_SHORT).show()
                } else {
                    Log.e(TAG, "Failed to connect via binding")
                    Toast.makeText(this@LauncherActivity, "Connection failed", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error connecting via binding", e)
                Toast.makeText(this@LauncherActivity, "Connection error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
            
            updateBindingStatus()
        }

        override fun onServiceDisconnected(name: android.content.ComponentName?) {
            Log.w(TAG, "onServiceDisconnected: $name")
            pelotonBinder = null
            hasActiveBind = false
            currentBinding?.disconnect()
            updateBindingStatus()
            metricsText.text = "Metrics: Not connected"
        }

        override fun onBindingDied(name: android.content.ComponentName?) {
            Log.w(TAG, "onBindingDied: $name")
            pelotonBinder = null
            hasActiveBind = false
            currentBinding?.disconnect()
            updateBindingStatus()
            metricsText.text = "Metrics: Not connected"
        }

        override fun onNullBinding(name: android.content.ComponentName?) {
            Log.w(TAG, "onNullBinding: $name (Affernet returned no binder)")
            hasActiveBind = false
            currentBinding?.disconnect()
            updateBindingStatus()
            metricsText.text = "Metrics: Not connected"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        Log.d(TAG, "onCreate: Initializing binding")
        
        // Initialize binding using factory
        currentBinding = PelotonBindingFactory.createBinding(this)
        currentBinding?.setCallback(sensorDataCallback)
        
        Log.d(TAG, "onCreate: Binding initialized and callback set")

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 20)
        }

        TextView(this).apply {
            text = "Peloton Metrics Access"
            textSize = 24f
            layout.addView(this)
        }

        statusText = TextView(this).apply {
            text = "Status: Not running"
            setPadding(0, 20, 0, 20)
            layout.addView(this)
        }

        platformText = TextView(this).apply {
            text = "Platform: ${readPelotonPlatform() ?: "unknown"}"
            setPadding(0, 10, 0, 20)
            layout.addView(this)
        }

        bindingStatusText = TextView(this).apply {
            text = "Direct Binding: Not connected"
            setPadding(0, 10, 0, 20)
            layout.addView(this)
        }

        metricsText = TextView(this).apply {
            text = "Metrics: Not connected"
            setPadding(0, 10, 0, 20)
            textSize = 14f
            layout.addView(this)
        }

        Button(this).apply {
            text = "Test Direct Binding"
            setOnClickListener { testDirectBinding() }
            layout.addView(this)
        }

        Button(this).apply {
            text = "Disconnect Binding"
            setOnClickListener { disconnectBinding() }
            layout.addView(this)
        }

        Button(this).apply {
            text = "Start Metrics Service"
            setOnClickListener { startMetricsService() }
            layout.addView(this)
        }

        Button(this).apply {
            text = "Stop Metrics Service"
            setOnClickListener { stopMetricsService() }
            layout.addView(this)
        }

        Button(this).apply {
            text = "Refresh Platform"
            setOnClickListener { refreshPlatform() }
            layout.addView(this)
        }

        val scrollView = ScrollView(this).apply { addView(layout) }
        setContentView(scrollView)
    }

    private fun testDirectBinding() {
        if (hasActiveBind) {
            Toast.makeText(this, "Already connected!", Toast.LENGTH_SHORT).show()
            return
        }
        
        try {
            // Use the current binding to connect to the service
            val success = currentBinding?.connectToService(this, conn) ?: false
            Log.i(TAG, "connectToService returned: $success")
            
            if (!success) {
                Toast.makeText(this, "Failed to bind service", Toast.LENGTH_SHORT).show()
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Direct binding error", t)
            Toast.makeText(this, "Binding error: ${t.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun disconnectBinding() {
        if (hasActiveBind) {
            try {
                // Disconnect binding first
                currentBinding?.disconnect()
                
                // Then unbind service
                unbindService(conn)
            } catch (_: IllegalArgumentException) {
                // ignore if already unbound
            } finally {
                hasActiveBind = false
                pelotonBinder = null
                updateBindingStatus()
                metricsText.text = "Metrics: Not connected"
                Toast.makeText(this, "Disconnected", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "Not connected", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateBindingStatus() {
        val alive = pelotonBinder?.isBinderAlive == true
        val bindingConnected = currentBinding?.isConnected() ?: false
        val platform = currentBinding?.getPlatform() ?: "Unknown"
        
        val status = when {
            !hasActiveBind -> "Not connected"
            !alive -> "Connected (dead)"
            !bindingConnected -> "Connected (binding failed)"
            else -> "Connected (alive) - $platform"
        }
        
        bindingStatusText.text = "Direct Binding: $status"
    }

    private fun readPelotonPlatform(): String? {
        return try {
            Settings.Global.getString(contentResolver, "peloton_platform")
        } catch (_: Throwable) { null }
    }

    private fun refreshPlatform() {
        val platform = readPelotonPlatform() ?: "unknown"
        platformText.text = "Platform: $platform"
        
        // Recreate binding with new platform detection
        currentBinding?.disconnect()
        currentBinding = PelotonBindingFactory.createBinding(this)
        currentBinding?.setCallback(sensorDataCallback)
        
        Toast.makeText(this, "Platform refreshed: $platform", Toast.LENGTH_SHORT).show()
    }

    private fun startMetricsService() {
        Log.i(TAG, "Starting metrics service...")
        val intent = Intent(this, MetricsLoggerService::class.java)
        // minSdk is 26; always use foreground service start
        startForegroundService(intent)
        statusText.text = "Status: Service started"
        Toast.makeText(this, "Metrics service started", Toast.LENGTH_SHORT).show()
    }

    private fun stopMetricsService() {
        Log.i(TAG, "Stopping metrics service...")
        val intent = Intent(this, MetricsLoggerService::class.java)
        stopService(intent)
        statusText.text = "Status: Not running"
        Toast.makeText(this, "Metrics service stopped", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (hasActiveBind) {
            try {
                currentBinding?.disconnect()
                unbindService(conn)
            } catch (_: IllegalArgumentException) {
                // ignore if already unbound
            }
        }
    }
}
