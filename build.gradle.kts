plugins {
    java
    id("net.neoforged.moddev") version "2.0.141"
}

val modId = property("modId") as String
val modVersion = property("modVersion") as String
val minecraftVersion = "1.21.1"
val geckolibVersion = "4.9.3"
val azurelibVersion = "3.2.8"

version = "$minecraftVersion-$modVersion"
group = "com.assetsadditions"
base.archivesName = "assetsadditions"

java.toolchain.languageVersion.set(JavaLanguageVersion.of(21))

repositories {
    mavenCentral()
    exclusiveContent {
        forRepository {
            maven {
                name = "GeckoLib"
                url = uri("https://dl.cloudsmith.io/public/geckolib3/geckolib/maven/")
            }
        }
        filter {
            includeGroup("software.bernie.geckolib")
        }
    }
    exclusiveContent {
        forRepository {
            maven {
                name = "AzureDoom"
                url = uri("https://maven.azuredoom.com/mods")
            }
        }
        filter {
            includeGroup("mod.azure.azurelib")
        }
    }
    maven("https://maven.neoforged.net/releases/") { name = "NeoForge" }
    maven("https://repo.spongepowered.org/repository/maven-public/") { name = "Sponge" }
}

neoForge {
    version = "21.1.234"

    runs {
        register("client") {
            client()
        }
    }

    mods {
        register(modId) {
            sourceSet(sourceSets.main.get())
        }
    }
}

dependencies {
    implementation("software.bernie.geckolib:geckolib-neoforge-$minecraftVersion:$geckolibVersion")
    compileOnly("mod.azure.azurelib:azurelib-neo-$minecraftVersion:$azurelibVersion") { isTransitive = false }
    compileOnly("org.spongepowered:mixin:0.8.7")
    compileOnly("io.github.llamalad7:mixinextras-common:0.5.3")
}

tasks.processResources {
    val props = mapOf("version" to modVersion, "mod_id" to modId)
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
}
