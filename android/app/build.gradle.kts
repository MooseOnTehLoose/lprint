plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.mooseontehloose.zplprint"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.mooseontehloose.zplprint"
        minSdk = 30
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
