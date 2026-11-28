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

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "Blik"

include(
  ":app",
  ":core:ui",
  ":core:crypto",
  ":core:network",
  ":core:data",
  ":feature:auth",
  ":feature:chats",
  ":feature:people",
  ":feature:settings",
  ":feature:profile",
  ":feature:calls",
)
