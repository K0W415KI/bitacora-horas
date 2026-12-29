pluginManagement { repositories { gradlePluginPortal(); mavenCentral(); google() } }
dependencyResolutionManagement { repositories { mavenCentral(); google() } }
rootProject.name = "bitacora-horas"
include(":nucleo")
include(":prueba") // la app mínima de la prueba de conexión
