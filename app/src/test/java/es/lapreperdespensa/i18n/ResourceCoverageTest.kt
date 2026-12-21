package es.lapreperdespensa.i18n

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class ResourceCoverageTest {
    private val resourceRoot = File("src/main/res")
    private val languages = listOf("en", "fr", "de", "it", "pt", "gl")
    private val placeholder = Regex("%\\d+\\$[ds]")

    @Test
    fun allLanguagesHaveTheSameKeysAndFormatArguments() {
        val source = strings(File(resourceRoot, "values"))
        languages.forEach { language ->
            val translated = strings(File(resourceRoot, "values-$language"))
            assertEquals("Missing or extra keys in $language", source.keys, translated.keys)
            source.forEach { (key, value) ->
                assertTrue("$language/$key is empty", translated.getValue(key).isNotBlank())
                assertEquals("$language/$key format arguments",
                    placeholder.findAll(value).map { it.value }.toList().sorted(),
                    placeholder.findAll(translated.getValue(key)).map { it.value }.toList().sorted())
            }
        }
    }

    private fun strings(directory: File): Map<String, String> {
        assertTrue("Missing resources in $directory", directory.isDirectory)
        val result = mutableMapOf<String, String>()
        directory.listFiles { file -> file.extension == "xml" }
            .orEmpty().forEach { file ->
                val factory = DocumentBuilderFactory.newInstance()
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                val elements = factory.newDocumentBuilder().parse(file).getElementsByTagName("string")
                for (i in 0 until elements.length) {
                    val element = elements.item(i) as Element
                    val name = element.getAttribute("name")
                    assertTrue("Duplicate $name in ${directory.name}", result.put(name, element.textContent) == null)
                }
            }
        return result
    }
}
