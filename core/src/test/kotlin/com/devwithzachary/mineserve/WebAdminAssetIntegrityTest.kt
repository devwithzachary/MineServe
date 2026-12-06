package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.net.http.WebHttpUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebAdminAssetIntegrityTest {

    private fun loadUtf8(assetName: String): String {
        val bytes = WebHttpUtils.loadWebAdminAsset(assetName)
        assertNotNull("Expected webadmin asset '$assetName' to exist in :core resources", bytes)
        assertTrue("Expected webadmin asset '$assetName' to be non-empty", bytes!!.isNotEmpty())
        return bytes.toString(Charsets.UTF_8)
    }

    @Test
    fun indexHtmlLocalAssetsResolveAndContainNoDuplicateIds() {
        val html = loadUtf8("index.html")

        val assetRefs = Regex("""(?:src|href)="(/[^\"]+)"""")
            .findAll(html)
            .map { it.groupValues[1] }
            .filter { it != "/logo.png" }
            .toList()
        assertTrue("Expected local script/css references in index.html", assetRefs.isNotEmpty())

        assetRefs.forEach { ref ->
            val assetName = WebHttpUtils.resolveStaticAssetName(ref)
            assertNotNull("Path '$ref' should resolve via WebHttpUtils.resolveStaticAssetName", assetName)
            loadUtf8(assetName!!)
        }

        val idCounts = Regex("""\bid="([^"]+)"""")
            .findAll(html)
            .map { it.groupValues[1] }
            .groupingBy { it }
            .eachCount()
        val duplicates = idCounts.filterValues { it > 1 }
        assertTrue("Duplicate HTML IDs found in index.html: $duplicates", duplicates.isEmpty())
    }

    @Test
    fun allJsDomIdLookupsExistAndNoRawHexOrAiDashesInWebUi() {
        val html = loadUtf8("index.html")
        val jsFiles = listOf(
            "js/core.js",
            "js/console-players.js",
            "js/code-editor.js",
            "js/files-backups.js",
            "js/world-settings.js",
            "js/modals-admin.js",
            "js/events-core.js",
            "js/events-content.js",
            "js/events-management.js"
        )
        val cssFiles = listOf(
            "css/base.css",
            "css/layout.css",
            "css/views.css",
            "css/modals.css",
            "css/responsive.css"
        )

        val jsSources = jsFiles.associateWith { loadUtf8(it) }
        val cssSources = cssFiles.associateWith { loadUtf8(it) }

        val knownIds = buildSet {
            Regex("""\bid="([^"]+)"""").findAll(html).forEach { add(it.groupValues[1]) }
            jsSources.values.forEach { src ->
                Regex("""\bid="([^"]+)"""").findAll(src).forEach { add(it.groupValues[1]) }
                Regex("""\.id\s*=\s*"([^"]+)"""").findAll(src).forEach { add(it.groupValues[1]) }
            }
        }

        val missingIds = jsSources.values
            .flatMap { src -> Regex("""\$\("([a-zA-Z0-9_-]+)"\)""").findAll(src).map { it.groupValues[1] }.toList() }
            .distinct()
            .filterNot { it in knownIds }
        assertTrue("JS references unknown DOM IDs: $missingIds", missingIds.isEmpty())

        val rawHexRegex = Regex("""#[0-9a-fA-F]{3,8}\b""")
        cssSources.forEach { (name, css) ->
            val match = rawHexRegex.find(css)
            assertFalse("Raw hex literal '${match?.value}' found in $name (use mineserve-m3-tokens.css)", match != null)
        }

        val allWebUiText = listOf("index.html" to html) + jsSources.toList() + cssSources.toList()
        allWebUiText.forEach { (name, content) ->
            assertFalse("Em-dash found in $name", content.contains('\u2014'))
            assertFalse("En-dash found in $name", content.contains('\u2013'))
        }

        jsSources.forEach { (name, js) ->
            val openBraces = js.count { it == '{' }
            val closeBraces = js.count { it == '}' }
            assertEquals("Unbalanced curly braces in $name", openBraces, closeBraces)
        }
    }
}
