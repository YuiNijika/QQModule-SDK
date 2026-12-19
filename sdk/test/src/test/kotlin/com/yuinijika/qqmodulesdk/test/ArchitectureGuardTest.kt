package com.yuinijika.qqmodulesdk.test

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Architecture guard: enforces module dependency and host-isolation rules from the plan.
 * Scans source imports so violations fail the build instead of silently drifting.
 */
class ArchitectureGuardTest {
    private val projectRoot: File by lazy {
        var dir = File(System.getProperty("user.dir")).absoluteFile
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").isFile) {
            dir = dir.parentFile
        }
        dir
    }

    private val jvmModules = listOf(
        "api", "hook", "event", "core", "store", "feature", "task",
        "qq-protocol", "test", "annotations", "processor", "stubs",
    )
    private val hostAwareModules = setOf("qq", "qq-ui", "qq-protocol", "stubs", "runtime", "test")

    private fun sourceFiles(module: String): List<File> {
        val root = File(projectRoot, "sdk/$module/src/main/kotlin")
        if (!root.isDirectory) return emptyList()
        return root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    private fun imports(file: File): List<String> = file.readLines().mapNotNull { line ->
        val trimmed = line.trim()
        if (trimmed.startsWith("import ")) trimmed.removePrefix("import ").substringBefore(" as ").trim() else null
    }

    private fun allModules(): List<String> = File(projectRoot, "sdk").listFiles()
        ?.filter { it.isDirectory && File(it, "src/main/kotlin").isDirectory }
        ?.map { it.name }
        ?.sorted()
        ?: emptyList()

    @Test
    fun pureJvmModulesHaveNoAndroidHostOrFrameworkImports() {
        val forbidden = listOf("android.", "androidx.", "com.tencent.", "de.robv.", "io.github.libxposed.")
        val violations = jvmModules.flatMap { module ->
            sourceFiles(module).flatMap { file ->
                imports(file)
                    .filter { imported -> forbidden.any { imported.startsWith(it) } }
                    .map { "${file.relativeTo(projectRoot)} imports $it" }
            }
        }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun hookFrameworkImportsAreConfinedToTheirEngines() {
        val violations = allModules().flatMap { module ->
            sourceFiles(module).flatMap { file ->
                imports(file)
                    .filter { imported ->
                        (imported.startsWith("de.robv.") && module != "hook-legacy") ||
                            (imported.startsWith("io.github.libxposed.") && module != "hook-libxposed")
                    }
                    .map { "${file.relativeTo(projectRoot)} imports $it" }
            }
        }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun hostClassStringsAreConfinedToHostAdapters() {
        val violations = allModules()
            .filter { it !in hostAwareModules }
            .flatMap { module ->
                sourceFiles(module)
                    .filter { file -> "com.tencent." in file.readText() }
                    .map { "${it.relativeTo(projectRoot)} references com.tencent.*" }
            }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun apiModuleOnlyImportsKotlinJavaAndApiPackages() {
        val violations = sourceFiles("api").flatMap { file ->
            imports(file)
                .filterNot { imported ->
                    imported.startsWith("kotlin.") || imported.startsWith("java.") ||
                        imported.startsWith("com.yuinijika.qqmodulesdk.api.")
                }
                .map { "${file.relativeTo(projectRoot)} imports $it" }
        }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun runtimeDoesNotReferenceQqModules() {
        val violations = sourceFiles("runtime").flatMap { file ->
            imports(file)
                .filter { it.startsWith("com.yuinijika.qqmodulesdk.qq.") }
                .map { "${file.relativeTo(projectRoot)} imports $it" }
        }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    @Test
    fun dexkitTypesAreConfinedToDexkitModule() {
        val violations = allModules().filter { it != "dexkit" }.flatMap { module ->
            sourceFiles(module).flatMap { file ->
                imports(file)
                    .filter { it.startsWith("org.luckypray.") }
                    .map { "${file.relativeTo(projectRoot)} imports $it" }
            }
        }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }
}
