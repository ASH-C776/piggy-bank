pluginManagement {
    repositories {
        // 本机全局镜像（D:\Android\.gradle\init.d\mirrors.gradle）也会注入阿里云；
        // 这里显式写出是为了不依赖本机环境，换台机器也能构建
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // 本机有全局 init 脚本会往 allprojects 塞仓库；用 PREFER_SETTINGS 避免它把
    // 模式判成 FAIL_ON_PROJECT_REPOS 而直接构建失败（实测踩过）。
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        google()
        mavenCentral()
    }
}

rootProject.name = "PiggyBank"
include(":app")
