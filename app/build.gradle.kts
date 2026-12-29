import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins { id("com.android.application"); kotlin("android") }

android {
    namespace = "bitacora.app"
    compileSdk = 35
    // El identificador de la app no se puede cambiar una vez publicada: confirmarlo antes de subirla a Google Play.
    defaultConfig { applicationId = "bitacora.horas"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "0.1" }
    // Misma clave de pruebas que :prueba. La versión para publicar se firma con otra, que no va al repo.
    signingConfigs { getByName("debug") { rootProject.file("prueba/prueba.keystore").takeIf { it.exists() }?.let { storeFile = it; storePassword = "android"; keyAlias = "prueba"; keyPassword = "android" } } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
    lint { abortOnError = false }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2"); it.systemProperty("robolectric.dependency.repo.id", "espejo"); it.testLogging { events("passed", "failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } } } }
}
kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_1_8 } }

dependencies {
    implementation(project(":calculo"))
    implementation(project(":ui"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
