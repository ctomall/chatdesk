import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val versionProps = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val versionNameValue = versionProps.getProperty("VERSION_NAME")
val versionCodeValue = versionProps.getProperty("VERSION_CODE").toInt()
val otaOwner = versionProps.getProperty("OTA_OWNER")
val otaRepo = versionProps.getProperty("OTA_REPO")

val credsFile = rootProject.file("signing/credentials.properties")
val creds = Properties().apply {
    if (credsFile.isFile) credsFile.inputStream().use { load(it) }
}
val keystoreEnv = System.getenv("CHATDESK_KEYSTORE_PATH")
val keystorePath = keystoreEnv ?: creds.getProperty("KEYSTORE_PATH")
val keystoreFile = keystorePath?.let { rootProject.file(it) }
val hasReleaseKey = keystoreFile?.isFile == true

android {
    namespace = "com.ctomall.chatdesk"
    compileSdk = 36
    testBuildType = "bridge"
    sourceSets.getByName("release") {
        jniLibs.srcDir("src/bridge/jniLibs")
        assets.srcDir("src/bridge/assets")
    }
    packaging.jniLibs.keepDebugSymbols += "**/libwhatsbridge_rs.so"

    defaultConfig {
        applicationId = "com.ctomall.chatdesk"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 26
        targetSdk = 34
        versionCode = versionCodeValue
        versionName = versionNameValue
        vectorDrawables { useSupportLibrary = true }
        buildConfigField("String", "OTA_OWNER", "\"$otaOwner\"")
        buildConfigField("String", "OTA_REPO", "\"$otaRepo\"")
    }

    signingConfigs {
        create("release") {
            if (hasReleaseKey) {
                storeFile = keystoreFile
                storePassword = System.getenv("CHATDESK_KEYSTORE_PASSWORD")
                    ?: creds.getProperty("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("CHATDESK_KEY_ALIAS")
                    ?: creds.getProperty("KEY_ALIAS")
                keyPassword = System.getenv("CHATDESK_KEY_PASSWORD")
                    ?: creds.getProperty("KEY_PASSWORD")
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            isShrinkResources = false
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        getByName("debug") {
            applicationIdSuffix = ".debug"
        }
        create("bridge") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".bridge"
            versionNameSuffix = "-wupp112"
            matchingFallbacks += "debug"
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("junit:junit:4.13.2")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.google.zxing:core:3.5.3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
}

// Robolectric normally downloads android-all directly at test runtime, which is unreliable on
// CI. Resolve the exact instrumented SDK through Gradle's configured Maven repositories and
// hand Robolectric a local offline directory instead.
val robolectricDeps14 = configurations.create("robolectricDeps14")
val robolectricDeps15 = configurations.create("robolectricDeps15")
dependencies {
    add("robolectricDeps14", "org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    add("robolectricDeps15", "org.robolectric:android-all-instrumented:15-robolectric-12650502-i7")
}
val robolectricDepsDir = layout.buildDirectory.dir("robolectric-deps")
val prepareRobolectricDeps = tasks.register<Copy>("prepareRobolectricDeps") {
    from(robolectricDeps14)
    from(robolectricDeps15)
    into(robolectricDepsDir)
}
tasks.withType<Test>().configureEach {
    dependsOn(prepareRobolectricDeps)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", robolectricDepsDir.get().asFile.absolutePath)
}
