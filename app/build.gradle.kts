import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The release signing key: keystore/tala.jks, described by keystore.properties.
// Neither is in git. Without them, release builds are signed with the debug key.
val signingKey = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}
if (signingKey.isEmpty) {
    logger.warn("keystore.properties not found: release builds will use the debug key.")
}

android {
    namespace = "com.tala.tala"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.tala.tala"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0" // shown at the bottom of the menu
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (!signingKey.isEmpty) {
            create("release") {
                storeFile = rootProject.file(signingKey.getProperty("storeFile"))
                storePassword = signingKey.getProperty("storePassword")
                keyAlias = signingKey.getProperty("keyAlias")
                keyPassword = signingKey.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig =
                signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // The rest of this block keeps the APK small.
    androidResources {
        // Drops the libraries' translations to about 80 other languages.
        localeFilters += "fa"
    }

    packaging {
        // Compressed .so files; uncompressed ones are also padded to 16 KB each.
        jniLibs.useLegacyPackaging = true
    }

    dependenciesInfo {
        includeInApk = false // only Google Play reads it, from the bundle
    }
}

// Library metadata the app never reads. Debug builds keep it for the debugging tools.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.packaging.resources.excludes.addAll(
            "kotlin/**",
            "DebugProbesKt.bin",
            "META-INF/*.version",
            "META-INF/**/LICENSE.txt",
        )
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.core:core-ktx:1.19.0")
    implementation("androidx.datastore:datastore-preferences:1.2.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("org.json:json:20260814") // android.jar only has stubs

    androidTestImplementation(platform("androidx.compose:compose-bom:2026.09.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    // Compose's own Espresso version is too old for Android 16.
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Every build puts its result in <project root>/build, named "tala":
//   release APK -> build/tala.apk      debug APK -> build/tala-debug.apk
//   bundles     -> build/tala.aab, build/tala-debug.aab
listOf("Debug" to "tala-debug", "Release" to "tala").forEach { (variant, fileName) ->
    val buildType = variant.lowercase()
    fun copyResult(from: String, extension: String) =
        tasks.register<Copy>("copy$variant${extension.replaceFirstChar(Char::uppercase)}") {
            from(layout.buildDirectory.dir("outputs/$from/$buildType")) { include("*.$extension") }
            into(rootProject.layout.projectDirectory.dir("build"))
            rename { "$fileName.$extension" }
        }

    val copyApk = copyResult(from = "apk", extension = "apk")
    val copyBundle = copyResult(from = "bundle", extension = "aab")
    tasks.matching { it.name == "assemble$variant" }.configureEach { finalizedBy(copyApk) }
    tasks.matching { it.name == "bundle$variant" }.configureEach { finalizedBy(copyBundle) }
}
