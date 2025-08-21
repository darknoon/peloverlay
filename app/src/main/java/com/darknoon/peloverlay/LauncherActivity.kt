package com.darknoon.peloverlay

import android.app.Activity
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.os.Message
import android.os.Messenger
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.provider.Settings
import android.content.Context
import java.util.Timer
import java.util.UUID
import kotlin.concurrent.timerTask


class LauncherActivity : Activity() {

    companion object {
        private const val TAG = "PelotonMetricsLauncher"
    }

    private lateinit var statusText: TextView
    private lateinit var platformText: TextView
    private lateinit var bindingStatusText: TextView
    private var bindingType: String = "None"
    private var targetInterface: String = "None"
    private lateinit var metricsText: TextView
    
    private var pelotonBinder: IBinder? = null
    private var hasActiveBind = false
    private var timer: Timer? = null

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: android.content.ComponentName?, service: IBinder?) {
            Log.i(TAG, "onServiceConnected: $name")
            pelotonBinder = service
            hasActiveBind = true
            // Determine binding type based on the target interface we're trying to connect to
            bindingType = when (targetInterface) {
                "IBikeInterface" -> "Bike+"
                "IV1Interface" -> "Bike v1"
                else -> "Unknown"
            }
            updateBindingStatus()
            startMetricsQuerying()
            Toast.makeText(this@LauncherActivity, "Direct binding successful!", Toast.LENGTH_SHORT).show()
        }

        override fun onServiceDisconnected(name: android.content.ComponentName?) {
            Log.w(TAG, "onServiceDisconnected: $name")
            pelotonBinder = null
            hasActiveBind = false
            bindingType = "None"
            targetInterface = "None"
            updateBindingStatus()
            stopMetricsQuerying()
        }

        override fun onBindingDied(name: android.content.ComponentName?) {
            Log.w(TAG, "onBindingDied: $name")
            pelotonBinder = null
            hasActiveBind = false
            bindingType = "None"
            targetInterface = "None"
            updateBindingStatus()
            stopMetricsQuerying()
        }

        override fun onNullBinding(name: android.content.ComponentName?) {
            Log.w(TAG, "onNullBinding: $name (Affernet returned no binder)")
            hasActiveBind = false
            bindingType = "None"
            targetInterface = "None"
            updateBindingStatus()
            stopMetricsQuerying()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
            text = "Test Direct Binding (Bike+)"
            setOnClickListener { testDirectBindingBikePlus() }
            layout.addView(this)
        }

        Button(this).apply {
            text = "Test Direct Binding (Bike v1)"
            setOnClickListener { testDirectBindingBikeV1() }
            layout.addView(this)
        }

        Button(this).apply {
            text = "Disconnect Binding"
            setOnClickListener { disconnectBinding() }
            layout.addView(this)
        }

        // Button(this).apply {
        //     text = "Start Metrics Service"
        //     setOnClickListener { startMetricsService() }
        //     layout.addView(this)
        // }

        // Button(this).apply {
        //     text = "Stop Metrics Service"
        //     setOnClickListener { stopMetricsService() }
        //     layout.addView(this)
        // }

        val scrollView = ScrollView(this).apply { addView(layout) }
        setContentView(scrollView)
    }

    private fun startMetricsQuerying() {
        stopMetricsQuerying()
        timer = Timer()
        timer?.scheduleAtFixedRate(timerTask {
            runOnUiThread {
                queryAndDisplayMetrics()
            }
        }, 0, 1000)
    }

    private fun stopMetricsQuerying() {
        timer?.cancel()
        timer = null
    }

    private fun queryAndDisplayMetrics() {
        if (!hasActiveBind || pelotonBinder == null) {
            metricsText.text = "Metrics: Not connected"
            return
        }

        val alive = pelotonBinder?.isBinderAlive == true
        val platform = readPelotonPlatform() ?: "unknown"
        
        // Query metrics based on the interface type
        val (rpm, power, res) = when (targetInterface) {
            "IV1Interface" -> queryV1Metrics()
            "IBikeInterface" -> queryBikePlusMetrics(platform)
            else -> Triple(null, null, null)
        }

        val metricsDisplay = "Platform: $platform\nAlive: $alive\nRPM: ${rpm ?: "N/A"}\nPower: ${power ?: "N/A"}\nResistance: ${res ?: "N/A"}"
        metricsText.text = metricsDisplay
        
        Log.i(TAG, "platform=$platform alive=$alive rpm=$rpm power=$power resistance=$res")
    }

    private fun queryBikePlusMetrics(platform: String): Triple<Long?, Long?, Int?> {
        // Only query metrics if platform looks detected (not unknown)
        return if (platform.equals("unknown", true) || platform.isBlank()) {
            Triple(null, null, null)
        } else {
            Triple(queryLong(1), queryLong(2), queryInt(5))
        }
    }

    private fun queryV1Metrics(): Triple<Long?, Long?, Int?> {
        // V1 interface uses different command codes and data format
        Log.d(TAG, "Querying v1 metrics...")
        return try {
            val rpm = queryV1Rpm()
            val power = queryV1Power()
            val resistance = queryV1Resistance()
            Log.d(TAG, "V1 metrics: rpm=$rpm, power=$power, resistance=$resistance")
            Triple(rpm, power, resistance)
        } catch (e: Exception) {
            Log.e(TAG, "Error querying v1 metrics", e)
            Triple(null, null, null)
        }
    }

    private fun queryV1Rpm(): Long? {
        return queryV1Sensor(1) // Command.GetRpmRepeating
    }

    private fun queryV1Power(): Long? {
        return queryV1Sensor(2) // Command.GetPowerRepeating
    }

    private fun queryV1Resistance(): Int? {
        return queryV1Sensor(3)?.toInt() // Command.GetResistanceRepeating
    }

    private fun queryV1Sensor(commandId: Int): Long? {
        val binder = pelotonBinder ?: return null
        return try {
            // Create a temporary handler thread for this request
            val handlerThread = HandlerThread("V1SensorThread-${UUID.randomUUID()}")
            handlerThread.start()
            
            // Use a simple callback approach instead of coroutines
            var response: Long? = null
            var responseReceived = false
            
            val handler = Handler(handlerThread.looper) { msg ->
                try {
                    val data = msg.data
                    val value = data.getFloat("data")
                    val mappedValue = when (commandId) {
                        1 -> value.toLong() // RPM
                        2 -> (value / 100).toLong() // Power (divide by 100 like grupetto)
                        3 -> value.toLong() // Resistance
                        else -> value.toLong()
                    }
                    response = mappedValue
                    responseReceived = true
                } catch (e: Exception) {
                    Log.e(TAG, "Error processing v1 sensor response", e)
                    response = null
                    responseReceived = true
                } finally {
                    handlerThread.quitSafely()
                }
                true
            }

            val messenger = Messenger(binder)
            val message = Message.obtain().apply {
                what = commandId
                data = android.os.Bundle().apply {
                    putString("requestId", UUID.randomUUID().toString())
                }
                replyTo = Messenger(handler)
            }

            try {
                messenger.send(message)
                
                // Wait for response with timeout
                var timeout = 0
                while (!responseReceived && timeout < 20) { // 2 second timeout (20 * 100ms)
                    Thread.sleep(100)
                    timeout++
                }
                
                if (!responseReceived) {
                    Log.w(TAG, "V1 sensor query timed out for command $commandId")
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error sending v1 sensor message", e)
                response = null
            } finally {
                handlerThread.quitSafely()
            }
            
            response
        } catch (e: Exception) {
            Log.e(TAG, "Error in v1 sensor query", e)
            null
        }
    }

    private fun queryLong(code: Int): Long? {
        val b = pelotonBinder ?: return null
        return try {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                val interfaceToken = when (targetInterface) {
                    "IV1Interface" -> "com.onepeloton.affernetservice.IV1Interface"
                    else -> "com.onepeloton.affernetservice.IBikeInterface"
                }
                data.writeInterfaceToken(interfaceToken)
                val ok = b.transact(code, data, reply, 0)
                if (!ok) return null
                reply.readException()
                reply.readLong()
            } finally {
                reply.recycle()
                data.recycle()
            }
        } catch (_: Throwable) { null }
    }

    private fun queryInt(code: Int): Int? {
        val b = pelotonBinder ?: return null
        return try {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                val interfaceToken = when (targetInterface) {
                    "IV1Interface" -> "com.onepeloton.affernetservice.IV1Interface"
                    else -> "com.onepeloton.affernetservice.IBikeInterface"
                }
                data.writeInterfaceToken(interfaceToken)
                val ok = b.transact(code, data, reply, 0)
                if (!ok) return null
                reply.readException()
                reply.readInt()
            } finally {
                reply.recycle()
                data.recycle()
            }
        } catch (_: Throwable) { null }
    }

    private fun testDirectBindingBikePlus() {
        if (hasActiveBind) {
            Toast.makeText(this, "Already connected!", Toast.LENGTH_SHORT).show()
            return
        }
        
        targetInterface = "IBikeInterface"
        
        try {
            // Bind by action to get the correct IBikeInterface binder from onBind()
            val intent = Intent("com.onepeloton.affernetservice.IBikeInterface").apply {
                `package` = "com.onepeloton.affernetservice"
            }
            val ok = bindService(intent, conn, Context.BIND_AUTO_CREATE)
            Log.i(TAG, "bindService(IBikeInterface) returned: $ok")
            
            if (!ok) {
                Toast.makeText(this, "Failed to bind service", Toast.LENGTH_SHORT).show()
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Direct binding error", t)
            Toast.makeText(this, "Binding error: ${t.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun testDirectBindingBikeV1() {
        if (hasActiveBind) {
            Toast.makeText(this, "Already connected!", Toast.LENGTH_SHORT).show()
            return
        }
        
        targetInterface = "IV1Interface"
        
        try {
            // Bind to the v1 interface through affernetservice (like the Peloton app does)
            val intent = Intent("com.onepeloton.affernetservice.AffernetService").apply {
                action = "com.onepeloton.affernetservice.IV1Interface"
                `package` = "com.onepeloton.affernetservice"
            }
            val ok = bindService(intent, conn, Context.BIND_AUTO_CREATE)
            Log.i(TAG, "bindService(IV1Interface) returned: $ok")
            
            if (!ok) {
                Toast.makeText(this, "Failed to bind to v1 interface", Toast.LENGTH_SHORT).show()
            }
        } catch (t: Throwable) {
            Log.e(TAG, "v1 interface binding error", t)
            Toast.makeText(this, "v1 binding error: ${t.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun disconnectBinding() {
        if (hasActiveBind) {
            try {
                unbindService(conn)
            } catch (_: IllegalArgumentException) {
                // ignore if already unbound
            } finally {
                hasActiveBind = false
                pelotonBinder = null
                bindingType = "None"
                targetInterface = "None"
                updateBindingStatus()
                stopMetricsQuerying()
                metricsText.text = "Metrics: Not connected"
                Toast.makeText(this, "Disconnected", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "Not connected", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateBindingStatus() {
        val alive = pelotonBinder?.isBinderAlive == true
        val status = if (hasActiveBind) {
            if (alive) "Connected (alive) - $bindingType" else "Connected (dead) - $bindingType"
        } else {
            "Not connected"
        }
        bindingStatusText.text = "Direct Binding: $status"
    }

    private fun readPelotonPlatform(): String? {
        return try {
            Settings.Global.getString(contentResolver, "peloton_platform")
        } catch (_: Throwable) { null }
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
        stopMetricsQuerying()
        if (hasActiveBind) {
            try {
                unbindService(conn)
            } catch (_: IllegalArgumentException) {
                // ignore if already unbound
            } finally {
                bindingType = "None"
                targetInterface = "None"
            }
        }
    }
}
