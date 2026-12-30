package com.postpole.gharkhata.policy

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Guards the source `app/src/main/AndroidManifest.xml` (not the merged one) against changes that
 * would alter the Play Data safety answers: new permissions, a removed AD_ID declaration,
 * re-enabled backup, or newly exported components. See docs/policy-checklist.md.
 */
class ManifestPolicyTest {

    companion object {
        private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
        private const val TOOLS_NS = "http://schemas.android.com/tools"
        private const val CHECKLIST = "docs/policy-checklist.md"

        private val ALLOWED_PERMISSIONS = setOf(
            "android.permission.INTERNET",
            "com.google.android.gms.permission.AD_ID",
            "android.permission.POST_NOTIFICATIONS",
        )
        private val ALLOWED_EXPORTED = setOf(".MainActivity", ".widget.TodayWidgetReceiver")
        private val COMPONENT_TAGS = listOf("activity", "activity-alias", "service", "receiver", "provider")
        private const val FILE_PROVIDER = "androidx.core.content.FileProvider"

        private fun Element.androidAttr(name: String): String? =
            if (hasAttributeNS(ANDROID_NS, name)) getAttributeNS(ANDROID_NS, name) else null

        private fun Element.toolsAttr(name: String): String? =
            if (hasAttributeNS(TOOLS_NS, name)) getAttributeNS(TOOLS_NS, name) else null

        private fun Element.describe(): String =
            "<$tagName android:name=\"${androidAttr("name") ?: ""}\">"

        private fun elements(root: Element, tag: String): List<Element> {
            val nodes = root.getElementsByTagName(tag)
            return (0 until nodes.length).map { nodes.item(it) as Element }
        }

        /** Returns one message per broken rule; empty when the manifest is compliant. */
        fun problems(xml: String): List<String> {
            val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            val root = factory.newDocumentBuilder().parse(xml.byteInputStream()).documentElement
            val out = mutableListOf<String>()
            val see = "See $CHECKLIST."

            // Permissions.
            val permTags = listOf("uses-permission", "uses-permission-sdk-23")
            val perms = permTags.flatMap { elements(root, it) }
            val declared = perms.mapNotNull { it.androidAttr("name") }.toSet()
            for (extra in declared - ALLOWED_PERMISSIONS) {
                out += "Unexpected permission $extra: it changes the Play Data safety answers. $see"
            }
            for (missing in ALLOWED_PERMISSIONS - declared) {
                out += "Permission $missing is no longer declared (AD_ID must stay on). $see"
            }
            for (p in perms) {
                if (p.toolsAttr("node") == "remove") {
                    out += "${p.describe()} has tools:node=\"remove\"; permissions must not be removed " +
                        "(AD_ID collection stays ON). $see"
                }
            }

            // Backup.
            val apps = elements(root, "application")
            if (apps.isEmpty()) {
                out += "No <application> element found. $see"
            }
            for (app in apps) {
                if (app.androidAttr("allowBackup") != "false") {
                    out += "${app.describe()} must set android:allowBackup=\"false\" " +
                        "(found ${app.androidAttr("allowBackup")}). $see"
                }
            }

            // Exported components.
            val components = COMPONENT_TAGS.flatMap { elements(root, it) }
            for (c in components) {
                val exported = c.androidAttr("exported")
                val name = c.androidAttr("name")
                if (exported == "true" && name !in ALLOWED_EXPORTED) {
                    out += "${c.describe()} is exported=\"true\"; only $ALLOWED_EXPORTED may be exported. $see"
                }
                if ((c.tagName == "provider" || c.tagName == "service") && exported != "false") {
                    out += "${c.describe()} must set android:exported=\"false\" (found $exported). $see"
                }
            }

            // FileProvider.
            for (fp in elements(root, "provider").filter { it.androidAttr("name") == FILE_PROVIDER }) {
                if (fp.androidAttr("grantUriPermissions") != "true") {
                    out += "${fp.describe()} must set android:grantUriPermissions=\"true\". $see"
                }
                if (fp.androidAttr("exported") != "false") {
                    out += "${fp.describe()} must not be exported. $see"
                }
            }
            return out
        }

        private fun manifestFile(): File {
            // Gradle runs unit tests with the module dir (app/) as working directory.
            val rel = "src/main/AndroidManifest.xml"
            return listOf(File(rel), File("app/$rel"), File("../app/$rel")).firstOrNull { it.isFile }
                ?: error("Cannot find $rel from ${File(".").absoluteFile.normalize()}")
        }

        private fun sample(
            permissions: String = """
                <uses-permission android:name="android.permission.INTERNET" />
                <uses-permission android:name="com.google.android.gms.permission.AD_ID" />
                <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
            """,
            allowBackup: String = "false",
            extraComponents: String = "",
        ) = """
            <manifest xmlns:android="$ANDROID_NS" xmlns:tools="$TOOLS_NS">
                $permissions
                <application android:allowBackup="$allowBackup">
                    <activity android:name=".MainActivity" android:exported="true" />
                    <receiver android:name=".widget.TodayWidgetReceiver" android:exported="true" />
                    <service android:name=".Svc" android:exported="false" />
                    <provider
                        android:name="androidx.core.content.FileProvider"
                        android:authorities="x"
                        android:exported="false"
                        android:grantUriPermissions="true" />
                    $extraComponents
                </application>
            </manifest>
        """.trimIndent()
    }

