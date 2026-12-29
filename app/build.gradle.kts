plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.alideniz.adtmusic"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.alideniz.adtmusic"
        minSdk = 26
        targetSdk = 35
        versionCode = 36
        versionName = "2.12.0"
        // GitHub Actions derleme numarası: uygulama içi güncelleme bununla karşılaştırır.
        buildConfigField("int", "BUILD_NUMBER", System.getenv("GITHUB_RUN_NUMBER") ?: "0")
        // Hesap ve Blend için Firebase (sunucu yok). GitHub Secrets ya da gradle.properties'ten gelir;
        // boşsa uygulama yalnızca misafir modunda çalışır. Kurulum: FIREBASE.md
        val fbKey = System.getenv("FIREBASE_API_KEY")?.ifBlank { null } ?: (project.findProperty("adt.firebase.apiKey") as String?) ?: ""
        val fbProject = System.getenv("FIREBASE_PROJECT_ID")?.ifBlank { null } ?: (project.findProperty("adt.firebase.projectId") as String?) ?: ""
        buildConfigField("String", "FIREBASE_API_KEY", "\"$fbKey\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"$fbProject\"")
        // Anında bildirim aracısının adresi (gizli değil, bkz. push/KURULUM.md). Boşsa bildirimler eski yoldan gelir.
        val pushConfig = rootProject.file("push/ayar.json").takeIf { it.exists() }?.readText().orEmpty().replace(Regex("\\s+"), " ").replace("\"", "\\\"")
        buildConfigField("String", "PUSH_CONFIG", "\"$pushConfig\"")
    }

    signingConfigs {
        create("release") {
            // Kendi anahtarını kullanmak istersen GitHub Secrets ile değiştir (README'ye bak).
            storeFile = file(System.getenv("ADT_KEYSTORE_PATH") ?: "adtmusic.jks")
            storePassword = System.getenv("ADT_KEYSTORE_PASSWORD") ?: "adtmusic123"
            keyAlias = System.getenv("ADT_KEY_ALIAS") ?: "adtmusic"
            keyPassword = System.getenv("ADT_KEY_PASSWORD") ?: "adtmusic123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.kotlin_module",
                "mozilla/public-suffix-list.txt"
            )
        }
    }
    testOptions {
        // android.jar saplamaları test sırasında hata fırlatmasın (ör. Log)
        unitTests.isReturnDefaultValues = true
        // Robolectric testleri (veritabanı, ekran görüntüleri) uygulamanın kaynaklarını kullanır
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "3g"
            // Ekran görüntüleri yavaş: yalnızca -Pshots ile üretilir
            if (!project.hasProperty("shots")) it.exclude("**/shots/**")
            it.systemProperty("roborazzi.test.record", "true")
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
        }
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.3")

    // Compose (Material kullanılmıyor: tüm bileşenler ADT tasarım diliyle sıfırdan çizildi)
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.9.0")

    // Medya
    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")
    implementation("androidx.media3:media3-database:$media3")

    // Google bildirim servisi (FCM): yalnızca uyandırma, içerik taşımaz
    implementation("com.google.firebase:firebase-messaging:25.0.0")

    // Ağ, görsel, YouTube Music
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    // Hafif akış çözücü için (NewPipe ile aynı sürüm)
    implementation("com.github.TeamNewPipe:nanojson:e9d656ddb49a412a5a0a5d5ef20ca7ef09549996")

    // Birim testleri (CI'da her derlemede çalışır)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    // Android'siz çalışan Android testleri: veritabanı ve ekran görüntüleri
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit-ktx:1.2.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.36.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.36.0")

    // Yerel veritabanı
    val room = "2.6.1"
    implementation("androidx.room:room-runtime:$room")
    implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")
}
