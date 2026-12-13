import net.fabricmc.loom.task.RemapJarTask

plugins {
    java
    id("gg.essential.loom") version "0.10.0.+"
    id("dev.architectury.architectury-pack200") version "0.1.3"
}

group = "com.mcqueen.mod"
version = "6.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(8))
}

loom {
    forge {
        pack200Provider.set(dev.architectury.pack200.java.Pack200Adapter())
        mixinConfig("mixins.mcqueensmod.json")
    }
}

repositories {
    mavenCentral()
    maven("https://repo.spongepowered.org/maven/")
}

dependencies {
    minecraft("com.mojang:minecraft:1.8.9")
    mappings("de.oceanlabs.mcp:mcp_stable:22-1.8.9")
    forge("net.minecraftforge:forge:1.8.9-11.15.1.2318-1.8.9")
    compileOnly("org.spongepowered:mixin:0.7.11-SNAPSHOT")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

tasks.jar {
    archiveBaseName.set("McQueensMod")
    archiveClassifier.set("dev")
    destinationDirectory.set(layout.buildDirectory.dir("badjars"))
    manifest.attributes(
        "FMLCorePluginContainsFMLMod" to "true",
        "ForceLoadAsMod" to "true",
        "TweakClass" to "org.spongepowered.asm.launch.MixinTweaker",
        "MixinConfigs" to "mixins.mcqueensmod.json"
    )
}

tasks.named<RemapJarTask>("remapJar") {
    archiveBaseName.set("McQueensMod")
    archiveClassifier.set("")
    input.set(tasks.jar.get().archiveFile)
    dependsOn(tasks.jar)
}

tasks.assemble {
    dependsOn(tasks.named("remapJar"))
}
