import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins { kotlin("jvm") }

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_1_8; freeCompilerArgs.addAll("-Xlambdas=class", "-Xsam-conversions=class") } }
java { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }

dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("fr.acinq.secp256k1:secp256k1-kmp-jvm:0.19.0") // la parte nativa la agrega cada app: ver Bip340
    testRuntimeOnly("fr.acinq.secp256k1:secp256k1-kmp-jni-jvm:0.19.0")
    compileOnly("org.json:json:20240303") // en el teléfono la trae Android
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation(kotlin("test"))
}
tasks.test { useJUnitPlatform(); testLogging { events("passed", "failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } }
// La versión de computadora de libsecp256k1 pide Java 21, que es con el que corren las pruebas.
configurations.testRuntimeClasspath { attributes { attribute(org.gradle.api.attributes.java.TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 21) } }
