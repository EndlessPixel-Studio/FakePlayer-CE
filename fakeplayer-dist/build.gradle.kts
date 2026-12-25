import java.util.zip.ZipFile

// 每个版本的兼容组一个模块; 同一模块通过 NMSBridgeImpl.SUPPORTS 声明其覆盖的 MC 版本
val versionModules = listOf(
    "fakeplayer-v1_20_1",
    "fakeplayer-v1_20_4",
    "fakeplayer-v1_20_6",
    "fakeplayer-v1_21",
    "fakeplayer-v1_21_4",
    "fakeplayer-v1_21_5",
    "fakeplayer-v1_21_6",
    "fakeplayer-v1_21_9",
    "fakeplayer-v1_21_11",
    "fakeplayer-v26_1",
    "fakeplayer-v26_2",
    "fakeplayer-v26_4",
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
    versionModules.forEach { compileOnly(project(":$it")) }
}

tasks.register<Jar>("shadowJar") {
    archiveFileName.set("fakeplayer-${version}.jar")
    dependsOn(":fakeplayer-core:build")
    dependsOn(":fakeplayer-api:build")
    versionModules.forEach { dependsOn(":$it:build") }

    val coreJar = project(":fakeplayer-core").tasks.named<Jar>("jar")
    from(coreJar.map { zipTree(it.archiveFile.get().asFile) })
    from(project(":fakeplayer-api").sourceSets.main.get().output)
    versionModules.forEach { from(project(":$it").sourceSets.main.get().output) }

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
            val services = jar.getEntry("META-INF/services/io.github.hello09x.fakeplayer.api.spi.NMSBridge")
            check(services != null) {
                "Distribution JAR is missing the NMS bridge service descriptor"
            }
            val providers = jar.getInputStream(services).bufferedReader().useLines { lines ->
                lines.map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
            }
            val expectedProviders =
                versionModules
                    .map { "io.github.hello09x.fakeplayer.${it.removePrefix("fakeplayer-")}.spi.NMSBridgeImpl" }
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
