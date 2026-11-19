import groovy.json.JsonSlurper

pluginManagement {
    repositories {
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
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://delivery-platform.broadpeak.tv/android/repository/all")
    }
}

rootProject.name = "pause-ads"
include(":app")

// The SIMID controller is fetched at the git ref pinned in controller.json,
// into .deps/simid-controller (git-ignored), and built as the :controller module.
val pin = JsonSlurper().parse(file("controller.json")) as Map<*, *>
val controllerRef = pin["ref"] as String
val controllerDir = file(".deps/simid-controller")
val controllerStamp = File(controllerDir, ".ref")
if (!controllerStamp.exists() || controllerStamp.readText().trim() != controllerRef) {
    fun git(vararg args: String) {
        val exit = ProcessBuilder("git", *args).directory(controllerDir).inheritIO().start().waitFor()
        check(exit == 0) { "git ${args.joinToString(" ")} failed" }
    }
    println("[setup] Fetching SIMID controller $controllerRef")
    controllerDir.mkdirs()
    if (!File(controllerDir, ".git").exists()) {
        git("init", "-q")
        git("remote", "add", "origin", pin["repository"] as String)
    }
    git("fetch", "--depth", "1", "origin", controllerRef)
    git("checkout", "-q", "--force", "FETCH_HEAD")
    controllerStamp.writeText(controllerRef)
}
include(":controller")
project(":controller").projectDir = File(controllerDir, "android/controller")
