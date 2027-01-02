pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

rootProject.name = "fakeplayer-parent"

include("fakeplayer-api")
include("fakeplayer-core")
include("fakeplayer-dist")

// 版本兼容模块统一收纳于 versions/ 目录; 目录/项目名直接列出该模块覆盖的全部 MC 版本
listOf(
    "fakeplayer-v1_20-v1_20_1",
    "fakeplayer-v1_20_2-v1_20_3-v1_20_4",
    "fakeplayer-v1_20_5-v1_20_6",
    "fakeplayer-v1_21-v1_21_0-v1_21_1",
    "fakeplayer-v1_21_2-v1_21_3-v1_21_4",
    "fakeplayer-v1_21_5",
    "fakeplayer-v1_21_6-v1_21_7-v1_21_8",
    "fakeplayer-v1_21_9-v1_21_10",
    "fakeplayer-v1_21_11",
    "fakeplayer-v26_1-v26_1_1-v26_1_2",
    "fakeplayer-v26_2",
    "fakeplayer-v26_3",
    "fakeplayer-v26_4-v26_4_1",
).forEach {
    include(":$it")
    project(":$it").projectDir = file("versions/$it")
}
