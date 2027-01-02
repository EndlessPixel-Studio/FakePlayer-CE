import java.util.zip.ZipFile

// 目录/模块名列出覆盖的 MC 版本; value 为模块内 Java 包使用的实现代号
val versionModules = linkedMapOf(
    "fakeplayer-v1_20-v1_20_1" to "v1_20_1",
    "fakeplayer-v1_20_2-v1_20_3-v1_20_4" to "v1_20_4",
    "fakeplayer-v1_20_5-v1_20_6" to "v1_20_6",
    "fakeplayer-v1_21-v1_21_0-v1_21_1" to "v1_21",
    "fakeplayer-v1_21_2-v1_21_3-v1_21_4" to "v1_21_4",
    "fakeplayer-v1_21_5" to "v1_21_5",
    "fakeplayer-v1_21_6-v1_21_7-v1_21_8" to "v1_21_6",
    "fakeplayer-v1_21_9-v1_21_10" to "v1_21_9",
    "fakeplayer-v1_21_11" to "v1_21_11",
    "fakeplayer-v26_1-v26_1_1-v26_1_2" to "v26_1",
    "fakeplayer-v26_2" to "v26_2",
    "fakeplayer-v26_3" to "v26_3",
    "fakeplayer-v26_4-v26_4_1" to "v26_4",
)

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

tasks.named<Jar>("jar") {
    enabled = false
}

dependencies {
    compileOnly(project(":fakeplayer-core"))
    compileOnly(project(":fakeplayer-api"))
    versionModules.keys.forEach { compileOnly(project(":$it")) }
}

tasks.register<Jar>("shadowJar") {
    archiveFileName.set("fakeplayer-${version}.jar")
    dependsOn(":fakeplayer-core:build")
    dependsOn(":fakeplayer-api:build")
    versionModules.keys.forEach { dependsOn(":$it:build") }

    val coreJar = project(":fakeplayer-core").tasks.named<Jar>("jar")
    from(coreJar.map { zipTree(it.archiveFile.get().asFile) })
    from(project(":fakeplayer-api").sourceSets.main.get().output)
    versionModules.keys.forEach { from(project(":$it").sourceSets.main.get().output) }

    // Include fakeplayer-dist's own resources (SPI services, etc.)
    from(sourceSets.main.get().output)

    // Include runtime dependencies (devtools + Guice) from fakeplayer-core
    val runtimeClasspath = project(":fakeplayer-core").configurations.runtimeClasspath.get()
    from(runtimeClasspath.map { if (it.isDirectory) it else zipTree(it) })

    // Handle duplicate service files from dependency JARs
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE

    doLast {
        ZipFile(archiveFile.get().asFile).use { jar ->
            check(jar.getEntry("plugin.yml") != null) { "Distribution JAR is missing plugin.yml" }
            check(jar.getEntry("velocity-plugin.json") != null) {
                "Distribution JAR is missing velocity-plugin.json"
            }
            check(jar.getEntry("bungee.yml") != null) { "Distribution JAR is missing bungee.yml" }
            val services = jar.getEntry("META-INF/services/io.github.hello09x.fakeplayer.api.spi.NMSBridge")
            check(services != null) {
                "Distribution JAR is missing the NMS bridge service descriptor"
            }
            val providers = jar.getInputStream(services).bufferedReader().useLines { lines ->
                lines.map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
            }
            val expectedProviders =
                versionModules.values
                    .map { "io.github.hello09x.fakeplayer.$it.spi.NMSBridgeImpl" }
                    .toSet()
            check(providers.toSet() == expectedProviders) {
                "Distribution JAR has an incomplete NMS bridge provider set"
            }
            providers.forEach { provider ->
                check(jar.getEntry(provider.replace('.', '/') + ".class") != null) {
                    "Distribution JAR is missing NMS bridge provider $provider"
                }
            }
        }
    }
}

tasks.named("assemble") {
    dependsOn("shadowJar")
}
