package com.example.myapplication.logic

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.hoho.android.usbserial.util.SerialInputOutputManager
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Manages USB Serial communication specifically for CH340 / Arduino devices.
 * Handles detection, permissions, serial configuration, and background listening.
 */
class UsbSerialManager(
    private val context: Context,
    private val onDataReceived: (String) -> Unit,
    private val onStatusChanged: (String) -> Unit,
) : SerialInputOutputManager.Listener {

    private val tag = "UsbSerialManager"
    private val actionUsbPermission = "${context.packageName}.USB_PERMISSION"
    
    // Serial configuration
    private val baudRate = 115200
    private val dataBits = 8
    private val stopBits = UsbSerialPort.STOPBITS_1
    private val parity = UsbSerialPort.PARITY_NONE

    private var usbManager: UsbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private var usbSerialPort: UsbSerialPort? = null
    private var ioManager: SerialInputOutputManager? = null
    private val executor = Executors.newSingleThreadExecutor()
    private var isReceiverRegistered = false
    
    private val bufferManager = SerialBufferManager { completeLine ->
        onDataReceived(completeLine)
    }

    val isPortOpen: Boolean
        get() = usbSerialPort?.isOpen ?: false

    /**
     * BroadcastReceiver to handle USB permissions and attachment/detachment events.
     */
    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                actionUsbPermission -> {
                    synchronized(this) {
                        val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                        }

                        if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                            Log.d(tag, "Permission granted for device: ${device?.deviceName}")
                            onStatusChanged("Permission Granted")
                            device?.let { connectToDevice(it) }
                        } else {
                            Log.w(tag, "Permission denied for device: ${device?.deviceName}")
                            onStatusChanged("Permission Denied")
                        }
                    }
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    Log.d(tag, "USB Device Attached")
                    onStatusChanged("Device Attached")
                    connect() // Attempt auto-connect
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    Log.d(tag, "USB Device Detached")
                    onStatusChanged("Device Disconnected")
                    disconnect()
                }
            }
        }
    }

    /**
     * Finds compatible drivers and attempts to initiate connection.
     */
    fun connect() {
        try {
            val availableDrivers = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
            
            if (availableDrivers.isEmpty()) {
                val deviceCount = usbManager.deviceList.size
                Log.d(tag, "No drivers found. Device list size: $deviceCount")
                onStatusChanged("No Serial Device Found")
                return
            }

            // Target the first compatible device found (usually CH340)
            val driver = availableDrivers[0]
            val device = driver.device

            // Register receiver if not already done
            registerReceiver()

            if (!usbManager.hasPermission(device)) {
                onStatusChanged("Requesting Permission...")
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val permissionIntent = PendingIntent.getBroadcast(context, 0, Intent(actionUsbPermission), flags)
                usbManager.requestPermission(device, permissionIntent)
                return
            }

            connectToDevice(device)
        } catch (e: Exception) {
            Log.e(tag, "Connect error", e)
            onStatusChanged("Discovery Error: ${e.localizedMessage}")
        }
    }

    /**
     * Opens the serial port and starts the background I/O manager.
     */
    private fun connectToDevice(device: UsbDevice) {
        try {
            val driver = UsbSerialProber.getDefaultProber().probeDevice(device)
            if (driver == null) {
                onStatusChanged("Driver Probe Failed")
                return
            }

            val connection = usbManager.openDevice(device)
            if (connection == null) {
                onStatusChanged("Failed to Open Device")
                return
            }

            val port = driver.ports[0]
            port.open(connection)
            port.setParameters(baudRate, dataBits, stopBits, parity)
            
            usbSerialPort = port
            ioManager = SerialInputOutputManager(port, this)
            executor.submit(ioManager)
            
            // Explicit device info for UI
            val deviceName = device.deviceName.substringAfterLast("/")
            onStatusChanged("Connected: $deviceName")
            Log.d(tag, "Serial port opened: $deviceName @ $baudRate")
        } catch (e: Exception) {
            Log.e(tag, "Device connection error", e)
            onStatusChanged("Connection Error: ${e.localizedMessage}")
        }
    }

    /**
     * Sends data to the USB device.
     */
    fun sendData(data: String) {
        val port = usbSerialPort
        if ((port == null) || !port.isOpen) {
            Log.w(tag, "Cannot send data: Port is null or closed")
            return
        }
        try {
            // Use CRLF for better Arduino compatibility
            val bytes = (data + "\r\n").toByteArray()
            port.write(bytes, 2000)
            Log.d(tag, "Sent: $data")
        } catch (e: IOException) {
            Log.e(tag, "Error sending data", e)
            onStatusChanged("Send Error: ${e.localizedMessage}")
        }
    }

    /**
     * Closes ports, stops I/O, and unregisters receivers.
     */
    fun disconnect() {
        Log.d(tag, "Disconnecting USB Serial")
        
        ioManager?.let {
            it.listener = null
            it.stop()
        }
        ioManager = null
        
        try {
            usbSerialPort?.close()
        } catch (e: IOException) {
            Log.e(tag, "Error closing port", e)
        }
        usbSerialPort = null
        
        unregisterReceiver()
        onStatusChanged("Disconnected")
    }

    private fun registerReceiver() {
        if (!isReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(actionUsbPermission)
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            }
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            }
            isReceiverRegistered = true
            Log.d(tag, "USB Receiver registered")
        }
    }

    private fun unregisterReceiver() {
        if (isReceiverRegistered) {
            try {
                context.unregisterReceiver(usbReceiver)
            } catch (e: Exception) {
                Log.e(tag, "Unregister error", e)
            }
            isReceiverRegistered = false
            Log.d(tag, "USB Receiver unregistered")
        }
    }

    // --- SerialInputOutputManager.Listener Implementation ---

    override fun onNewData(data: ByteArray) {
        bufferManager.onDataReceived(data)
    }

    override fun onRunError(e: Exception) {
        Log.e(tag, "Serial I/O error", e)
        onStatusChanged("Serial Error: ${e.localizedMessage}")
    }
}
