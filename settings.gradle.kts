// Orden pensado para un entorno donde Maven Central contesta 429 seguido: primero el repositorio
// de Google, solo para sus grupos; después el espejo de Maven Central que mantiene Google; y al
// final los originales. Un 429 corta la búsqueda, así que el orden importa.
pluginManagement { repositories {
    google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
    maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/"); name = "EspejoDeMavenCentral" }
    gradlePluginPortal(); mavenCentral()
} }
dependencyResolutionManagement { repositories {
    google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
    maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/"); name = "EspejoDeMavenCentral" }
    mavenCentral()
} }
rootProject.name = "bitacora-horas"
include(":nucleo")
include(":calculo") // cálculo del mes, escala y libro de registros; sin pantallas
include(":enlace") // vinculación, cifrado y sincronización; sin pantallas
include(":ui") // piezas de pantalla compartidas
include(":app") // la app: por ahora, la pantalla de quien trabaja
include(":prueba") // la app mínima de la prueba de conexión
