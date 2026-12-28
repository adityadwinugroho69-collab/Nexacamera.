# NEXA CAMERA 0.6.0

NEXA is an Android camera prototype with a minimal espresso-and-gold interface, translucent AGSL glass controls, CameraX capture, device capability reporting, and a Rust JNI math core.

## What is in v0.6.0
- NEXA gold camera launcher icon from the supplied brand artwork.
- Full-screen camera preview with floating glass HUD and control dock.
- Curved zoom wheel, device-clamped zoom chips, pinch zoom, and Rust logarithmic zoom easing.
- Animated PHOTO, VIDEO, LIVE, CINEMA and PRO mode selection.
- Photo and MP4 capture, tap-to-focus reticle, flash control, dual-stage LED assist, front/back camera switch.
- EV exposure-compensation control using the supported CameraX range.
- Timer, composition grid, device profile, and four JPEG color-look copies (Cinematic, Film, Warm, Noir).
- Video quality selection from CameraX-supported qualities on the active camera.
- Native Rust library built for ARM64, ARMv7 and x86_64 and checked inside the APK.

## Android build
The CI workflow restores the human-readable Kotlin source from `ci/NexaMainActivity.kt.gz`, compiles the Rust crate with cargo-ndk, runs Rust tests, builds the APK, and verifies that the native library and launcher icon are packaged.

To inspect the main Kotlin source locally:
`gzip -dc ci/NexaMainActivity.kt.gz > app/src/main/java/com/nexa/camera/MainActivity.kt`

## Feature boundaries
- Glass controls use AGSL-painted gradients and specular edge highlights on Android 13+ with a fallback on older Android. They do not yet sample/refract live camera pixels to create true background blur.
- The curved zoom wheel controls the reported CameraX zoom range. A value below 1x does not necessarily prove the device has a physical ultra-wide lens; actual lens selection is Camera HAL-dependent.
- LIVE currently captures a still plus a short clip after the shutter. Pre-shutter rolling-buffer Live Photo is not implemented.
- CINEMA currently records video with tap-to-focus. AI depth-map compositing, subject tracking, and rack-focus automation are not implemented.
- The Pro panel currently controls EV compensation. Manual ISO, shutter speed, focus distance and RAW/DNG photo saving require a separate Camera2 capture pipeline and are not included as working controls.
- Color Looks are applied to additional JPEG copies after capture; they are not real-time GPU LUT previews.
- Rust currently implements zoom easing, focus easing and scalar image-math primitives. Camera2/CameraX still owns sensor access, camera sessions, flash and MediaCodec recording.
- HDR multi-frame stacking and Night Stack are not implemented.

This is a debug release. Successful CI compilation does not replace testing on each target phone.
