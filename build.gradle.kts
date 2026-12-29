plugins {
    id("net.fabricmc.fabric-loom") version "1.17.12"
    id("maven-publish")
}

group = "com.example"
version = "0.5.0"

base {
    archivesName.set("QuinnAddon")
}

repositories {
    mavenCentral()
    maven {
        name = "Fabric"
        url = uri("https://maven.fabricmc.net/")
    }
    maven {
        name = "Meteor"
        url = uri("https://maven.meteordev.org/releases")
    }
    maven {
        name = "MeteorSnapshots"
        url = uri("https://maven.meteordev.org/snapshots")
    }
}

dependencies {
    minecraft("com.mojang:minecraft:26.2")
    implementation("net.fabricmc:fabric-loader:0.19.3")
    implementation("meteordevelopment:meteor-client:26.2-SNAPSHOT")
}

loom {
    mods {
        create("quinnaddon") {
            sourceSet(sourceSets["main"])
        }
    }
}

// The old 1.21.11 code stays in the repo, but it doesn't compile on 26.2.
sourceSets["main"].java.exclude("com/example/**")

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
    withSourcesJar()
}

tasks {
    withType<JavaCompile>().configureEach {
        options.release.set(25)
        options.encoding = "UTF-8"
    }

    processResources {
        inputs.property("version", project.version)
        inputs.property("mc_version", "26.2")
        filesMatching("fabric.mod.json") {
            expand(
                "version" to project.version,
                "mc_version" to "26.2"
            )
        }
    }

    jar {
        from("LICENSE") {
            rename { "${it}_QuinnAddon" }
        }
    }
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
        }
    }
}
