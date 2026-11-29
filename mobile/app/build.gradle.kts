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
fun keystoreProp(name: String): String =
    requireNotNull(keystoreProps.getProperty(name)) { "$name is missing in mobile/keystore.properties" }

android {
    namespace = "net.rolibrt.itp_notifier"
    compileSdk = 35

    defaultConfig {
        applicationId = "net.rolibrt.itp_notifier"
        minSdk = 26
        targetSdk = 35
        // Raise versionCode for every APK that goes on the phone:
        // Android does not install a lower versionCode over a higher one.
        versionCode = 3
        versionName = "1.2"
        // The app's languages; library texts (for example dialog buttons) follow the same list
        resourceConfigurations += listOf("en", "ro", "hu")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                // a relative storeFile is resolved from mobile/, where keystore.properties is
                storeFile = rootProject.file(keystoreProp("storeFile"))
                storePassword = keystoreProp("storePassword")
                keyAlias = keystoreProp("keyAlias")
                keyPassword = keystoreProp("keyPassword")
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
            val releaseSigning = signingConfigs.findByName("release")
            if (releaseSigning != null) {
                // With the release key, a debug APK also installs over the app on the phone
                signingConfig = releaseSigning
            } else {
                // Without the key, install debug builds beside the phone's app, never over it:
                // an update with another key forces an uninstall, which deletes the app's settings
                applicationIdSuffix = ".debug"
                versionNameSuffix = "-debug"
                logger.warn("mobile/keystore.properties not found: debug builds use the app id " +
                        "net.rolibrt.itp_notifier.debug and install beside the real app")
            }
        }
        // Device tests (androidTest) run on this build type: its own app id and the debug key, so a
        // test run never installs over, changes or uninstalls the real app and its settings, even on
        // the reminder phone. Run them with: ./gradlew connectedInstrumentedAndroidTest
        create("instrumented") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("debug")
        }
    }
    testBuildType = "instrumented"
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

// Stop a release build without the key, instead of producing an APK that cannot update the phone's app
tasks.matching { it.name == "packageRelease" }.configureEach {
    val releaseKeyPresent = hasReleaseKey // local copy: the task action must not use script state
    doFirst {
        if (!releaseKeyPresent) {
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
    androidTestImplementation(libs.espresso.intents)
    androidTestImplementation(libs.mockwebserver)
}