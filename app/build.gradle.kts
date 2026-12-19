import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.security.KeyStore
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("androidx.room")
}

android {
    namespace = "es.lapreperdespensa"
    compileSdk = 35
    // Fail closed: never produce an APK with Android's per-machine default debug key.
    // The same protected key is supplied through environment variables in CI and locally.
    val testStore = providers.environmentVariable("PREPER_TEST_STORE_FILE").orNull
        ?: error("Falta PREPER_TEST_STORE_FILE: no se generará un APK con otra firma")
    val storePasswordValue = providers.environmentVariable("PREPER_TEST_STORE_PASSWORD").orNull
        ?: error("Falta PREPER_TEST_STORE_PASSWORD: no se generará un APK con otra firma")
    val keyPasswordValue = providers.environmentVariable("PREPER_TEST_KEY_PASSWORD").orNull
        ?: error("Falta PREPER_TEST_KEY_PASSWORD: no se generará un APK con otra firma")
    val testStoreFile = file(testStore)
    require(testStoreFile.isFile) { "No existe la clave de firma: $testStoreFile" }
    val expectedCertificate = "1e36ddfa8a94519f1b97dc9a4a0c6949aa20a7870c9f6aa16c3a357d2b7535f2"
    val certificate = KeyStore.getInstance(testStoreFile, storePasswordValue.toCharArray())
        .getCertificate("preper-test")
        ?: error("Falta el alias preper-test en la clave de firma")
    val actualCertificate = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
        .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    require(actualCertificate == expectedCertificate) {
        "La clave no coincide con la firma estable de la app; no se generará un APK incompatible"
    }
    signingConfigs {
        getByName("debug") {
            storeFile = testStoreFile
            storePassword = storePasswordValue
            keyAlias = "preper-test"
            keyPassword = keyPasswordValue
        }
    }
    defaultConfig {
        applicationId = "es.lapreperdespensa"
        minSdk = 26
        targetSdk = 35
        versionCode = 8
        versionName = "0.5.0-beta"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
room { schemaDirectory("$projectDir/schemas") }

dependencies {
    val bom = platform("androidx.compose:compose-bom:2025.10.00")
    implementation(bom)
    androidTestImplementation(bom)
    // Room 2.8.5's schema parser needs the matching serialization core at test runtime.
    implementation(platform("org.jetbrains.kotlinx:kotlinx-serialization-bom:1.8.1"))
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    implementation("androidx.camera:camera-core:1.5.1")
    implementation("androidx.camera:camera-camera2:1.5.1")
    implementation("androidx.camera:camera-lifecycle:1.5.1")
    implementation("androidx.camera:camera-view:1.5.1")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-gif:3.3.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.room:room-testing:2.8.5")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
