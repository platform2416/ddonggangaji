import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// local.properties 또는 환경변수에서 값을 읽습니다.
// GitHub Actions 에서는 Secrets 가 환경변수로 들어옵니다.
val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { localProperties.load(it) }
}

fun secret(name: String): String =
    (System.getenv(name) ?: localProperties.getProperty(name) ?: "")
        .trim()
        .replace("\"", "")

// 카카오 로컬 검색용 REST API 키 (없으면 빈 문자열 -> 앱은 지도 안내로 대체)
val kakaoRestApiKey: String = secret("KAKAO_REST_API_KEY")

// 릴리스 서명 키 (없으면 서명하지 않은 AAB 로 빌드 -> 플레이 스토어 업로드 전 서명 필요)
val releaseKeystorePath: String = secret("RELEASE_KEYSTORE_PATH")
val releaseKeystorePassword: String = secret("RELEASE_KEYSTORE_PASSWORD")
val releaseKeyAlias: String = secret("RELEASE_KEY_ALIAS")
val releaseKeyPassword: String = secret("RELEASE_KEY_PASSWORD")
val hasReleaseKeystore: Boolean =
    releaseKeystorePath.isNotBlank() && rootProject.file(releaseKeystorePath).exists()

android {
    namespace = "com.ddonggangaji.voicecall"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ddonggangaji.voicecall"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        buildConfigField("String", "KAKAO_REST_API_KEY", "\"$kakaoRestApiKey\"")
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(releaseKeystorePath)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            isMinifyEnabled = false
            isDebuggable = true
        }
        getByName("release") {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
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
        buildConfig = true
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
