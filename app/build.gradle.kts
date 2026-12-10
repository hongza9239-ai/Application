plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// CI ส่งค่าเหล่านี้มาทาง environment (ดู .github/workflows/release.yml)
val storeVersionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
val storeVersionName = System.getenv("VERSION_NAME") ?: "1.0.0"
// ลิงก์ Google Sheet (เผยแพร่เป็น CSV) ถ้าไม่ส่ง CATALOG_URL มาจาก CI จะใช้ค่านี้ (ค่าว่างจาก CI ก็ใช้ค่านี้)
// เปลี่ยนในแอปได้ที่ Settings → Catalog โดยไม่ต้อง build ใหม่
val defaultCatalogUrl =
    "https://docs.google.com/spreadsheets/d/e/2PACX-1vQBqGgsnR_uqoaqx1hskYyDY2plXQL9eP7ybpYNcX-OJ4bR8gyI9RHSCT_F9NiYFYZycnAwRcvNiQ8Y/pub?output=csv"
val catalogUrl = System.getenv("CATALOG_URL")?.takeIf { it.isNotBlank() } ?: defaultCatalogUrl
val keystorePath: String? = System.getenv("KEYSTORE_PATH")

android {
    // namespace = ชื่อแพ็กเกจของโค้ด (ไม่ต้องเปลี่ยน)
    namespace = "com.example.application"
    compileSdk = 34

    defaultConfig {
        // applicationId = ตัวตนของแอปบนมือถือ เปลี่ยนเป็นชื่อของคุณได้ "ก่อนปล่อยเวอร์ชันแรก" เท่านั้น
        // เปลี่ยนทีหลัง = มือถือมองเป็นคนละแอป อัปเดตทับไม่ได้
        applicationId = "com.example.application"
        minSdk = 26
        targetSdk = 34
        versionCode = storeVersionCode
        versionName = storeVersionName
        buildConfigField("String", "CATALOG_URL", "\"$catalogUrl\"")
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // ถ้าไม่มี keystore (build ในเครื่องเฉย ๆ) จะเซ็นด้วย debug key — ห้ามเอาไฟล์นั้นไปแจก
            signingConfig = if (keystorePath != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("androidx.work:work-runtime-ktx:2.9.0")
}
