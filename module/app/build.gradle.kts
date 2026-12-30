import java.util.Properties

plugins { id("com.android.application") }

// The release key stays outside the repository. Without it a release build is not signed.
val signing = Properties().apply {
    val file = rootProject.file("../private/release.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "dev.ale.mihub.coloros"
    compileSdk = 37
    compileSdkMinor = 0
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "dev.ale.mihub.coloros"
        minSdk = 35
        targetSdk = 36
        versionCode = 118
        versionName = "1.0.0-beta18"
    }
    signingConfigs {
        if (signing.containsKey("file")) create("release") {
            storeFile = rootProject.file("../private/" + signing.getProperty("file"))
            storePassword = signing.getProperty("password")
            keyAlias = signing.getProperty("alias")
            keyPassword = signing.getProperty("password")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }
    buildFeatures.buildConfig = true
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    dependenciesInfo.includeInApk = false
}

dependencies {
    compileOnly("io.github.libxposed:api:101.0.1")
    implementation("io.github.libxposed:service:101.0.0")
    testImplementation("junit:junit:4.13.2")
    // Android's own JSON classes are empty in unit tests.
    testImplementation("org.json:json:20250517")
}
