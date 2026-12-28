use std::f32::consts::PI;

/// Log-space zoom interpolation avoids the perceived speed jump of linear zoom.
#[inline]
fn smooth_zoom(current: f32, target: f32, amount: f32) -> f32 {
    let current = current.max(0.01);
    let target = target.max(0.01);
    let t = amount.clamp(0.01, 1.0);
    ((current.ln() * (1.0 - t)) + (target.ln() * t)).exp()
}

/// Smooth focus ramps with a cubic ease-in/ease-out curve.
#[inline]
fn focus_ramp(current: f32, target: f32, amount: f32) -> f32 {
    let t = amount.clamp(0.0, 1.0);
    let eased = t * t * (3.0 - 2.0 * t);
    current + (target - current) * eased
}

/// Soft highlight roll-off used by the optional image tone pipeline.
#[inline]
fn tone_map(value: f32, exposure: f32, contrast: f32) -> f32 {
    let x = (value.clamp(0.0, 1.0) * exposure.max(0.01)).max(0.0);
    let shoulder = x / (1.0 + x);
    let centered = (shoulder - 0.35) * contrast.clamp(0.5, 1.8) + 0.35;
    centered.clamp(0.0, 1.0)
}

/// A subtle radial correction factor. This computes a stable scalar used by
/// the image pipeline; pixel resampling remains in the GPU/image processor.
#[inline]
fn radial_lens_factor(radius_squared: f32, k1: f32, k2: f32) -> f32 {
    let r2 = radius_squared.clamp(0.0, 2.0);
    1.0 + k1 * r2 + k2 * r2 * r2
}

#[no_mangle]
pub extern "system" fn Java_com_nexa_camera_NexaNative_nativeSmoothZoom(
    _env: jni::JNIEnv,
    _receiver: jni::objects::JObject,
    current: jni::sys::jfloat,
    target: jni::sys::jfloat,
    amount: jni::sys::jfloat,
) -> jni::sys::jfloat {
    smooth_zoom(current, target, amount)
}

#[no_mangle]
pub extern "system" fn Java_com_nexa_camera_NexaNative_nativeFocusRamp(
    _env: jni::JNIEnv,
    _receiver: jni::objects::JObject,
    current: jni::sys::jfloat,
    target: jni::sys::jfloat,
    amount: jni::sys::jfloat,
) -> jni::sys::jfloat {
    focus_ramp(current, target, amount)
}

#[no_mangle]
pub extern "system" fn Java_com_nexa_camera_NexaNative_nativeToneMapValue(
    _env: jni::JNIEnv,
    _receiver: jni::objects::JObject,
    value: jni::sys::jfloat,
    exposure: jni::sys::jfloat,
    contrast: jni::sys::jfloat,
) -> jni::sys::jfloat {
    tone_map(value, exposure, contrast)
}

#[no_mangle]
pub extern "system" fn Java_com_nexa_camera_NexaNative_nativeRadialLensFactor(
    _env: jni::JNIEnv,
    _receiver: jni::objects::JObject,
    radius_squared: jni::sys::jfloat,
    k1: jni::sys::jfloat,
    k2: jni::sys::jfloat,
) -> jni::sys::jfloat {
    radial_lens_factor(radius_squared, k1, k2)
}

#[no_mangle]
pub extern "system" fn Java_com_nexa_camera_NexaNative_nativeEngineVersion(
    _env: jni::JNIEnv,
    _receiver: jni::objects::JObject,
) -> jni::sys::jint {
    500
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn zoom_is_monotonic_and_positive() {
        let a = smooth_zoom(1.0, 4.0, 0.25);
        let b = smooth_zoom(a, 4.0, 0.25);
        assert!(a > 1.0 && b > a && b < 4.0);
    }

    #[test]
    fn focus_ramp_has_eased_midpoint() {
        let value = focus_ramp(0.0, 1.0, 0.5);
        assert!((value - 0.5).abs() < 0.001);
    }

    #[test]
    fn tone_map_clamps() {
        assert!((0.0..=1.0).contains(&tone_map(2.0, 1.0, 1.0)));
    }

    #[test]
    fn lens_factor_is_finite() {
        assert!(radial_lens_factor(0.5, -0.1, 0.02).is_finite());
        assert!(PI > 3.0);
    }
}
