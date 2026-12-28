use jni::objects::JClass;
use jni::sys::jfloat;
use jni::JNIEnv;

#[no_mangle]
pub extern "system" fn Java_com_nexa_camera_NexaNative_smoothZoom(
    _env: JNIEnv,
    _class: JClass,
    current: jfloat,
    target: jfloat,
    amount: jfloat,
) -> jfloat {
    let t = amount.clamp(0.01, 1.0);
    ((current.ln() * (1.0 - t)) + (target.ln() * t)).exp()
}
