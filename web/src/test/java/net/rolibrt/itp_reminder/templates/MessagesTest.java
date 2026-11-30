package net.rolibrt.itp_reminder.templates;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** The texts in English, Romanian and Hungarian, and the text keys the templates use. */
class MessagesTest {

    /** A fixed key, with or without arguments: #{display.title}, #{expiry.daysLeft(${n})}, #messages.msg('format.date') */
    private static final Pattern KEY = Pattern.compile("#\\{([A-Za-z0-9_.-]+)[(}]|#messages\\.msg\\('([A-Za-z0-9_.-]+)'\\)");
    /** The fixed start of a key with a variable end: #{display.theme.__${option}__} */
    private static final Pattern KEY_PREFIX = Pattern.compile("#\\{([A-Za-z0-9_.]+)__\\$\\{");

    private static final Map<String, Properties> LANGUAGES = new LinkedHashMap<>();

    @BeforeAll
    static void readMessages() throws IOException {
        for (String file : new String[]{"messages.properties", "messages_ro.properties", "messages_hu.properties"}) {
            Properties texts = new Properties();
            try (Reader reader = new InputStreamReader(new ClassPathResource(file).getInputStream(), StandardCharsets.UTF_8)) {
                texts.load(reader);
            }
            LANGUAGES.put(file, texts);
        }
    }

    private static Properties english() {
        return LANGUAGES.get("messages.properties");
    }

    @Test
    void everyLanguageHasTheSameKeys() {
        Set<String> englishKeys = english().stringPropertyNames();
        assertThat(englishKeys).isNotEmpty();
        LANGUAGES.forEach((file, texts) -> assertThat(texts.stringPropertyNames()).as(file)
                .containsExactlyInAnyOrderElementsOf(englishKeys));
    }

    @Test
    void noTextIsEmpty() {
        LANGUAGES.forEach((file, texts) -> texts.stringPropertyNames().forEach(key ->
                assertThat(texts.getProperty(key)).as(file + ": " + key).isNotBlank()));
    }

    @Test
    void theVehicleFormsSayVehicleAsTheMenuDoes() {
        Map<String, String> word = Map.of("messages.properties", "vehicle",
                "messages_ro.properties", "vehicul", "messages_hu.properties", "jármű");
        LANGUAGES.forEach((file, texts) -> {
            for (String key : new String[]{"title.addEntry", "title.editEntry", "entries.addTitle", "entries.editTitle",
                    "entries.addSubtitle", "entries.editSubtitle"}) {
                assertThat(texts.getProperty(key)).as(file + ": " + key)
                        .containsIgnoringCase(word.get(file)).doesNotContainIgnoringCase("entry");
            }
        });
    }

    /**
     * The formal "you" of Romanian: verbs such as Alegeți, Introduceți, importați-l, the auxiliary
     * "Ați" ("Ați introdus"), and dumneavoastră, dvs., vă. A plural noun with the same ending (băieți,
     * frați) is not a verb; a plural participle ("utilizatori blocați") must be reworded. (?U): \b and
     * case folding for ă, ț, ș.
     */
    private static final Pattern FORMAL_ROMANIAN = Pattern.compile(
            "(?iU)\\b(?!(?:băieți|bărbați|frați|pereți)\\b)(?:\\p{L}*(?:eți|ați|iți)|dumneavoastră|dvs|vă)\\b|\\bv-");

    @Test
    void theFormalRomanianPatternFindsTheFormalYouButNotPluralNouns() {
        assertThat(List.of("Alegeți o dată", "Ați introdus un cod greșit", "Salvați, apoi importați-l",
                "contul dvs.", "Vă rugăm", "dumneavoastră", "V-am trimis"))
                .allSatisfy(text -> assertThat(text).containsPattern(FORMAL_ROMANIAN));
        assertThat(List.of("Alege o dată", "Introdu codul", "importă-l", "Contul tău", "câți", "clienți",
                "băieți", "frați", "Ai introdus"))
                .allSatisfy(text -> assertThat(text).doesNotContainPattern(FORMAL_ROMANIAN));
    }

    @Test
    void romanianTextsUseTheInformalYouAsTheRestOfTheSite() {
        Properties romanian = LANGUAGES.get("messages_ro.properties");

        // "Contul tău", "Alege", "Introdu codul": a formal text in between reads as another author
        assertThat(romanian.stringPropertyNames()).allSatisfy(key ->
                assertThat(romanian.getProperty(key)).as(key).doesNotContainPattern(FORMAL_ROMANIAN));
    }

    /**
     * The formal "you" of Hungarian: the polite imperative at the start of a sentence (Használja, Adja
     * meg, Válassza) and the pronoun Ön. A lower-case "használja" after its subject is the third person
     * ("a kinézet ... a világos témát használja"), so the check looks only at a capitalized verb.
     */
    private static final Pattern FORMAL_HUNGARIAN = Pattern.compile("(?U)(?:^|[.!?:]\\s+)(?:Használja|Adja|Válassza"
            + "|Próbálja|Írja|Ellenőrizze|Töltse|Javítsa|Olvassa|Kattintson|Kérjük)\\b|\\b(?:Ön|Önnek|Önt)\\b");

    @Test
    void theFormalHungarianPatternFindsThePoliteImperativeButNotTheThirdPerson() {
        assertThat(List.of("Nem dátum. Használja az év-hónap-nap formátumot", "Adja meg a kódot", "Ön kijelentkezett"))
                .allSatisfy(text -> assertThat(text).containsPattern(FORMAL_HUNGARIAN));
        assertThat(List.of("Nem dátum. Használd az év-hónap-nap formátumot", "Add meg a kódot",
                "A klasszikus kinézet mindig a világos témát használja.", "Önkéntes"))
                .allSatisfy(text -> assertThat(text).doesNotContainPattern(FORMAL_HUNGARIAN));
    }

    @Test
    void hungarianTextsUseTheInformalYouAsTheRestOfTheSite() {
        Properties hungarian = LANGUAGES.get("messages_hu.properties");

        // "Add meg a kódot", "Használd ...": a formal text in between reads as another author
        assertThat(hungarian.stringPropertyNames()).allSatisfy(key ->
                assertThat(hungarian.getProperty(key)).as(key).doesNotContainPattern(FORMAL_HUNGARIAN));
    }

    @Test
    void everyKeyInTheTemplatesHasAText() throws IOException {
        Set<String> keys = new TreeSet<>();
        Set<String> prefixes = new TreeSet<>();
        for (Resource template : new PathMatchingResourcePatternResolver().getResources("classpath:templates/**/*.html")) {
            String html = template.getContentAsString(StandardCharsets.UTF_8);
            collect(KEY.matcher(html), keys);
            collect(KEY_PREFIX.matcher(html), prefixes);
        }
        Set<String> texts = english().stringPropertyNames();

        assertThat(keys).isNotEmpty();
        assertThat(texts).containsAll(keys);
        assertThat(prefixes).allSatisfy(prefix ->
                assertThat(texts).as("keys starting with " + prefix).anyMatch(key -> key.startsWith(prefix)));
    }

    /** Adds the first group that matched (the patterns have one key group per alternative). */
    private static void collect(Matcher matcher, Set<String> into) {
        while (matcher.find()) {
            for (int group = 1; group <= matcher.groupCount(); group++) {
                if (matcher.group(group) != null) {
                    into.add(matcher.group(group));
                    break;
                }
            }
        }
    }
}
