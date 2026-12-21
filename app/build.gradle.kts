plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    signingConfigs {
        create("fixed") {
            storeFile = file("clockweather.jks")
            storePassword = "clockweather"
            keyAlias = "clockweather"
            keyPassword = "clockweather"
        }
    }
    namespace = "com.example.clockweather"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.example.clockweather"
        minSdk = 24
        targetSdk = 34
        versionCode = 130
        versionName = "2.29"
        // chỉ giữ chuỗi tiếng Việt + tiếng Anh của thư viện (bỏ ~80 ngôn ngữ không dùng)
        resourceConfigurations += listOf("vi", "en")
    }
    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("fixed")
            // Thu gọn mã: bỏ phần thư viện không dùng để app nhẹ hơn (giữ nguyên chữ ký nên vẫn cập nhật đè bình thường)
            isMinifyEnabled = true
            // bỏ ảnh/giao diện thừa của thư viện không dùng tới
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // Compose cho widget Đồng Hồ Tết viết bằng Jetpack Glance (trình biên dịch Compose khớp Kotlin 1.9.24)
    testOptions { unitTests { isIncludeAndroidResources = true } }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    // Jetpack Glance: widget Đồng Hồ Tết (sinh RemoteViews, co giãn theo kích thước ô)
    implementation("androidx.glance:glance-appwidget:1.1.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}
