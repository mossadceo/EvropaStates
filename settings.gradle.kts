pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        maven {
            name = "papermc"
            url = uri("https://repo.papermc.io/repository/maven-public/")
        }
        maven {
            name = "enginehub"
            url = uri("https://maven.enginehub.org/repo/")
        }
        maven {
            name = "scarsz"
            url = uri("https://nexus.scarsz.me/content/groups/public/")
        }
        maven {
            name = "bluecolored"
            url = uri("https://repo.bluecolored.de/releases")
        }
        maven {
            name = "jitpack"
            url = uri("https://jitpack.io")
        }
    }
}

rootProject.name = "EvropaStates"
