plugins {
    `java-library`
}

group = "dev.sacdj.scci"
version = "0.1.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.2.build.60-beta")
    // SCDCC (Combat Disable/Cooldown Core) - optional shared component, see
    // combat-disable-core-plugin. compileOnly + never bundled/shaded: at
    // runtime this plugin looks the API up via Bukkit's ServicesManager
    // (null-safe) rather than a hard classpath dependency, so it still
    // works completely standalone if SCDCC isn't installed. Manual,
    // build-order-dependent local jar reference (not a real published
    // artifact yet) - build combat-disable-core-plugin first.
    compileOnly(files("../combat-disable-core-plugin/build/libs/combat-disable-core-plugin-0.1.0.jar"))
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.processResources {
    val props = mapOf("version" to version)
    inputs.properties(props)
    filesMatching("plugin.yml") {
        expand(props)
    }
}
