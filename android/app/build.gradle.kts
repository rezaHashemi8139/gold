plugins {
    id("com.android.application")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

android {
    namespace = "com.tala.tala"
    // flutter_local_notifications needs compileSdk 37 or newer.
    compileSdk = maxOf(flutter.compileSdkVersion, 37)
    ndkVersion = flutter.ndkVersion

    compileOptions {
        // Required by flutter_local_notifications (newer Java APIs on old Android).
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        // TODO: Specify your own unique Application ID (https://developer.android.com/studio/build/application-id.html).
        applicationId = "com.tala.tala"
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        minSdk = flutter.minSdkVersion
        targetSdk = flutter.targetSdkVersion
        // Uses the version code from pubspec.yaml. When using split APKs, 1000 * ABI_VERSION
        // is added automatically by Flutter. (https://developer.android.com/studio/build/configure-apk-splits#configure-APK-versions)
        // You can force using the value of versionCode by specifying the `-P force-version-code-ignoring-abi=true`
        // flag during build.
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    buildTypes {
        release {
            // TODO: Add your own signing config for the release build.
            // Signing with the debug keys for now, so `flutter run --release` works.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

flutter {
    source = "../.."
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
}

// Copy finished builds to <project root>/export, named "tala".
//   release APK      -> export/tala.apk          (split: tala-arm64-v8a.apk, ...)
//   release bundle   -> export/tala.aab
//   debug / profile  -> export/tala-debug.apk, export/tala-profile.apk
val exportDir = rootProject.projectDir.parentFile.resolve("export")
listOf("Debug", "Profile", "Release").forEach { variant ->
    val buildType = variant.lowercase()
    fun renameToTala(name: String) = name.replaceFirst("app", "tala").replace("-release", "")

    val exportApk = tasks.register<Copy>("export${variant}Apk") {
        from(layout.buildDirectory.dir("outputs/apk/$buildType")) { include("*.apk") }
        into(exportDir)
        rename { renameToTala(it) }
    }
    val exportBundle = tasks.register<Copy>("export${variant}Bundle") {
        from(layout.buildDirectory.dir("outputs/bundle/$buildType")) { include("*.aab") }
        into(exportDir)
        rename { renameToTala(it) }
    }
    tasks.matching { it.name == "assemble$variant" }.configureEach { finalizedBy(exportApk) }
    tasks.matching { it.name == "bundle$variant" }.configureEach { finalizedBy(exportBundle) }
}