    @Test
    fun source_manifest_follows_policy() {
        val p = problems(manifestFile().readText())
        assertTrue(p.joinToString("\n"), p.isEmpty())
    }

    // --- parser tests on inline samples ---

    @Test
    fun sample_baseline_is_clean() {
        assertEquals(emptyList<String>(), problems(sample()))
    }

    @Test
    fun extra_permission_is_reported() {
        val perms = """
            <uses-permission android:name="android.permission.INTERNET" />
            <uses-permission android:name="com.google.android.gms.permission.AD_ID" />
            <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
            <uses-permission android:name="android.permission.CAMERA" />
        """
        val p = problems(sample(permissions = perms))
        assertEquals(1, p.size)
        assertTrue(p[0], p[0].contains("android.permission.CAMERA") && p[0].contains(CHECKLIST))
    }

    @Test
    fun removed_ad_id_is_reported() {
        val perms = """
            <uses-permission android:name="android.permission.INTERNET" />
            <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
            <uses-permission android:name="com.google.android.gms.permission.AD_ID" tools:node="remove" />
        """
        val p = problems(sample(permissions = perms))
        assertEquals(p.joinToString("\n"), 1, p.size)
        assertTrue(p[0], p[0].contains("AD_ID") && p[0].contains("tools:node"))

        val dropped = """
            <uses-permission android:name="android.permission.INTERNET" />
            <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
        """
        val q = problems(sample(permissions = dropped))
        assertTrue(q.joinToString("\n"), q.any { it.contains("AD_ID") })
    }

    @Test
    fun extra_exported_receiver_is_reported() {
        val p = problems(
            sample(extraComponents = """<receiver android:name=".EvilReceiver" android:exported="true" />"""),
        )
        assertEquals(1, p.size)
        assertTrue(p[0], p[0].contains(".EvilReceiver") && p[0].contains(CHECKLIST))
    }

    @Test
    fun provider_or_service_without_exported_false_is_reported() {
        val p = problems(sample(extraComponents = """<provider android:name=".P" android:authorities="y" />"""))
        assertEquals(1, p.size)
        assertTrue(p[0], p[0].contains(".P") && p[0].contains("exported"))
    }

    @Test
    fun allow_backup_true_is_reported() {
        val p = problems(sample(allowBackup = "true"))
        assertEquals(1, p.size)
        assertTrue(p[0], p[0].contains("allowBackup") && p[0].contains(CHECKLIST))
    }

    @Test
    fun file_provider_rules_are_reported() {
        val xml = sample().replace("""android:grantUriPermissions="true"""", "")
        val p = problems(xml)
        assertEquals(1, p.size)
        assertTrue(p[0], p[0].contains("grantUriPermissions"))
    }
}
