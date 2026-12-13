pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // classic Xposed API (de.robv.android.xposed:api)
        maven("https://api.xposed.info/")
    }
}

rootProject.name = "RetroCutout"
include(":app")
