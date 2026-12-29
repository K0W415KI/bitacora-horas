import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins { id("com.android.application"); kotlin("android") }

android {
    namespace = "bitacora.prueba"
    compileSdk = 35
    defaultConfig { applicationId = "bitacora.prueba"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "0.1-prueba" }
    // Clave solo para pruebas, guardada en el repo para que una versión nueva se instale encima de la anterior.
    signingConfigs { getByName("debug") { file("prueba.keystore").takeIf { it.exists() }?.let { storeFile = it; storePassword = "android"; keyAlias = "prueba"; keyPassword = "android" } } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
    lint { abortOnError = false }
}
kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_1_8 } }

dependencies { implementation(project(":nucleo")) }
