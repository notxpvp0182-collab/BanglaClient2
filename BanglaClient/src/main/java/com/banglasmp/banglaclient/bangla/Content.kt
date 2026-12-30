package com.banglasmp.banglaclient.bangla

import org.json.JSONObject
import java.io.File
import java.util.zip.ZipFile

enum class ContentType(val label: String, val folder: String, val ext: String, val project: String) {
    Mod("Mods", "mods", ".jar", "mod"),
    ResourcePack("Resource Packs", "resourcepacks", ".zip", "resourcepack"),
    Shader("Shaders", "shaderpacks", ".zip", "shader"),
    DataPack("Data Packs", "saves", ".zip", "datapack")
}

data class Installed(
    val type: ContentType, val file: File, val name: String, val version: String,
    val author: String, val enabled: Boolean
)

/** একটি প্রোফাইলের (game dir) ইনস্টল করা কনটেন্ট; আসল ফাইলই সত্য, রেজিস্ট্রি শুধু বাড়তি তথ্য */
object Content {
    private fun registryFile(dir: File) = File(dir, ".bangla_content.json")

    fun registry(dir: File): JSONObject =
        runCatching { JSONObject(registryFile(dir).readText()) }.getOrDefault(JSONObject())

    @Synchronized
    fun record(dir: File, projectId: String, entry: JSONObject) {
        val all = registry(dir).put(projectId, entry)
        dir.mkdirs()
        val temp = File.createTempFile(".bangla-content-", ".tmp", dir)
        try {
            temp.writeText(all.toString())
            check(temp.renameTo(registryFile(dir))) { "Could not save content registry" }
        } finally {
            temp.delete()
        }
    }

    /** ফাইল মুছে গেলে ইনস্টলড ধরা হয় না */
    fun entry(dir: File, projectId: String): JSONObject? {
        val item = registry(dir).optJSONObject(projectId) ?: return null
        val path = File(dir, item.optString("path"))
        return item.takeIf { path.isFile || File(path.path + ".disabled").isFile }
    }

    private fun options(dir: File) = File(dir, "options.txt")

    private fun enabledPacks(dir: File): List<String> = runCatching {
        val line = options(dir).readLines().first { it.startsWith("resourcePacks:") }
        val array = org.json.JSONArray(line.substringAfter(':'))
        (0 until array.length()).map { array.getString(it) }
    }.getOrDefault(listOf("vanilla"))

    private fun iris(dir: File) = File(dir, "config/iris.properties")

    private fun irisValue(dir: File, key: String) =
        runCatching { iris(dir).readLines().firstOrNull { it.startsWith("$key=") }?.substringAfter('=') }.getOrNull()

    private fun modInfo(jar: File): Pair<String, String>? = runCatching {
        ZipFile(jar).use { zip ->
            val entry = zip.getEntry("fabric.mod.json") ?: return null
            val json = JSONObject(zip.getInputStream(entry).bufferedReader().readText())
            json.optString("name", jar.name) to json.optString("version")
        }
    }.getOrNull()

    fun list(dir: File): List<Installed> {
        val registry = registry(dir)
        val known = registry.keys().asSequence().map { registry.getJSONObject(it) }.associateBy { it.optString("path") }
        val packs = enabledPacks(dir)
        val shader = irisValue(dir, "shaderPack")
        val shadersOn = irisValue(dir, "enableShaders") != "false"
        val worlds = File(dir, "saves").listFiles().orEmpty().map { File(it, "datapacks") }
        return ContentType.entries.flatMap { type ->
            val folders = if (type == ContentType.DataPack) worlds else listOf(File(dir, type.folder))
            folders.flatMap { it.listFiles().orEmpty().toList() }
                .filter { it.isFile && (it.name.endsWith(type.ext) || it.name.endsWith(type.ext + ".disabled")) }
                .map { file ->
                    val base = file.name.removeSuffix(".disabled")
                    val relative = file.relativeTo(dir).path.removeSuffix(".disabled")
                    val info = if (type == ContentType.DataPack) {
                        val worldDir = file.parentFile!!.parentFile!!
                        val worldRegistry = registry(worldDir)
                        val worldPath = file.relativeTo(worldDir).path.removeSuffix(".disabled")
                        worldRegistry.keys().asSequence().mapNotNull { worldRegistry.optJSONObject(it) }
                            .firstOrNull { it.optString("path") == worldPath } ?: known[relative]
                    } else known[relative]
                    val jar = if (info == null && type == ContentType.Mod) modInfo(file) else null
                    val world = if (type == ContentType.DataPack) " (${file.parentFile?.parentFile?.name})" else ""
                    Installed(
                        type, file,
                        (info?.optString("title") ?: jar?.first ?: base) + world,
                        info?.optString("number") ?: jar?.second ?: "",
                        info?.optString("author") ?: "",
                        when (type) {
                            ContentType.ResourcePack -> "file/$base" in packs
                            ContentType.Shader -> shadersOn && shader == base
                            else -> !file.name.endsWith(".disabled")
                        }
                    )
                }
        }.sortedBy { it.name.lowercase() }
    }

    /** ফাইল কখনো মোছে না; কনফিগ বদলানোর আগে .bak রাখে */
    @Synchronized
    fun setEnabled(dir: File, item: Installed, enabled: Boolean): Boolean = runCatching {
        fun backup(file: File) { if (file.isFile) file.copyTo(File(file.path + ".bak"), overwrite = true) }
        fun replaceLines(file: File, values: Map<String, String>, separator: Char) {
            backup(file)
            val lines = if (file.isFile) file.readLines().toMutableList() else mutableListOf()
            values.forEach { (key, value) ->
                val i = lines.indexOfFirst { it.startsWith("$key$separator") }
                if (i < 0) lines.add("$key$separator$value") else lines[i] = "$key$separator$value"
            }
            file.parentFile?.mkdirs()
            file.writeText(lines.joinToString("\n", postfix = "\n"))
        }
        when (item.type) {
            ContentType.ResourcePack -> {
                val id = "file/${item.file.name}"
                val packs = enabledPacks(dir).filter { it != id } + if (enabled) listOf(id) else emptyList()
                replaceLines(options(dir), mapOf("resourcePacks" to org.json.JSONArray(packs).toString().replace("\\/", "/")), ':')
            }
            ContentType.Shader -> replaceLines(
                iris(dir),
                if (enabled) mapOf("shaderPack" to item.file.name, "enableShaders" to "true") else mapOf("enableShaders" to "false"),
                '='
            )
            else -> {
                val target = if (enabled) File(item.file.path.removeSuffix(".disabled")) else File(item.file.path.removeSuffix(".disabled") + ".disabled")
                if (target != item.file) check(!target.exists() && item.file.renameTo(target))
            }
        }
    }.isSuccess
}
