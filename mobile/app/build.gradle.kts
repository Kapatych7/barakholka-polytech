import java.net.URI

plugins {
    id("com.android.application")
}

val apiBaseUrl = providers.gradleProperty("apiBaseUrl")
    .orElse("http://10.0.2.2:8000/api/v1/")

android {
    namespace = "ru.mospolytech.barakholka"
    compileSdk = 36

    defaultConfig {
        applicationId = "ru.mospolytech.barakholka"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        val baseUrl = apiBaseUrl.get().trimEnd('/') + "/"
        val uri = URI(baseUrl)
        require(uri.scheme in listOf("http", "https") && uri.host != null) { "Некорректный apiBaseUrl" }
        buildConfigField("String", "API_BASE_URL", "\"$baseUrl\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.navigation:navigation-fragment-ktx:2.9.5")
    implementation("com.google.android.material:material:1.13.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("io.coil-kt:coil:2.7.0")
}
