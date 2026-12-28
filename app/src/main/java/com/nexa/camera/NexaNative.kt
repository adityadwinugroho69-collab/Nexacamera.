package com.nexa.camera

/**
 * Rust native camera math bridge.
 *
 * The app remains able to launch on devices where the optional native library
 * could not be loaded, but Android CI packages ARM64, ARMv7 and x86_64 builds.
 */
object NexaNative {
    private val loaded: Boolean = try {
        System.loadLibrary("nexa_camera_core")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    } catch (_: SecurityException) {
        false
    }

    @JvmStatic private external fun nativeSmoothZoom(current: Float, target: Float, amount: Float): Float
    @JvmStatic private external fun nativeFocusRamp(current: Float, target: Float, amount: Float): Float
    @JvmStatic private external fun nativeToneMapValue(value: Float, exposure: Float, contrast: Float): Float
    @JvmStatic private external fun nativeRadialLensFactor(radiusSquared: Float, k1: Float, k2: Float): Float
    @JvmStatic private external fun nativeEngineVersion(): Int

    fun isAvailable(): Boolean = loaded
    fun engineVersion(): Int = if (loaded) nativeEngineVersion() else 0

    fun smoothZoom(current: Float, target: Float, amount: Float): Float =
        if (loaded) nativeSmoothZoom(current, target, amount)
        else {
            val t = amount.coerceIn(0.01f, 1f)
            kotlin.math.exp(
                kotlin.math.ln(current.coerceAtLeast(0.01f)) * (1f - t) +
                    kotlin.math.ln(target.coerceAtLeast(0.01f)) * t
            )
        }

    fun focusRamp(current: Float, target: Float, amount: Float): Float =
        if (loaded) nativeFocusRamp(current, target, amount)
        else {
            val t = amount.coerceIn(0f, 1f)
            val eased = t * t * (3f - 2f * t)
            current + (target - current) * eased
        }

    fun toneMapValue(value: Float, exposure: Float, contrast: Float): Float =
        if (loaded) nativeToneMapValue(value, exposure, contrast)
        else {
            val x = (value.coerceIn(0f, 1f) * exposure.coerceAtLeast(0.01f)).coerceAtLeast(0f)
            val shoulder = x / (1f + x)
            ((shoulder - 0.35f) * contrast.coerceIn(0.5f, 1.8f) + 0.35f).coerceIn(0f, 1f)
        }

    fun radialLensFactor(radiusSquared: Float, k1: Float, k2: Float): Float =
        if (loaded) nativeRadialLensFactor(radiusSquared, k1, k2)
        else {
            val r2 = radiusSquared.coerceIn(0f, 2f)
            1f + k1 * r2 + k2 * r2 * r2
        }
}
