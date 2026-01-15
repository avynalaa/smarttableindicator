plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.smarttableindicator.app"
    compileSdk = 34 // Reverted from 35 to stable version

    defaultConfig {
        applicationId = "com.smarttableindicator.app.dev"
        minSdk = 26 // CRITICAL: Reverted from 31 to match our code
        targetSdk = 34 // Reverted from 35 to stable version
        versionCode = 1
        versionName = "1.0-dev"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
        // CRITICAL: Reverted from 11 to 1.8 to match our code
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    // Core Android Libraries
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.navigation:navigation-fragment:2.7.7")
    implementation("androidx.navigation:navigation-ui:2.7.7")
    implementation("androidx.activity:activity:1.8.0") // Added for consistency

    // Room Database (Local persistence for dual-path architecture)
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion") // For Kotlin Flow support
    annotationProcessor("androidx.room:room-compiler:$roomVersion")

    // UI Libraries
    implementation("de.hdodenhof:circleimageview:3.1.0")

    // Firebase (Using BOM - Bill of Materials)
    implementation(platform("com.google.firebase:firebase-bom:33.0.0"))
    // CRITICAL: Removed "-ktx" suffix. We need the JAVA versions, not Kotlin.
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-database")
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-auth") // Added auth, we'll need it

    // Security & Background Work
    implementation("androidx.security:security-crypto:1.1.0-alpha06") // Using a stable alpha
    implementation("androidx.work:work-runtime:2.9.0")

    // Testing - Kept these for now
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}
