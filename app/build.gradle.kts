import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.riesgosra.app"
    compileSdk = 34

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "com.example.ra_app"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        val riesgosApiUrl = providers.gradleProperty("riesgosApiUrl")
            .getOrElse("http://127.0.0.1:3000/")
        require(riesgosApiUrl.endsWith("/") && !riesgosApiUrl.contains('"'))
        buildConfigField("String", "RIESGOS_API_URL", "\"$riesgosApiUrl\"")
        // La credencial de Gemini permanece en el servidor compartido.
        val analisisApiUrl = providers.gradleProperty("analisisApiUrl")
            .getOrElse("")
        if (analisisApiUrl.isNotEmpty()) {
            require(analisisApiUrl.endsWith("/") &&
                analisisApiUrl.none { it == '"' || it == '\\' || it.isISOControl() })
            val direccionAnalisis = URI(analisisApiUrl)
            require(direccionAnalisis.scheme in listOf("https", "http") &&
                !direccionAnalisis.host.isNullOrBlank() && direccionAnalisis.rawUserInfo == null &&
                direccionAnalisis.rawQuery == null && direccionAnalisis.rawFragment == null)
        }
        buildConfigField("String", "ANALISIS_API_URL", groovy.json.JsonOutput.toJson(analisisApiUrl))

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // Mantener la práctica separada de la aplicación instalada en el dispositivo.
            applicationIdSuffix = ".practica"
            versionNameSuffix = "-practica"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
}

dependencies {
    testImplementation(libs.junit)
    "testDebugImplementation"("org.robolectric:robolectric:4.14.1")
    testImplementation("org.json:json:20240303")

    // CAMERA X - RUTA SEGURA
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.google.arcore)
    implementation(libs.mlkit.text)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.zxing.embedded)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.activity.ktx)

    // Base de Datos (Room)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Navegación
    implementation(libs.androidx.navigation.fragment)
    implementation(libs.androidx.navigation.ui)
}
