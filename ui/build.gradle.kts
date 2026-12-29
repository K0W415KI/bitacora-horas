import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Las piezas de pantalla que comparten la app y la app de prueba: colores, letra, botones y la puerta.
plugins { id("com.android.library"); kotlin("android") }

android {
    namespace = "bitacora.ui"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
    lint { abortOnError = false }
}
kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_1_8 } }
