# INS

INS is a Material 3 floating shortcut for Android 17 (API 37), with package name `com.enoogo.imnotstudying`.

## Features

- Choose any launcher application installed on the phone. The home screen is available when no app is selected.
- Enable a global floating ball with a 1–1000 px diameter, adjustable opacity, system or Material color, and editable HEX color.
- Select the ball action from a dropdown. The default opens the selected app. The photo action captures one JPEG without a preview and saves it under `Pictures/INS`.
- Choose the front or rear camera and maximum, high, or standard output size.
- Choose Follow system, English, or 中文 for the interface.
- The ball is a foreground service with no polling loop or animation while idle. Its touch region follows the circular ball.

The photo action uses the Android Camera2 API directly. Pixel Camera silent capture is not used because third-party apps cannot depend on that private behavior.

## Build

Use the Android SDK platform and build tools for API 37 and Gradle 9.9.3.

```powershell
$env:JAVA_HOME = 'D:\AndroidDevelopment\jdk17'
$env:ANDROID_HOME = 'D:\AndroidDevelopment\sdk'
$env:GRADLE_USER_HOME = 'D:\AndroidDevelopment\gradle-home'
.\gradlew.bat :app:assembleRelease
```

The release APK is in `app/build/outputs/apk/release/` during a build. A copy is included in `releases/INS-1.0.0.apk`.
