import groovy.json.JsonSlurper

// Referencing an asset in extension.json does not make Android check that it exists.
// Validate the built-in layout catalog before every build, including release builds.
val verifyKeyboardAssets by tasks.registering {
    val assets = file("src/main/assets/ime/keyboard")
    inputs.dir(assets)
    doLast {
        val errors = mutableListOf<String>()
        var layouts = 0
        var popups = 0
        fun read(file: File): Any? = try {
            JsonSlurper().parse(file, "UTF-8")
        } catch (error: Exception) {
            errors += "${file.relativeTo(assets)}: ${error.message}"
            null
        }
        assets.walkTopDown().filter { it.isFile && it.name == "extension.json" }.forEach { manifest ->
            val catalog = read(manifest) as? Map<*, *> ?: return@forEach
            val root = manifest.parentFile
            fun asset(relative: String): Any? {
                val target = root.resolve(relative).canonicalFile
                if (!target.toPath().startsWith(root.canonicalFile.toPath())) {
                    errors += "Invalid asset path in ${manifest.relativeTo(assets)}: $relative"
                    return null
                }
                if (!target.isFile) {
                    errors += "Missing keyboard asset: ${target.relativeTo(assets)}"
                    return null
                }
                return read(target)
            }
            (catalog["layouts"] as? Map<*, *>)?.forEach { (type, entries) ->
                (entries as List<*>).forEach { entry ->
                    val layout = entry as Map<*, *>
                    val relative = layout["arrangementFile"] as? String ?: "layouts/$type/${layout["id"]}.json"
                    val rows = asset(relative)
                    if (rows != null && (rows !is List<*> || rows.isEmpty() ||
                            rows.any { row -> row !is List<*> || row.isEmpty() || row.any { it !is Map<*, *> } })) {
                        errors += "Invalid keyboard arrangement: ${root.name}/$relative"
                    }
                    layouts++
                }
            }
            (catalog["popupMappings"] as? List<*>)?.forEach { entry ->
                val popup = entry as Map<*, *>
                // PopupMappingComponent.mappingFile() uses this path at runtime.
                val relative = "popupMappings/${popup["id"]}.json"
                val mapping = asset(relative)
                if (mapping != null && mapping !is Map<*, *>) {
                    errors += "Invalid popup mapping: ${root.name}/$relative"
                }
                popups++
            }
        }
        check(layouts > 0) { "No built-in keyboard layouts found" }
        check(errors.isEmpty()) { errors.joinToString("\n") }
        println("Verified $layouts keyboard layouts and $popups popup mappings.")
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(verifyKeyboardAssets) }
