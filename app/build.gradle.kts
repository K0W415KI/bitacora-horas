import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins { id("com.android.application"); kotlin("android") }

// La clave definitiva vive fuera del repo: bitacoraFirma, en ~/.gradle/gradle.properties, es la ruta a un archivo con
// storeFile, storePassword, keyAlias y keyPassword. Sin ella, :app:assembleRelease no firma.
val firma: Properties? = (findProperty("bitacoraFirma") as String?)?.let { file(it) }?.takeIf { it.exists() }?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }

android {
    namespace = "bitacora.app"
    compileSdk = 35
    // El identificador de la app no se puede cambiar una vez publicada: confirmarlo antes de subirla a Google Play.
    defaultConfig { applicationId = "bitacora.horas"; minSdk = 26; targetSdk = 35; versionCode = 22; versionName = "0.14"; testInstrumentationRunner = "bitacora.app.EnTelefono" }
    // El debug usa la misma clave de pruebas que :prueba. Lo que se instala y se publica es el release, con la definitiva.
    signingConfigs { getByName("debug") { rootProject.file("prueba/prueba.keystore").takeIf { it.exists() }?.let { storeFile = it; storePassword = "android"; keyAlias = "prueba"; keyPassword = "android" } } }
    firma?.let { x -> signingConfigs.create("fija") { storeFile = file(x.getProperty("storeFile")); storePassword = x.getProperty("storePassword"); keyAlias = x.getProperty("keyAlias"); keyPassword = x.getProperty("keyPassword") } }
    buildTypes { getByName("release") { signingConfig = signingConfigs.findByName("fija") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
    sourceSets.getByName("androidTest").assets.srcDir("../calculo/src/test/resources/arca")
    packaging { resources.excludes += setOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/LICENSE*", "META-INF/NOTICE*") }
    lint { abortOnError = false }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxParallelForks = 3; it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2"); it.systemProperty("robolectric.dependency.repo.id", "espejo"); it.testLogging { events("passed", "failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } } } }
}
kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_1_8 } }

dependencies {
    implementation(project(":enlace"))
    implementation(project(":ui"))
    implementation("com.google.zxing:core:3.5.3") // dibujar y leer códigos QR
    implementation("fr.acinq.secp256k1:secp256k1-kmp-jni-android:0.19.0") // libsecp256k1, para la firma del buzón
    androidTestImplementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0") // un buzón de mentira
    testImplementation("org.robolectric:robolectric:4.14.1")
}
