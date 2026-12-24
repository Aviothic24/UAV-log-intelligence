# APK build guide
Doc ULI-BLD-001 | Rev A | 2026-12-21 | Author: Rohit Kumar Rathore (RohitRathore.uavision@gmail.com)

**GitHub Actions:** push this folder to a private GitHub repo → Actions → *build* → download `uavlog-debug-apk` → unzip → install on the phone (allow unknown sources).

**Local:** install Android Studio (SDK 35), JDK 17, Python 3.10, Gradle 8.11.1, then `gradle -p android :app:assembleDebug`.

Debug APKs are for testing. CI debug keys change between runs, so uninstall before updating.
