// The probe app of docs/SOLOIST_PHONE_PLAN.md, a build of its own: Siren's build does not know it.
//   ./gradlew -p probes/soloist-phone :app:assembleRelease
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "soloist-probe"
include(":app")
