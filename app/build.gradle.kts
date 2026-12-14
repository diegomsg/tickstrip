import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val keystoreFile: String? =
    System.getenv("TICKSTRIP_KEYSTORE_FILE")
        ?: rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
            Properties().apply { file.inputStream().use { load(it) } }.getProperty("storeFile")
        }

val releaseStorePassword: String? =
    System.getenv("TICKSTRIP_KEYSTORE_PASSWORD")
        ?: rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
            Properties().apply { file.inputStream().use { load(it) } }.getProperty("storePassword")
        }

val releaseKeyAlias: String =
    System.getenv("TICKSTRIP_KEY_ALIAS")
        ?: rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
            Properties().apply { file.inputStream().use { load(it) } }.getProperty("keyAlias")
        } ?: "tickstrip"

val releaseKeyPassword: String? =
    System.getenv("TICKSTRIP_KEY_PASSWORD")
        ?: rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
            Properties().apply { file.inputStream().use { load(it) } }.getProperty("keyPassword")
        }

val hasReleaseKey = keystoreFile != null && releaseStorePassword != null && releaseKeyPassword != null

val resolvedVersionName: String = (project.findProperty("versionName") as String?) ?: "1.1.0"

/** `v1.2.3` -> 10203, so GitHub and F-Droid builds share the same, monotonic code. */
fun versionCodeOf(name: String): Int {
    val parts = name.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    return parts.getOrElse(0) { 0 } * 10_000 +
        parts.getOrElse(1) { 0 } * 100 +
        parts.getOrElse(2) { 0 }
}

android {
    namespace = "io.github.diegomsg.tickstrip"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.diegomsg.tickstrip"
        minSdk = 26
        targetSdk = 33
        versionCode = (project.findProperty("versionCode") as String?)?.toInt()
            ?: versionCodeOf(resolvedVersionName)
        versionName = resolvedVersionName

        resourceConfigurations += listOf("en", "pt-rBR", "es", "it", "fr", "de", "ru", "ja", "zh")
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(keystoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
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

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/LICENSE*")
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = true
        disable += setOf("GradleDependency", "NewerVersionAvailable")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    // Reproducible CI. Locking is deliberately limited to the runtime classpaths that
    // actually ship in the APK, so the OSV scan reports shipped vulnerabilities and not
    // the build toolchain's own classpath.
    dependencyLocking {
        /* per-configuration, see below */
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

val shippedConfigurations = setOf(
    "debugRuntimeClasspath",
    "releaseRuntimeClasspath",
    "testDebugUnitTestRuntimeClasspath",
)

configurations.matching { it.name in shippedConfigurations }.configureEach {
    resolutionStrategy.activateDependencyLocking()
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
