import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins { kotlin("jvm") }

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_1_8; freeCompilerArgs.addAll("-Xlambdas=class", "-Xsam-conversions=class") } }
java { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }

dependencies {
    api(project(":nucleo")); api(project(":calculo"))
    implementation("com.google.crypto.tink:tink-android:1.24.0")
    compileOnly("org.json:json:20240303") // en el teléfono la trae Android
    testImplementation("org.json:json:20240303")
    testImplementation(kotlin("test"))
}
tasks.test { useJUnitPlatform(); testLogging { events("passed", "failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } }
