@file:Suppress("SpellCheckingInspection", "UnstableApiUsage")

import dev.isxander.mtk.accessx.AccessFormat
import me.modmuss50.mpp.platforms.modrinth.ModrinthEnvironment
import net.fabricmc.loom.api.LoomGradleExtensionAPI
import net.fabricmc.loom.api.fabricapi.FabricApiExtension
import net.neoforged.moddevgradle.dsl.NeoForgeExtension
import org.slf4j.event.Level

plugins {
    alias(libs.plugins.kotlin)
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.loom) apply false
    alias(libs.plugins.moddev) apply false
    alias(libs.plugins.mtk.propapply)
    alias(libs.plugins.mtk.commonconf)
    alias(libs.plugins.mtk.accessx)
    id("me.modmuss50.mod-publish-plugin")
    `maven-publish`
}

val platform = property("modstitch.platform").toString()
val isFabric = platform.startsWith("fabric-loom")
val remap = platform == "fabric-loom-remap"
val loader = if (isFabric) "fabric" else "neoforge"
val mcVersion = property("vers.mcVersion").toString()
val mcVersionName = property("vers.versionName").toString()
val gameTests = findProperty("vers.gameTests") == "true"
val yaclOptional = findProperty("vers.deps.yaclOptional") == "true"
val generatedResources = rootProject.layout.projectDirectory.dir("mod/generated/$mcVersionName")
val classTweaker = rootProject.layout.projectDirectory.file("mod/src/main/resources/magnetic.classtweaker")
useMagneticVersion(loader)

val fabricLoader = libs.versions.fabric.loader.get()
val fabricLanguageKotlin = "${libs.versions.fabric.language.kotlin.get()}${libs.versions.kotlin.get()}"

fun dep(id: String): String? = findProperty("vers.deps.$id")?.toString()

val bundledCommon = configurations.create("bundledCommon") {
    isTransitive = false
}
configurations.compileOnly { extendsFrom(bundledCommon) }
configurations.runtimeClasspath { extendsFrom(bundledCommon) }

base {
    archivesName = rootProject.name
}

java {
    withSourcesJar()
}

kotlin {
    jvmToolchain(if (stonecutter.eval(mcVersion, ">=26.1")) 25 else 21)
}

stonecutter {
    constants.match(loader, "fabric", "neoforge")
}

commonconf {
    minecraftVersion = mcVersion
    loaderVersion = if (isFabric) fabricLoader else property("vers.deps.fml").toString()
}

if (!isFabric) {
    val accessTransformer = accessx.convert("accessTransformer") {
        inputFiles.from(classTweaker)
        outputFormat = AccessFormat.AT
    }
    commonconf.accessxFiles.from(accessTransformer.flatMap { it.outputFile })
} else if (!remap) {
    commonconf.accessxFiles.from(classTweaker)
}

if (remap) {
    val loom = extensions.getByType<LoomGradleExtensionAPI>()
    dependencies {
        "minecraft"("com.mojang:minecraft:$mcVersion")
        "mappings"(loom.officialMojangMappings())
        "modImplementation"("net.fabricmc:fabric-loader:$fabricLoader")
    }
    configurations.named("include") { extendsFrom(configurations.ccJarInJar.get()) }
}

if (isFabric) {
    extensions.configure<LoomGradleExtensionAPI> {
        runConfigs.all { generateRunConfig = false }
    }

    extensions.configure<FabricApiExtension> {
        configureDataGeneration {
            modId = property("modId").toString()
            client = true
            outputDirectory = generatedResources.asFile
        }
        if (gameTests) configureTests {
            createSourceSet = true
            modId = "magnetic_test"
            enableGameTests = true
            enableClientGameTests = false
            eula = true
        }
    }

    if (gameTests) {
        sourceSets.named("gametest") {
            java.setSrcDirs(listOf(
                rootProject.file("mod/src/gametestCommon/java"),
                rootProject.file("mod/src/gametestFabric/java")
            ))
            resources.setSrcDirs(listOf(
                rootProject.file("mod/src/gametestCommon/resources"),
                rootProject.file("mod/src/gametestFabric/resources")
            ))
        }

        tasks.check {
            setDependsOn(dependsOn - "runGameTest")
        }
    }
} else {
    if (gameTests) {
        val gameTest = sourceSets.create("gameTest") {
            java.setSrcDirs(listOf(
                rootProject.file("mod/src/gametestCommon/java"),
                rootProject.file("mod/src/gametestNeoForge/java")
            ))
            resources.setSrcDirs(listOf(
                rootProject.file("mod/src/gametestCommon/resources"),
                rootProject.file("mod/src/gametestNeoForge/resources")
            ))
            compileClasspath += sourceSets.main.get().output
            runtimeClasspath += sourceSets.main.get().output
        }
        configurations.named(gameTest.compileClasspathConfigurationName) { extendsFrom(configurations.compileClasspath.get()) }
        configurations.named(gameTest.runtimeClasspathConfigurationName) { extendsFrom(configurations.runtimeClasspath.get()) }

        extensions.configure<NeoForgeExtension> {
            val mod = mods.register("magnetic") { sourceSet(sourceSets.main.get()) }
            val testMod = mods.register("magnetic_test") { sourceSet(gameTest) }
            runs.register("gameTest") {
                type = "gameTestServer"
                sourceSet = gameTest
                loadedMods.addAll(mod.get(), testMod.get())
                gameDirectory = layout.buildDirectory.dir("run/gameTest")
                logLevel = Level.INFO
                systemProperty("neoforge.enableGameTest", "true")
            }
        }
        afterEvaluate {
            extensions.getByType<NeoForgeExtension>().addModdingDependenciesTo(gameTest)
        }
    }
}

