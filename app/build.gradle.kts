plugins {
    id("com.android.application")
}

android {
    namespace = "com.example.flappyclone"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.flappyclone"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

configurations.all {
    // kotlinx-coroutines-core-jvm:1.6.4 (via lifecycle-runtime-ktx) pulls
    // kotlin-stdlib-jdk7/jdk8:1.6.21, but kotlin-stdlib resolves to 1.8.22,
    // which already merged those classes -> duplicate-class failure.
    // Align all three artifacts on 1.8.22.
    resolutionStrategy {
        force("org.jetbrains.kotlin:kotlin-stdlib:1.8.22")
        force("org.jetbrains.kotlin:kotlin-stdlib-jdk7:1.8.22")
        force("org.jetbrains.kotlin:kotlin-stdlib-jdk8:1.8.22")
    }
}

dependencies {
    // Pure-Java project: core-ktx is unused.
    implementation("androidx.appcompat:appcompat:1.7.0")
}
