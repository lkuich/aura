plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Stock car screen mockups (tools/mockups.sh): Paparazzi draws them on the JVM. Only with
// -Pmockups, so ordinary builds and CI don't carry it; it doesn't support the configuration cache here.
val mockups = providers.gradleProperty("mockups").isPresent
val aura = providers.gradleProperty("aura.dashboard").orNull.toBoolean()
if (mockups) apply(plugin = libs.plugins.paparazzi.get().pluginId)

android {
    namespace = "net.prototux.aare"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "net.prototux.aare"
        // Android 6. Newer features need newer Android: notification channels and foreground-
        // service start (8), car audio by screen capture and the modern Wi-Fi join (10), Shizuku
        // capture (12); older phones fall back or go without. A one-time notice on Android 6 and 7
        // (MainActivity) lists what's limited there.
        minSdk = 23
        targetSdk = 37
        // The release workflow passes the tag's version (-PversionName=1.2.3 -PversionCode=10203).
        versionCode = providers.gradleProperty("versionCode").orNull?.toInt() ?: 10000
        versionName = providers.gradleProperty("versionName").orNull ?: "1.0.0"
        buildConfigField("boolean", "AURA_DASHBOARD", "false")
        buildConfigField("String", "SPOTIFY_CLIENT_ID", "\"\"")
        manifestPlaceholders["appLabel"] = "@string/app_name"
    }

    signingConfigs {
        // Release key from the environment (the release workflow's secrets). Without it the
        // release APK is unsigned: use the debug one locally.
        val keystore = providers.environmentVariable("AARE_KEYSTORE").orNull
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = providers.environmentVariable("AARE_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("AARE_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("AARE_KEY_PASSWORD").orNull
            }
        }
    }

    buildTypes {
        debug {
            if (aura) {
                val token = providers.gradleProperty("AURA_MAPBOX_PUBLIC_TOKEN").orNull.orEmpty()
                require(token.isEmpty() || token.matches(Regex("""pk\.[\w-]+\.[\w-]+"""))) {
                    "Aura only accepts a public Mapbox token"
                }
                resValue("string", "mapbox_access_token", token)
                val spotifyId = providers.gradleProperty("AURA_SPOTIFY_CLIENT_ID").orNull.orEmpty()
                require(spotifyId.isEmpty() || spotifyId.matches(Regex("[a-zA-Z0-9]{32}"))) {
                    "Set AURA_SPOTIFY_CLIENT_ID to the public client ID from Spotify for Developers"
                }
                buildConfigField("String", "SPOTIFY_CLIENT_ID", "\"$spotifyId\"")
                buildConfigField("boolean", "AURA_DASHBOARD", "true")
                manifestPlaceholders["appLabel"] = "Aura"
            }
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
        resValues = true
    }
    sourceSets["debug"].kotlin.srcDir(if (aura) "src/aura/java" else "src/stock/java")
    if (aura) {
        sourceSets["debug"].res.srcDir("src/aura/res")
        sourceSets["testDebug"].kotlin.srcDir("src/testAura/java")
        sourceSets["debug"].manifest.srcFile("src/aura/AndroidManifest.xml")
    }
    sourceSets["release"].kotlin.srcDir("src/stock/java")
    if (mockups) sourceSets["test"].kotlin.srcDir("src/mockups/java")
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/versions/**")
    }
    lint {
        // a sideloaded app: no Play Store policy checks
        disable += setOf("ProtectedPermissions", "QueryAllPackagesPermission")
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

// AARE's built-in phone certificate, offered to head units after any imported one and before the
// runtime-generated one. Release builds get it from the AARE_PHONE_CERT / AARE_PHONE_KEY secrets
// (PEM certificate chain, PEM PKCS#8 key); other builds simply go without. It ships in the APK, so
// it isn't secret from users: it's a stable identity a head-unit vendor or CA could sign one day.
abstract class PhoneIdentityAssets : DefaultTask() {
    @get:Input @get:Optional abstract val cert: Property<String>
    @get:Input @get:Optional abstract val key: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun write() {
        val dir = outputDir.get().asFile.resolve("phone_identity")
        dir.deleteRecursively()
        val c = cert.orNull?.takeIf { it.isNotBlank() }
        val k = key.orNull?.takeIf { it.isNotBlank() }
        if (c == null || k == null) {
            if (c != null || k != null) logger.warn("AARE_PHONE_CERT and AARE_PHONE_KEY go together: no built-in certificate")
            return
        }
        dir.mkdirs()
        dir.resolve("cert.pem").writeText(c)
        dir.resolve("key.pem").writeText(k)
    }
}

val phoneIdentityAssets = tasks.register<PhoneIdentityAssets>("phoneIdentityAssets") {
    cert.set(providers.environmentVariable("AARE_PHONE_CERT"))
    key.set(providers.environmentVariable("AARE_PHONE_KEY"))
}

// Aura, 2026-12-16. Keep the prototype media out of stock and release APKs.
abstract class DemoAssets : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY) abstract val media: ConfigurableFileCollection
    @get:OutputDirectory abstract val outputDir: DirectoryProperty
    @get:Inject abstract val files: FileSystemOperations

    @TaskAction fun copyMedia() {
        files.sync { from(media); into(outputDir) }
    }
}

androidComponents {
    if (aura) onVariants(selector().withBuildType("debug")) { variant ->
        val assets = tasks.register<DemoAssets>("auraDemoAssets") {
            media.from(rootProject.fileTree("prototype/assets") {
                include("silk.mp4", "lake.jpg", "alex.jpg", "elliot.jpg",
                    "maya.jpg", "sophie.jpg", "CREDITS.txt")
            })
        }
        variant.sources.assets?.addGeneratedSourceDirectory(assets, DemoAssets::outputDir)
    }
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(phoneIdentityAssets, PhoneIdentityAssets::outputDir)
    }
}

dependencies {
    if (aura) {
        debugImplementation("com.squareup.okhttp3:okhttp:4.10.0")
        debugImplementation("com.mapbox.maps:android-ndk27:11.37.1")
        debugImplementation("com.mapbox.extension:maps-compose-ndk27:11.37.1")
        debugImplementation("com.mapbox.navigationcore:navigation-ndk27:3.37.1")
    }
    implementation(project(":aap"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.car.app)
    implementation(libs.androidx.car.app.projected)
    implementation(libs.media3.session)
    implementation(libs.kotlinx.coroutines.android)
    // Car audio without the screen-capture consent: through Shizuku (adb rights), or Android's
    // audio-policy interface when installed as a privileged app (tools/magisk).
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.hiddenapibypass)
    testImplementation(libs.junit)
    // vehicles.json is parsed with the platform's org.json, which unit tests only see as a stub.
    testImplementation(libs.org.json)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