tasks.jar {
    dependsOn(bundledCommon)
    from({ bundledCommon.map(::zipTree) }) {
        exclude("META-INF/MANIFEST.MF")
    }
}

val metadataProperties = mapOf(
    "mod_id" to property("modId").toString(),
    "mod_name" to property("modId").toString(),
    "mod_description" to property("description").toString(),
    "mod_version" to version.toString(),
    "mod_license" to "GNU General Public License v3.0",
    "mod_author" to "btwonion",
    "github" to Magnetic.GITHUB_REPO,
    "icon" to "assets/magnetic/icon.png",
    "icon_key" to if (stonecutter.eval(mcVersion, ">=26.3")) "iconFile" else "logoFile",
    "mc" to property("vers.mcVersionRange").toString(),
    "fabric_loader" to fabricLoader,
    "flk" to fabricLanguageKotlin,
    "fapi" to (dep("fapiMin") ?: dep("fapi")).orEmpty(),
    "yacl" to dep("yacl").orEmpty().let { if (yaclOptional) it.substringBefore('+') else it },
    "yacl_type" to if (yaclOptional) "optional" else "required",
    "modmenu" to dep("modMenu").orEmpty()
)

tasks.processResources {
    dependsOn("stonecutterGenerate")
    inputs.properties(metadataProperties)
    filesMatching(listOf("fabric.mod.json", "META-INF/neoforge.mods.toml")) { expand(metadataProperties) }

    if (isFabric) {
        exclude("META-INF/neoforge.mods.toml")
        if (remap) {
            exclude("magnetic.classtweaker")
            filesMatching("fabric.mod.json") { filter { line -> line.takeUnless { "accessWidener" in it } } }
        }
    } else {
        exclude("fabric.mod.json", "magnetic.classtweaker")
        from(generatedResources) {
            exclude(".cache/**")
        }
    }
}

repositories {
    mavenCentral()
    maven("https://maven.terraformersmc.com/releases")
    maven("https://repo.nyon.dev/releases")
    maven("https://maven.isxander.dev/releases")
    maven("https://maven.neoforged.net/releases/")
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") }
        filter { includeGroup("maven.modrinth") }
    }
}

dependencies {
    fun mod(configuration: String) =
        if (remap) "mod${configuration.replaceFirstChar(Char::uppercaseChar)}" else configuration

    if (isFabric) {
        mod("api")("net.fabricmc.fabric-api:fabric-api:${dep("fapi")}")
        mod("implementation")("net.fabricmc:fabric-language-kotlin:$fabricLanguageKotlin")
        mod("implementation")("com.terraformersmc:modmenu:${dep("modMenu")}")
        dep("permissionsApi")?.let { mod("api")("me.lucko:fabric-permissions-api:$it") }
    } else {
        api("dev.nyon:KotlinLangForge:${libs.versions.klf.get()}-k${libs.versions.kotlin.get()}-${dep("klf")}+neoforge")
    }

    val yacl = "dev.isxander:yet-another-config-lib:${dep("yacl")}"
    if (yaclOptional) compileOnly(yacl) { isTransitive = false } else mod("implementation")(yacl)

    mapOf(
        "rightClickHarvest" to "rightclickharvest",
        "veinminer" to "veinminer",
        "fallingTree" to "fallingtree",
        "kleeSlabs" to "kleeslabs",
        "balm" to "balm",
        "treeHarvester" to "tree-harvester",
        "collective" to "collective"
    ).forEach { (id, slug) ->
        dep("compat.$id")?.let { compileOnly("maven.modrinth:$slug:$it") { isTransitive = false } }
    }

    api(libs.konfig)
    ccJarInJar(libs.konfig)
    bundledCommon(project(":common"))

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

configureMagneticRelease(
    tasks.named<AbstractArchiveTask>(if (remap) "remapJar" else "jar").flatMap { it.archiveFile },
    if (isFabric) listOf("fabric", "quilt") else listOf("neoforge")
) {
    modrinth {
        environment = ModrinthEnvironment.CLIENT_AND_SERVER

        if (isFabric) {
            requires { slug = "fabric-api" }
            requires { slug = "fabric-language-kotlin" }
            optional { slug = "modmenu" }
            if (dep("permissionsApi") != null) optional { slug = "fabric-permissions-api" }
        } else {
            requires { slug = "kotlin-lang-forge" }
        }
        if (yaclOptional) optional { slug = "yacl" } else requires { slug = "yacl" }
    }

    curseforge {
        projectId = "1244695"
        accessToken = providers.environmentVariable("CURSEFORGE_API_KEY")
        minecraftVersions.addAll(supportedMcVersions.map {
            val split = it.split('-')
            if (split.size > 1) "${split[0]}-Snapshot" else it
        }.toSet())
        client = true
        server = true

        if (isFabric) {
            requires { slug = "fabric-api" }
            requires { slug = "fabric-language-kotlin" }
            optional { slug = "modmenu" }
        } else {
            requires { slug = "kotlinlangforge" }
        }
        if (yaclOptional) optional { slug = "yacl" } else requires { slug = "yacl" }
    }
}
