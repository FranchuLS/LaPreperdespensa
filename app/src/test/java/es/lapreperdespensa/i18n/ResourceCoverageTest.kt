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
    private val files = listOf("strings.xml", "strings_grupo1.xml", "strings_grupo2.xml", "strings_grupo3.xml")
    private val placeholder = Regex("%\\d+\\$[ds]")

    @Test
    fun allLanguagesHaveTheSameKeysAndFormatArguments() {
        val source = strings(File(resourceRoot, "values"))
        languages.forEach { language ->
            val translated = strings(File(resourceRoot, "values-$language"))
            assertEquals("Keys or order differ in $language", source.keys.toList(), translated.keys.toList())
            source.forEach { (key, value) ->
                assertTrue("$language/$key is empty", translated.getValue(key).isNotBlank())
                assertEquals("$language/$key format arguments",
                    placeholder.findAll(value).map { it.value }.toList().sorted(),
                    placeholder.findAll(translated.getValue(key)).map { it.value }.toList().sorted())
            }
        }
    }

    @Test
    fun allLanguagesMirrorSpanishFilesSectionsAndKeyOrder() {
        val source = File(resourceRoot, "values")
        languages.forEach { language ->
            val directory = File(resourceRoot, "values-$language")
            assertEquals("$language must have exactly the four Spanish string files",
                files.sorted(), directory.listFiles { file -> file.extension == "xml" }
                    .orEmpty().map { it.name }.sorted())
            files.forEach { filename ->
                val original = File(source, filename).readText()
                val translation = File(directory, filename).readText()
                val value = Regex("""(<string\b[^>]*name="[^"]+"[^>]*>)[^\r\n]*?(</string>)""")
                fun skeleton(xml: String) = value.replace(xml.replace("\r\n", "\n")) {
                    "${it.groupValues[1]}[translated]${it.groupValues[2]}"
                }
                assertEquals("$language/$filename has different layout, sections, key order or attributes",
                    skeleton(original), skeleton(translation))
            }
        }
    }

    private fun strings(directory: File): Map<String, String> {
        assertTrue("Missing resources in $directory", directory.isDirectory)
        val result = mutableMapOf<String, String>()
        directory.listFiles { file -> file.extension == "xml" }
            .orEmpty().sortedBy { it.name }.forEach { file ->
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
