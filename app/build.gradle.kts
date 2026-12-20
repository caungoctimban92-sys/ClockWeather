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
        versionCode = 127
        versionName = "2.26"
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
    testOptions { unitTests { isIncludeAndroidResources = true } }
}
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
