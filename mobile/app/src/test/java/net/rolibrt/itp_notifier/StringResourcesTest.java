package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Reads the resource and source files (Gradle runs unit tests in the module folder) and checks that
 * every text is translated into Romanian and Hungarian, with the same placeholders, and that no
 * layout or Java code shows a hard-coded text.
 */
public class StringResourcesTest {

    private static final File RES = new File("src/main/res");
    private static final File JAVA = new File("src/main/java");
    private static final String[] TRANSLATIONS = {"values-ro", "values-hu"};
    private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d+\\$)?[sd]");

    /** name → text for the translatable strings, plus "plural:quantity" → text for plurals. */
    private static Map<String, String> texts(String folder) throws Exception {
        File file = new File(RES, folder + "/strings.xml");
        assertTrue(file + " exists", file.isFile());
        Element root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getDocumentElement();
        Map<String, String> texts = new TreeMap<>();
        NodeList strings = root.getElementsByTagName("string");
        for (int i = 0; i < strings.getLength(); i++) {
            Element string = (Element) strings.item(i);
            if (!"false".equals(string.getAttribute("translatable"))) {
                texts.put(string.getAttribute("name"), string.getTextContent());
            }
        }
        NodeList plurals = root.getElementsByTagName("plurals");
        for (int i = 0; i < plurals.getLength(); i++) {
            Element plural = (Element) plurals.item(i);
            NodeList items = plural.getElementsByTagName("item");
            for (int j = 0; j < items.getLength(); j++) {
                Element item = (Element) items.item(j);
                texts.put(plural.getAttribute("name") + ":" + item.getAttribute("quantity"), item.getTextContent());
            }
        }
        return texts;
    }

    private static Set<String> names(Map<String, String> texts, boolean plurals) {
        Set<String> names = new TreeSet<>();
        for (String key : texts.keySet()) {
            if (key.contains(":") == plurals) {
                names.add(plurals ? key.substring(0, key.indexOf(':')) : key);
            }
        }
        return names;
    }

    private static List<String> placeholders(String text) {
        List<String> found = new ArrayList<>();
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        Collections.sort(found);
        return found;
    }

    @Test
    public void everyTextIsTranslatedAndNoTranslationIsLeftOver() throws Exception {
        Map<String, String> english = texts("values");
        for (String folder : TRANSLATIONS) {
            Map<String, String> translated = texts(folder);
            assertEquals(folder + " strings", names(english, false), names(translated, false));
            assertEquals(folder + " plurals", names(english, true), names(translated, true));
        }
    }

    @Test
    public void translationsKeepThePlaceholders() throws Exception {
        Map<String, String> english = texts("values");
        for (String folder : TRANSLATIONS) {
            for (Map.Entry<String, String> text : texts(folder).entrySet()) {
                String name = text.getKey();
                String englishText = english.containsKey(name) ? english.get(name)
                        : english.get(name.substring(0, name.indexOf(':')) + ":other");
                assertEquals(folder + "/" + name, placeholders(Objects.requireNonNull(englishText)),
                        placeholders(text.getValue()));
            }
        }
    }

    @Test
    public void noTextIsEmpty() throws Exception {
        for (String folder : new String[]{"values", "values-ro", "values-hu"}) {
            for (Map.Entry<String, String> text : texts(folder).entrySet()) {
                assertFalse(folder + "/" + text.getKey() + " is empty", text.getValue().trim().isEmpty());
            }
        }
    }

    @Test
    public void pluralsHaveTheFormsOfEachLanguage() throws Exception {
        // Romanian has three forms (1, 2-19, 20+); English and Hungarian need "one" and "other"
        assertPluralForms("values", "one", "other");
        assertPluralForms("values-ro", "one", "few", "other");
        assertPluralForms("values-hu", "one", "other");
    }

    private static void assertPluralForms(String folder, String... quantities) throws Exception {
        Map<String, String> texts = texts(folder);
        for (String plural : names(texts, true)) {
            for (String quantity : quantities) {
                assertTrue(folder + "/" + plural + " has " + quantity, texts.containsKey(plural + ":" + quantity));
            }
        }
    }

    @Test
    public void layoutsShowNoHardCodedText() throws IOException {
        Pattern literal = Pattern.compile("android:(text|hint|contentDescription)=\"(?!@)[^\"]+\"");
        for (File layout : Objects.requireNonNull(new File(RES, "layout").listFiles())) {
            Matcher matcher = literal.matcher(read(layout));
            assertFalse(layout.getName() + ": " + (matcher.find() ? matcher.group() : ""), matcher.find(0));
        }
    }

    @Test
    public void javaCodeShowsNoHardCodedText() throws IOException {
        Pattern literal = Pattern.compile("makeText\\([^,]+,\\s*\"|\\.set(Text|Title|Message)\\(\"|Button\\(\"");
        for (File source : Objects.requireNonNull(new File(JAVA, "net/rolibrt/itp_notifier").listFiles())) {
            Matcher matcher = literal.matcher(read(source));
            assertFalse(source.getName() + ": " + (matcher.find() ? matcher.group() : ""), matcher.find(0));
        }
    }

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }
}
