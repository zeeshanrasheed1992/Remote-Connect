package com.remoteconnect.offlinecallchat

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.*
import java.nio.charset.Charset

class MainActivity : AppCompatActivity() {

    private val serviceId = "remoteconnect.offline.call.chat"
    private lateinit var connectionsClient: ConnectionsClient
    private var connectedEndpointId: String? = null
    private val discoveredDevices = linkedMapOf<String, String>()

    private lateinit var statusText: TextView
    private lateinit var logText: TextView
    private lateinit var deviceList: LinearLayout
    private lateinit var messageInput: EditText
    private lateinit var nameInput: EditText

    private val strategy = Strategy.P2P_CLUSTER

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        connectionsClient = Nearby.getConnectionsClient(this)
        requestPermissions()
        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(28, 36, 28, 28)
        root.setBackgroundColor(Color.rgb(6, 27, 51))

        val title = TextView(this)
        title.text = "RemoteConnect\nOffline Call & Chat"
        title.setTextColor(Color.WHITE)
        title.textSize = 26f
        root.addView(title)

        nameInput = EditText(this)
        nameInput.hint = "Enter your name"
        nameInput.setText("User_" + (100..999).random())
        nameInput.setTextColor(Color.WHITE)
        nameInput.setHintTextColor(Color.LTGRAY)
        root.addView(nameInput)

        statusText = TextView(this)
        statusText.text = "Status: Not connected"
        statusText.setTextColor(Color.rgb(148, 220, 92))
        statusText.textSize = 16f
        root.addView(statusText)

        val startBtn = Button(this)
        startBtn.text = "Start Offline Search"
        startBtn.setOnClickListener { startOfflineMode() }
        root.addView(startBtn)

        val stopBtn = Button(this)
        stopBtn.text = "Stop"
        stopBtn.setOnClickListener { stopOfflineMode() }
        root.addView(stopBtn)

        val devicesTitle = TextView(this)
        devicesTitle.text = "\nNearby Devices:"
        devicesTitle.setTextColor(Color.WHITE)
        devicesTitle.textSize = 18f
        root.addView(devicesTitle)

        deviceList = LinearLayout(this)
        deviceList.orientation = LinearLayout.VERTICAL
        root.addView(deviceList)

        messageInput = EditText(this)
        messageInput.hint = "Type offline message..."
        messageInput.setTextColor(Color.WHITE)
        messageInput.setHintTextColor(Color.LTGRAY)
        root.addView(messageInput)

        val sendBtn = Button(this)
        sendBtn.text = "Send Message"
        sendBtn.setOnClickListener { sendMessage() }
        root.addView(sendBtn)

        val callBtn = Button(this)
        callBtn.text = "Voice Call Screen Demo"
        callBtn.setOnClickListener { log("Voice call prototype button pressed. Full audio calling can be added in next version.") }
        root.addView(callBtn)

        logText = TextView(this)
        logText.text = "\nLog:"
        logText.setTextColor(Color.WHITE)
        logText.textSize = 14f

        val scroll = ScrollView(this)
        scroll.addView(logText)
        root.addView(scroll, LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)

        setContentView(root)
    }

    private fun requestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.RECORD_AUDIO
        )

        if (android.os.Build.VERSION.SDK_INT >= 31) {
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
            permissions.add(Manifest.permission.BLUETOOTH_ADVERTISE)
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
        }

        if (android.os.Build.VERSION.SDK_INT >= 33) {
            permissions.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }

        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 100)
        }
    }

    private fun startOfflineMode() {
        startAdvertising()
        startDiscovery()
        log("Offline search started. Open this app on another phone also.")
    }

    private fun stopOfflineMode() {
        connectionsClient.stopAllEndpoints()
        connectionsClient.stopAdvertising()
        connectionsClient.stopDiscovery()
        connectedEndpointId = null
        statusText.text = "Status: Stopped"
        log("Stopped.")
    }

    private fun startAdvertising() {
        val options = AdvertisingOptions.Builder().setStrategy(strategy).build()
        connectionsClient.startAdvertising(
            nameInput.text.toString(),
            serviceId,
            connectionLifecycleCallback,
            options
        ).addOnSuccessListener {
            log("Advertising started")
        }.addOnFailureListener {
            log("Advertising failed: " + it.message)
        }
    }

    private fun startDiscovery() {
        val options = DiscoveryOptions.Builder().setStrategy(strategy).build()
        connectionsClient.startDiscovery(
            serviceId,
            endpointDiscoveryCallback,
            options
        ).addOnSuccessListener {
            log("Discovery started")
        }.addOnFailureListener {
            log("Discovery failed: " + it.message)
        }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            discoveredDevices[endpointId] = info.endpointName
            renderDevices()
            log("Found: " + info.endpointName)
        }

        override fun onEndpointLost(endpointId: String) {
            discoveredDevices.remove(endpointId)
            renderDevices()
            log("Device lost.")
        }
    }

    private fun renderDevices() {
        runOnUiThread {
            deviceList.removeAllViews()
            discoveredDevices.forEach { (endpointId, name) ->
                val btn = Button(this)
                btn.text = "Connect to " + name
                btn.setOnClickListener {
                    connectionsClient.requestConnection(
                        nameInput.text.toString(),
                        endpointId,
                        connectionLifecycleCallback
                    )
                    log("Connecting to " + name)
                }
                deviceList.addView(btn)
            }
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            log("Connection request from " + info.endpointName)
            connectionsClient.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.isSuccess) {
                connectedEndpointId = endpointId
                statusText.text = "Status: Connected offline"
                log("Connected successfully.")
            } else {
                log("Connection failed: " + result.status.statusMessage)
            }
        }

        override fun onDisconnected(endpointId: String) {
            connectedEndpointId = null
            statusText.text = "Status: Disconnected"
            log("Disconnected.")
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            val message = String(bytes, Charset.defaultCharset())
            log("Received: " + message)
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {}
    }

    private fun sendMessage() {
        val endpoint = connectedEndpointId
        val text = messageInput.text.toString()

        if (endpoint == null) {
            log("No connected device.")
            return
        }

        if (text.isBlank()) return

        connectionsClient.sendPayload(endpoint, Payload.fromBytes(text.toByteArray()))
        log("Sent: " + text)
        messageInput.setText("")
    }

    private fun log(message: String) {
        runOnUiThread {
            logText.append("\n" + message)
        }
    }
}
