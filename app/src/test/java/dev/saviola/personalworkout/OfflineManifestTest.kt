package dev.saviola.personalworkout

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class OfflineManifestTest {
    @Test
    fun mergedManifestAllowsUpdateChecksButNotCleartextTraffic() {
        val manifest = File(requireNotNull(System.getProperty("workout.appManifest")))
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val document = factory.newDocumentBuilder().parse(manifest)
        val elements = document.getElementsByTagName("*")
        val hasInternet = (0 until elements.length).any { index ->
            val element = elements.item(index) as Element
            element.tagName.startsWith("uses-permission") &&
                element.getAttributeNS("http://schemas.android.com/apk/res/android", "name") ==
                "android.permission.INTERNET"
        }
        assertTrue(hasInternet)
        val application = document.getElementsByTagName("application").item(0) as Element
        assertEquals("false", application.getAttributeNS("http://schemas.android.com/apk/res/android", "usesCleartextTraffic"))
    }
}
