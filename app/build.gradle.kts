plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val unifiedKeystorePath = System.getenv("KEYSTORE_PATH")?.trim().orEmpty()
val unifiedKeystoreFile = unifiedKeystorePath
    .takeIf { it.isNotEmpty() }
    ?.let(::file)
    ?.takeIf { it.isFile }

android {
    namespace = "com.betteriqoo.manager"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.betteriqoo.manager"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        aidl = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("META-INF/**")
    }

    signingConfigs {
        if (unifiedKeystoreFile != null) {
            create("unified") {
                storeFile = unifiedKeystoreFile
                storeType = "PKCS12"
                storePassword = System.getenv("KEYSTORE_PASS")
                keyAlias = System.getenv("KEY_ALIAS") ?: "night5449791"
                keyPassword = System.getenv("KEY_PASSWORD") ?: System.getenv("KEYSTORE_PASS")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("unified") ?: signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("unified")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.2")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-nav-android:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc08")
}
