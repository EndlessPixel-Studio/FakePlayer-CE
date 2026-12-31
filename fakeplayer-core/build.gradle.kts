plugins {
    id("pmd")
    id("com.github.spotbugs")
}

pmd {
    toolVersion = "7.27.0"
    ruleSetConfig = rootProject.resources.text.fromFile(rootProject.file("config/pmd/ruleset.xml"))
}

spotbugs {
    excludeFilter.set(rootProject.file("config/spotbugs/exclude-filter.xml"))
}

tasks.withType<Pmd>().configureEach {
    // 初始接入阶段不阻断构建, 仅生成报告; 后续视情况改为 false 作为门禁
    ignoreFailures = true
    reports {
        html.required.set(true)
        xml.required.set(true)
    }
}

tasks.withType<com.github.spotbugs.snom.SpotBugsTask>().configureEach {
    // 初始接入阶段不阻断构建, 仅生成报告
    ignoreFailures = true
    reports.maybeCreate("html").required.set(true)
    reports.maybeCreate("xml").required.set(true)
}

dependencies {
    compileOnly(project(":fakeplayer-api"))
    compileOnly("io.papermc.paper:paper-api:1.21-R0.1-SNAPSHOT")
    compileOnly("org.jetbrains:annotations:26.1.0")
    
    // devtools libraries
    implementation("com.github.tanyaofei.devtools:devtools-core:0.1.7-SNAPSHOT")
    implementation("com.github.tanyaofei.devtools:devtools-command:0.1.7-SNAPSHOT")
    implementation("com.github.tanyaofei.devtools:devtools-database:0.1.7-SNAPSHOT")
    
    // 可选依赖: 只在对应功能开启时下载到 plugins/FakePlayer-CE/libs, 不随 jar 分发
    compileOnly("io.undertow:undertow-core:2.4.4.Final")
    compileOnly("com.mysql:mysql-connector-j:26.10.0")

    // 复合插件: 代理端入口只在代理运行时加载, API 由 Velocity / BungeeCord 提供
    // velocity-api 4.4.1 的 BOM 会把 Adventure 5.2.0 带入编译类路径, 与下面 shade 的 4.17.0 不一致,
    // 会导致编译期与运行期方法签名不匹配 (NoSuchMethodError), 因此排除其传递的 Adventure。
    compileOnly("com.velocitypowered:velocity-api:4.4.1") {
        exclude(group = "net.kyori")
    }
    compileOnly("net.md-5:bungeecord-api:1.21-R0.4")

    // CommandAPI for command handling
    // 12.1.0 adds Minecraft 26.3 support (required for the 26.3-26.4.1 compatibility module)
    compileOnly("dev.jorel:commandapi-paper-core:12.1.0")
    
    // Adventure API for text components.
    // Shaded (implementation) so the plugin carries its own adventure copy: Leaf/Paper do not
    // expose the server's adventure to plugin classloaders, which caused devtools (which still
    // references net.kyori.adventure.translation.* and the removed UTF8ResourceBundleControl) to
    // fail with NoClassDefFoundError on newer servers (e.g. Leaf 26.2).
    implementation("net.kyori:adventure-api:4.17.0")
    implementation("net.kyori:adventure-text-minimessage:4.17.0")
    
    // Vault: soft dependency, only loaded through reflection when enabled
    compileOnly("com.github.MilkBowl:VaultAPI:1.7")

    // Other dependencies
    compileOnly("commons-io:commons-io:2.22.0")
    compileOnly("com.github.lishid:openinv:4.1.8")
    // PlaceholderAPI: 官方仓库 (repo.helpch.at) 为单点且故障频繁, 直接使用 vendors 的 jar。
    // 升级时到 github.com/PlaceholderAPI/PlaceholderAPI/releases 下载替换 libs/ 下的文件
    compileOnly(files("libs/placeholderapi-2.12.3.jar"))

    // 单元测试: compileOnly 依赖不会进入 testCompileClasspath,
    // 而测试引用了 fakeplayer-api 的 spi 类与 Bukkit API, 这里显式补进测试编译/运行 classpath
    testImplementation(project(":fakeplayer-api"))
    testImplementation("io.papermc.paper:paper-api:1.21-R0.1-SNAPSHOT")
    testImplementation("dev.jorel:commandapi-paper-core:12.1.0")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core:5.25.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// 全部消息文件的 key 必须完全一致；新增文案漏翻译或写成 \uXXXX 转义时直接让构建失败。
val verifyMessageKeys by tasks.registering {
    group = "verification"
    description =
        "Ensure every message/*.properties bundle declares the same keys and contains no \\uXXXX escapes"
    val messageDir = layout.projectDirectory.dir("src/main/resources/message")
    inputs.dir(messageDir)

    doLast {
        val files = messageDir.asFileTree.matching { include("message*.properties") }.files
            .sortedBy { it.name }
        require(files.isNotEmpty()) { "No message bundles found in $messageDir" }

        // 语言包统一用 UTF-8 原文, 保证 GitHub 与编辑器里能直接阅读; 转义只会在 PR diff 里制造噪音。
        val unicodeEscape = Regex("""\\u[0-9A-Fa-f]{4}""")
        for (file in files) {
            val escapedLines =
                file.readLines(Charsets.UTF_8)
                    .mapIndexedNotNull { index, line ->
                        if (unicodeEscape.containsMatchIn(line)) index + 1 else null
                    }
            check(escapedLines.isEmpty()) {
                "${file.name} contains \\uXXXX escapes at lines $escapedLines; write UTF-8 text directly"
            }
        }

        // 消息按 MessageFormat 解析: 占位符只能是 {n}, 字面单引号必须双写
        val printfPlaceholder = Regex("""%[0-9$.*+\-]*[sdfxX]""")
        val loneQuote = Regex("""(?<!')'(?!')""")
        val placeholder = Regex("""\{(\d+)(?:,[^}]*)?\}""")
        fun values(file: java.io.File): Map<String, String> =
            file.readLines(Charsets.UTF_8)
                .map { it.trimEnd() }
                .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains('=') }
                .associate { it.substringBefore('=').trim() to it.substringAfter('=') }

        val basePlaceholders =
            values(files.first { it.name == "message.properties" }).mapValues { (_, value) ->
                placeholder.findAll(value).map { it.groupValues[1] }.toSet()
            }
        for (file in files) {
            for ((key, value) in values(file)) {
                check(!printfPlaceholder.containsMatchIn(value)) {
                    "${file.name} $key uses printf placeholders; write {0}-style MessageFormat placeholders"
                }
                check(!loneQuote.containsMatchIn(value) && value.count { it == '\'' } % 2 == 0) {
                    "${file.name} $key has a literal single quote; write '' for MessageFormat"
                }
                val actual = placeholder.findAll(value).map { it.groupValues[1] }.toSet()
                val expected = basePlaceholders[key]
                check(expected == null || actual == expected) {
                    "${file.name} $key placeholders $actual differ from base $expected"
                }
            }
        }

        fun keys(file: java.io.File): Set<String> =
            file.readLines(Charsets.UTF_8)
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains('=') }
                .map { it.substringBefore('=').trim() }
                .toSet()

        val baseline = keys(files.first { it.name == "message.properties" })
        require(baseline.isNotEmpty()) { "Base message bundle has no keys" }
        for (file in files.drop(1)) {
            val actual = keys(file)
            val missing = baseline - actual
            val extra = actual - baseline
            check(missing.isEmpty() && extra.isEmpty()) {
                "${file.name} differs from message.properties: missing=$missing, extra=$extra"
            }
        }
    }
}

