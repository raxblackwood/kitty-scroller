plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.antiscroller.kitty"
    compileSdk = 36

    val targetAppId = project.findProperty("appId") as? String ?: "com.clawse.app"
    val targetAppName = project.findProperty("appName") as? String ?: "Clawse"

    defaultConfig {
        applicationId = targetAppId
        manifestPlaceholders["appName"] = targetAppName
        minSdk = 26
        targetSdk = 36
        versionCode = 100
        versionName = "1.0.100"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Cloudflare Worker that relays guardian alerts as push notifications (see /worker)
        buildConfigField("String", "GUARDIAN_RELAY_URL", "\"https://clawback-guardian.hussrun.workers.dev\"")
    }

    signingConfigs {
        create("release") {
            val keystoreFile = file("../keystore/release.jks")
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = "antiscroller123"
                keyAlias = "antiscroller"
                keyPassword = "antiscroller123"
            }
        }
    }

    buildTypes {
        debug {
            // Same key as release so adb install -r keeps PIN and data across iterations
            signingConfig = signingConfigs.getByName("release")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        viewBinding = true
        buildConfig = true
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        jniLibs {
            excludes += "**/libdatastore_shared_counter.so"
        }
    }
}

tasks.matching { it.name == "bundleRelease" }.configureEach {
    doLast {
        val outName = "${android.defaultConfig.manifestPlaceholders["appName"] ?: "Clawse"}-v${android.defaultConfig.versionName}-release.aab"
        copy {
            from(layout.buildDirectory.file("outputs/bundle/release/app-release.aab"))
            into(rootProject.layout.projectDirectory.dir("dist"))
            rename { outName }
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("com.android.billingclient:billing-ktx:8.0.0")
    implementation("com.google.android.play:app-update-ktx:2.1.0")
    implementation("com.google.android.gms:play-services-ads:23.6.0")
    // Ed25519 verify for offline promo keys (platform Ed25519 needs API 33, minSdk is 26)
    implementation("org.bouncycastle:bcprov-jdk18on:1.80")
    implementation(platform("com.google.firebase:firebase-bom:34.10.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-messaging")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    testImplementation("junit:junit:4.13.2")
}
