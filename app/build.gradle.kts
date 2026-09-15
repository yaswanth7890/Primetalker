

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
    id("org.jetbrains.kotlin.kapt")


}


android {
    namespace = "com.primetalker.app"
    compileSdk = 36



    defaultConfig {
        applicationId = "com.primetalker.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 6
        versionName = "2.0"
        multiDexEnabled = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions { jvmTarget = "1.8" }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/AL2.0",
                "META-INF/LGPL2.1"
            )
        }
    }
    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }

}

dependencies {
    // ---- Twilio (exactly one Voice + one Video) ----
    implementation("com.twilio:voice-android:6.7.0")
    implementation("com.twilio:video-android:7.9.1")
    implementation("com.getkeepsafe.relinker:relinker:1.4.5")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // ---- Firebase via BoM (use KTX) ----
    implementation(platform("com.google.firebase:firebase-bom:33.3.0"))
    implementation("com.google.firebase:firebase-messaging-ktx")
    implementation("com.google.firebase:firebase-analytics-ktx")

    // ---- Android core & UI ----
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.cardview:cardview:1.0.0")



    // Lifecycle + Coroutines (for lifecycleScope)
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")


    // ---- Optional (only if you really use them) ----
     implementation("com.hbb20:ccp:2.5.0")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")

    // implementation("org.jitsi.react:jitsi-meet-sdk:8.1.2")


    implementation("androidx.room:room-runtime:2.8.1")

    kapt("androidx.room:room-compiler:2.8.1")

    implementation("androidx.room:room-ktx:2.8.1")



    implementation("com.googlecode.libphonenumber:libphonenumber:8.13.17")

    implementation("androidx.work:work-runtime-ktx:2.9.0")

    implementation("de.hdodenhof:circleimageview:3.1.0")
    implementation("com.github.yalantis:ucrop:2.2.10")



    testImplementation("junit:junit:4.13.2")

}

tasks.matching {
    it.name.contains("AndroidTest")
}.configureEach {
    enabled = false
}