tasks.named("check") { dependsOn(verifyMessageKeys) }

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // ByteBuddy 尚未正式识别 Java 25 的 class 文件版本, 需要实验开关才能 mock 主代码的类
    jvmArgs("-Dnet.bytebuddy.experimental=true")
}

val pluginRevision: String = version.toString()

// 构建标识 commit 短号: CI 优先用 GITHUB_SHA (checkout 一定是触发构建的提交),
// 否则读本地 git HEAD; 两者都拿不到 (例如直接下发不含 .git 的源码包) 时回退 unknown。
fun resolveCommit(): String {
    System.getenv("GITHUB_SHA")
        ?.takeIf { it.isNotBlank() }
        ?.let { return it.take(7) }
    return try {
        val process =
            ProcessBuilder("git", "rev-parse", "--short=7", "HEAD")
                .directory(rootProject.projectDir)
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().readText().trim()
        process.waitFor()
        if (process.exitValue() == 0 && output.isNotBlank()) output else "unknown"
    } catch (ignored: Exception) {
        "unknown"
    }
}

val pluginCommit: String = resolveCommit()

tasks.named<ProcessResources>("processResources") {
    inputs.property("revision", pluginRevision)
    inputs.property("commit", pluginCommit)
    filesMatching("plugin.yml") {
        expand(inputs.properties)
    }
    filesMatching("velocity-plugin.json") {
        expand(inputs.properties)
    }
    filesMatching("bungee.yml") {
        expand(inputs.properties)
    }
    filesMatching("build-info.properties") {
        expand(inputs.properties)
    }
}
