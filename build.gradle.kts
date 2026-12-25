plugins {
    java
}

group = "io.infernalworlds"
version = providers.gradleProperty("pluginVersion").getOrElse("1.0.0")

val paperVersion: String = providers.gradleProperty("paperVersion").getOrElse("26.3.build.+")

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperVersion")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.processResources {
    filesMatching("paper-plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.jar {
    archiveFileName.set("NeedsInfernalWorld.jar")
}
