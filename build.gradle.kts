plugins {
<<<<<<< HEAD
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
=======
    alias(libs.plugins.fabric.loom)
}

base {
    archivesName = "QuinnAddon"
    version = "0.2.3"
    group = properties["maven_group"] as String
}

repositories {
    maven {
        name = "meteor-maven"
        url = uri("https://maven.meteordev.org/releases")
    }
    maven {
        name = "meteor-maven-snapshots"
>>>>>>> 9beaf335c775858e9bfdc515f79a73dfc31810ae
        url = uri("https://maven.meteordev.org/snapshots")
    }
}

dependencies {
<<<<<<< HEAD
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
=======
    // Fabric
    minecraft(libs.minecraft)
    mappings(variantOf(libs.yarn) { classifier("v2") })
    modImplementation(libs.fabric.loader)

    // Meteor
    modImplementation(libs.meteor.client)
}

tasks {
    processResources {
        val propertyMap = mapOf(
            "version" to project.version,
            "mc_version" to libs.versions.minecraft.get()
        )

        inputs.properties(propertyMap)

        filteringCharset = "UTF-8"

        filesMatching("fabric.mod.json") {
            expand(propertyMap)
>>>>>>> 9beaf335c775858e9bfdc515f79a73dfc31810ae
        }
    }

    jar {
<<<<<<< HEAD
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
=======
        inputs.property("archivesName", project.base.archivesName.get())

        from("LICENSE") {
            rename { "${it}_${inputs.properties["archivesName"]}" }
        }
    }

    java {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    withType<JavaCompile> {
        options.encoding = "UTF-8"
        options.release = 21
        options.compilerArgs.add("-Xlint:deprecation")
        options.compilerArgs.add("-Xlint:unchecked")
    }
>>>>>>> 9beaf335c775858e9bfdc515f79a73dfc31810ae
}
