import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 잔디 웹훅 URL과 ImgBB 키를 앱에 미리 넣는다. local.properties에 값이 있으면 그것을 쓴다.
// (여러 사람이 쓸 때 각자 폰에서 따로 입력하지 않아도 되도록)
//   jandi.webhook=https://wh.jandi.com/connect-api/webhook/...
//   imgbb.key=xxxxxxxx
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun localProp(name: String, default: String = "") =
    "\"" + (localProps.getProperty(name) ?: default).trim() + "\""

android {
    namespace = "com.tompark.evcharge"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tompark.evcharge"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "0.3.0"

        buildConfigField("String", "DEFAULT_WEBHOOK", localProp(
            "jandi.webhook",
            // 잔디 "전기차 충전 기록" 토픽의 Incoming Webhook (공개 저장소라 비워 둠: local.properties에 넣을 것)
            "",
        ))
        buildConfigField("String", "DEFAULT_IMGBB_KEY", localProp(
            "imgbb.key",
            // 사진 업로드용 ImgBB API 키 (공개 저장소라 비워 둠: local.properties에 넣을 것)
            "",
        ))
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // 개인/사내 배포용: 별도 서명키 없이 debug 키로 서명한다.
            signingConfig = signingConfigs.getByName("debug")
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
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")
    // 사진 속 숫자 인식 (기기 안에서 동작, 인터넷 불필요)
    implementation("com.google.mlkit:text-recognition:16.0.1")

    testImplementation("junit:junit:4.13.2")
}
