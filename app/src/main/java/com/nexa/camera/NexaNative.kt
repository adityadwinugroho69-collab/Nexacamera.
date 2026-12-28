package com.nexa.camera

/** Optional JNI bridge. The app currently uses Kotlin fallback until native
 * libraries are built for Android ABIs and packaged in jniLibs.
 */
object NexaNative {
    private val loaded = try {
        System.loadLibrary("nexa_camera_core")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }
    external fun smoothZoom(current: Float, target: Float, amount: Float): Float
    fun isNativeAvailable(): Boolean = loaded
}
