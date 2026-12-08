import groovy.json.JsonOutput
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Instant

plugins {
    alias(libs.plugins.kotlin) apply false
    alias(libs.plugins.kotlinx.serialization) apply false
    id("me.modmuss50.mod-publish-plugin")
}

val modTargets = project(":mod").subprojects
val paperTargets = project(":paper").subprojects

configureMagneticGithubRelease()

tasks {
    register("testFast") {
        group = "verification"
        description = "Run JVM tests for the shared module and every mod target"
        dependsOn(":common:test")
        dependsOn(modTargets.map { "${it.path}:test" })
    }

    register("testGameLatest") {
        group = "verification"
        description = "Run headless gameplay tests on the latest Fabric and NeoForge targets"
        dependsOn(modTargets.filter { it.findProperty("vers.gameTests") == "true" }.map { "${it.path}:runGameTest" })
    }

    register("testGamePaper") {
        group = "verification"
        description = "Run headless Paper and Folia gameplay tests for every Paper target"
        dependsOn(paperTargets.map { "${it.path}:runGameTest" })
    }

    register("testAll") {
        group = "verification"
        description = "Build every platform and run all automated test layers"
        dependsOn(":common:build")
        dependsOn((modTargets + paperTargets).map { "${it.path}:build" })
        dependsOn("testGameLatest", "testGamePaper")
    }

    register("releaseAllPlatforms") {
        group = "publishing"
        description = "Publish every target to one GitHub release, Modrinth, CurseForge and Maven"
        dependsOn((modTargets + paperTargets).map { "${it.path}:release" })
    }

    register("postUpdate") {
        group = "publishing"
        description = "Announce the release in Discord"

        val webhookUrl = providers.environmentVariable("DISCORD_WEBHOOK")
        val roleId = providers.environmentVariable("DISCORD_ROLE_ID")
        val changelog = rootProject.file("changelog.md")
        val title = "v$featureVersion of ${rootProject.name} released!"
        val notifierName = "${rootProject.name} Release Notifier"
        val modVersions = modTargets.flatMap { it.supportedMcVersions }.distinct().joinToString()
        val paperVersions = paperTargets.flatMap { it.supportedMcVersions }.distinct().joinToString()
        onlyIf("DISCORD_WEBHOOK and DISCORD_ROLE_ID are set") { webhookUrl.isPresent && roleId.isPresent }

        doLast {
            fun field(name: String, value: String, inline: Boolean) =
                mapOf("name" to name, "value" to value, "inline" to inline)

            val embed = mapOf(
                "title" to title,
                "description" to "# Changelog\n${changelog.readText()}",
                "timestamp" to Instant.now().toString(),
                "color" to 0xff0080,
                "fields" to listOf(
                    field("Fabric & NeoForge versions", modVersions, false),
                    field("Paper versions", paperVersions, false),
                    field("Supported loaders", "Fabric, Quilt, NeoForge, Paper, Folia, PurPur", false),
                    field("Modrinth", "https://modrinth.com/mod/magnetic", true),
                    field("CurseForge", "https://www.curseforge.com/minecraft/mc-mods/magnetic-telekinesis", true),
                    field("GitHub", "https://github.com/${Magnetic.GITHUB_REPO}", true)
                )
            )
            val message = mapOf(
                "username" to notifierName,
                "avatar_url" to "https://raw.githubusercontent.com/${Magnetic.GITHUB_REPO}/master/mod/src/main/resources/assets/magnetic/icon.png",
                "content" to "<@&${roleId.get()}>",
                "embeds" to listOf(embed)
            )

            HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(webhookUrl.get()))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(JsonOutput.toJson(message)))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            )
        }
    }
}
