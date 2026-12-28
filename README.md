# NEXA CAMERA 0.5.0

NEXA is an Android camera prototype with a minimal espresso-and-gold Smooth Glass interface, CameraX capture, adaptive device reporting, and a Rust JNI math core.

## In this build
- CameraX preview, still photo capture, flash control, tap-to-focus, and pinch zoom.
- GPU-painted AGSL glass surfaces on Android 13+ with a gradient fallback on older Android versions.
- Rust Native Engine compiled for Android ARM64, ARMv7, and x86_64 ABIs in GitHub Actions.
- Rust-backed logarithmic zoom easing, focus easing, tone-map scalar, and radial lens factor primitives.
- CameraX quality selection from the active camera's supported quality list.
- Video recording, a short post-shutter Motion Moment clip, and a device capability dialog.

## Build pipeline
GitHub Actions installs Java 17, Android SDK/NDK, Rust stable and cargo-ndk; compiles `rust/Cargo.toml` into `app/src/main/jniLibs`; runs Rust unit tests; builds the Android debug APK; and verifies that `libnexa_camera_core.so` is packaged.

## Honest feature boundaries
- The glass surfaces use an AGSL-painted translucent material and rim highlights. They do not yet sample and refract the live camera pixels for full optical background blur.
- The current Motion Moment saves a still plus a short clip after the shutter. It is not yet a true pre-shutter rolling-buffer Live Photo.
- Cinema is currently a camera/video mode with tap-to-focus. AI depth-map compositing, person segmentation preview blending, and rack-focus tracking are not yet complete.
- CameraX reports the supported zoom range; a 0.5× control is not shown unless zoom-out is actually reported. Physical ultra-wide switching still depends on the device camera HAL.
- 4K/1080p/720p/SD selection follows the active camera's reported qualities. The app does not force unsupported frame rates or HDR formats.
- RAW/DNG capture and full manual ISO/shutter/focus control are not yet implemented.
- The Rust library currently owns the zoom and camera-math functions called by Kotlin. Android Camera2/CameraX remains responsible for permissions, sensor access, capture sessions, flash and video encoding.

This is an experimental debug build. Test it on the target Android device before relying on capture behavior.
