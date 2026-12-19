package dev.saviola.personalworkout

import java.io.File
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertFalse
import org.junit.Test
import org.w3c.dom.Element

class OfflineManifestTest {
    @Test
    fun mergedManifestDoesNotRequestInternetPermission() {
        val config = Properties()
        val resource = "/com/android/tools/test_config.properties"
        requireNotNull(javaClass.getResourceAsStream(resource)).use(config::load)
        val manifest = File(config.getProperty("android_merged_manifest"))
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val elements = factory.newDocumentBuilder().parse(manifest).getElementsByTagName("*")
        val hasInternet = (0 until elements.length).any { index ->
            val element = elements.item(index) as Element
            element.tagName.startsWith("uses-permission") &&
                element.getAttributeNS("http://schemas.android.com/apk/res/android", "name") ==
                "android.permission.INTERNET"
        }
        assertFalse("The offline application must not request Internet access", hasInternet)
    }
}
