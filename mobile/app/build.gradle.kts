import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Release signing. mobile/keystore.properties (not in git) points to the keystore and holds its
// passwords. Every APK that goes on the reminder phone must be signed with this same key: with
// another key Android refuses the update, the old app must be uninstalled, and its settings are lost.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}
val hasReleaseKey = keystorePropsFile.exists()

android {
    namespace = "net.rolibrt.itp_notifier"
    compileSdk = 35

    defaultConfig {
        applicationId = "net.rolibrt.itp_notifier"
        minSdk = 26
        targetSdk = 35
        // Raise versionCode for every APK that goes on the phone:
        // Android does not install a lower versionCode over a higher one.
        versionCode = 2
        versionName = "1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            // With the release key, a debug APK also installs over the app on the phone
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

// Stop a release build without the key, instead of producing an APK that cannot update the phone's app
tasks.matching { it.name == "packageRelease" }.configureEach {
    doFirst {
        if (!hasReleaseKey) {
            throw GradleException("mobile/keystore.properties is missing: the release APK must be signed " +
                    "with the app's release key (see README, 'Mobile release build').")
        }
    }
}

dependencies {
    implementation(libs.okhttp)
    implementation(libs.recyclerview)
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    implementation(libs.org.projectlombok.lombok)
    implementation(libs.swiperefreshlayout)
    annotationProcessor(libs.org.projectlombok.lombok)
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}