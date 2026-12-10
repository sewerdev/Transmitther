package com.transmitter

// Internal JNI bridge retained for the 1.0 Rust library ABI.
// The Android app ID and all UI classes use com.transmitther.

class NativeEngine private constructor() {
    companion object {
        init { System.loadLibrary("transmitter_engine") }
        @JvmStatic external fun init(output: String, state: String, downloadLimitKib: Long, uploadLimitKib: Long, socksProxyUrl: String): String
        @JvmStatic external fun runByedpiProxy(args: Array<String>): Int
        @JvmStatic external fun stopByedpiProxy(): Int
        @JvmStatic external fun addMagnet(magnet: String): String
        @JvmStatic external fun selectFiles(token: String, indices: String): String
        @JvmStatic external fun cancelSelection(token: String): String
        @JvmStatic external fun addFile(bytes: ByteArray): String
        @JvmStatic external fun snapshot(): String
        @JvmStatic external fun action(id: Int, op: String): String
        @JvmStatic external fun shutdown(): String
    }
}
