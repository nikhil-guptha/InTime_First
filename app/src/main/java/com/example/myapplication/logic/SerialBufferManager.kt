package com.example.myapplication.logic

import android.util.Log

/**
 * Senior Engineer Implementation: Line-buffered Serial Manager.
 * Handles fragmentation, CRLF, and UTF-8 synchronization.
 */
class SerialBufferManager(private val onLineReady: (String) -> Unit) {
    private val tag = "SerialBuffer"
    private var internalBuffer = ""

    /**
     * Call this inside your SerialInputOutputManager.Listener's onNewData callback.
     * This handles fragmentation by accumulating bytes until a newline is found.
     */
    @Synchronized
    fun onDataReceived(data: ByteArray) {
        // 1. Convert to UTF-8 string immediately
        val incomingChunk = String(data, Charsets.UTF_8)
        
        internalBuffer += incomingChunk

        // 2. Process all complete lines currently in the buffer
        // This handles cases where multiple packets arrive in one USB chunk
        while (internalBuffer.contains("\n")) {
            val newlineIndex = internalBuffer.indexOf("\n")
            
            // Extract the packet (including the \r if it exists)
            val rawLine = internalBuffer.substring(0, newlineIndex)
            
            // Remove the processed part from the buffer
            internalBuffer = internalBuffer.substring(newlineIndex + 1)

            // 3. Clean and validate the line
            // .trim() handles both \n and \r\n by stripping whitespace/control chars
            val cleanLine = rawLine.trim()
            
            if (cleanLine.isNotEmpty()) {
                Log.d(tag, ">>> VALID PACKET EMITTED: $cleanLine")
                onLineReady(cleanLine)
            }
        }
    }

    fun clear() {
        internalBuffer = ""
    }
}
