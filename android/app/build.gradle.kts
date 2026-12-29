import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// 版本号单一事实源：三段数字，versionCode 用公式算，与 app 端 UpdateInfo.parseVersionCode 逐字一致。
// ⚠️ 公式改动必须同步 update/UpdateRules.kt 的 parseVersionCode，否则"谁更新"会判反。
val appVersionName = "2.0.12"
val appVersionCode = appVersionName.split(".")
    .map { it.toIntOrNull() ?: 0 }
    .let { it.getOrElse(0) { 0 } * 10000 + it.getOrElse(1) { 0 } * 100 + it.getOrElse(2) { 0 } }

// 发布签名配置放在 android/keystore.properties（不入库，参考 .gitignore）；
// 缺失时 release 退回未签名，仅影响本地打正式包的机子。
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) FileInputStream(keystorePropsFile).use { load(it) }
}

android {
    namespace = "com.piggybank.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.piggybank.app"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        // 与 FPK 包的 appname/版本体系无关：安卓是独立 APK，单独立版本号
        // 正式包 = 2.0.12；调试包只在 versionName 带 -mNN 后缀给人看，versionCode 与正式包相同
        versionName = appVersionName
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            versionNameSuffix = "-m29"
            // 自动更新前提：发出的包与已装应用同签名。debug/release 统一用 release 证书，
            // 否则手机上的 debug 包无法被 Release 里的正式包覆盖安装（报"应用未安装"）。
            if (keystorePropsFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
        release {
            if (keystorePropsFile.exists()) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.okhttp)

    // 版本规则单测（纯 Kotlin，不依赖 Android 运行时）
    testImplementation("junit:junit:4.13.2")
}
