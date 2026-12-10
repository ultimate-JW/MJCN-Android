import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// 로컬 전용 설정 (git 제외): 디버그 서버 주소, 릴리스 서명 키
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "com.ultimatejw.mjcn"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ultimatejw.mjcn"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // 서버 주소는 한 곳에서만 관리 (NetworkModule·TokenRefreshAuthenticator 공용)
        buildConfigField("String", "BASE_URL", "\"http://3.34.185.127:8000/\"")
    }

    // 릴리스 서명: local.properties 에 아래 4개가 있으면 사용 (키 파일·비밀번호는 커밋 금지)
    //   mjcn.release.storeFile=C:/path/mjcn-release.jks
    //   mjcn.release.storePassword=...   mjcn.release.keyAlias=...   mjcn.release.keyPassword=...
    val releaseStore = localProps.getProperty("mjcn.release.storeFile")
    signingConfigs {
        if (releaseStore != null) {
            create("release") {
                storeFile = file(releaseStore)
                storePassword = localProps.getProperty("mjcn.release.storePassword")
                keyAlias = localProps.getProperty("mjcn.release.keyAlias")
                keyPassword = localProps.getProperty("mjcn.release.keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // 로컬 서버로 테스트할 때: local.properties 에 mjcn.debugBaseUrl=http://127.0.0.1:8000/ (+ adb reverse tcp:8000 tcp:8000)
            localProps.getProperty("mjcn.debugBaseUrl")?.let {
                buildConfigField("String", "BASE_URL", "\"$it\"")
            }
        }
        release {
            // 시연 서버가 바뀌면 local.properties 에 mjcn.releaseBaseUrl=... (HTTP 면 network_security_config 도메인 허용 필요)
            localProps.getProperty("mjcn.releaseBaseUrl")?.let {
                buildConfigField("String", "BASE_URL", "\"$it\"")
            }
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }

    buildFeatures {
        dataBinding = true
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    // AndroidX Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.fragment.ktx)

    // Material
    implementation(libs.material)

    // Lifecycle
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Navigation
    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.navigation.ui.ktx)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // Retrofit
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp.logging.interceptor)

    // Glide
    implementation(libs.glide)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    // SwipeRefreshLayout
    implementation(libs.androidx.swiperefreshlayout)

    // Lottie
    implementation(libs.lottie)

    // Test
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
