import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins { id("com.android.application"); kotlin("android") }

android {
    namespace = "bitacora.prueba"
    compileSdk = 35
    defaultConfig { applicationId = "bitacora.prueba"; minSdk = 26; targetSdk = 35; versionCode = 2; versionName = "0.2-prueba" }
    // Clave solo para pruebas, guardada en el repo para que una versión nueva se instale encima de la anterior.
    signingConfigs { getByName("debug") { file("prueba.keystore").takeIf { it.exists() }?.let { storeFile = it; storePassword = "android"; keyAlias = "prueba"; keyPassword = "android" } } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
    lint { abortOnError = false }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2"); it.systemProperty("robolectric.dependency.repo.id", "espejo"); it.testLogging { events("passed", "failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } } } }
}
kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_1_8 } }

dependencies {
    implementation(project(":nucleo"))
    implementation(project(":ui"))
    // Solo para las pruebas en computadora: un Android simulado. No entra en el APK.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
