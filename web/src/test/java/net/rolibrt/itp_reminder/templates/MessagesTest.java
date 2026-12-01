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
     * Formal verb forms (imperative or second person plural) that a text of the site could use. Only these
     * verbs are found: a general ending such as "-ați" or "-iți" also finds the informal "you" of verbs with a
     * stem in -t ("să trimiți", "repeți") and plural nouns and participles (soldați, "utilizatori blocați").
     * The verbs that are also a usual plural participle on this site (conectați, înregistrați, blocați) are
     * not in the list. A listed verb that is used as a participle ("utilizatori selectați") must be reworded.
     */
    private static final List<String> FORMAL_ROMANIAN_VERBS = List.of("alegeți", "introduceți", "folosiți",
            "corectați", "salvați", "încercați", "reîncercați", "verificați", "selectați", "apăsați", "contactați",
            "completați", "confirmați", "reveniți", "trimiteți", "accesați", "adăugați", "ștergeți", "modificați",
            "importați", "exportați", "așteptați", "scanați", "activați", "dezactivați", "coborâți", "hotărâți",
            "editați", "căutați", "schimbați", "descărcați", "deschideți", "închideți", "rețineți",
            "aveți", "sunteți", "puteți", "doriți", "vreți", "faceți", "dați");

    /**
     * The formal "you" of Romanian, found in a text after {@link #withCommaBelow}. The pattern finds:
     * <ul>
     *     <li>the pronouns dumneavoastră, d-voastră, dvs. (with or without the period) and dv. (with the
     *     period), also without diacritics (dumneavoastra);</li>
     *     <li>the clitic "vă" ("Vă rugăm", "Conectați-vă"); without the diacritic, "va" only before a verb
     *     in the first person ("va rugam", "va multumim", "va rog") or after a hyphen ("conectati-va"), as
     *     "va" is also the auxiliary of the future tense ("va fi", "va trebui"), which is not formal;</li>
     *     <li>the clitic "vi" before "se" or "s-" or with a hyphen ("Vi se va trimite", "Vi s-a trimis",
     *     "vi-l"), and "v-" before a letter ("V-am trimis", "v-ați"); "VI" in capitals is a Roman number;</li>
     *     <li>the auxiliary "ați" as a word ("Ați introdus"); without the diacritic, "ati" or "Ati" before a
     *     word ("Ati introdus"), as "ATI" is also an abbreviation;</li>
     *     <li>the verbs of {@link #FORMAL_ROMANIAN_VERBS}, with or without each diacritic (Ștergeți, Stergeti),
     *     also with a clitic after a hyphen (importați-l, Salvați-le, Trimiteți-o, Adăugați-i), because \b
     *     ends the word at the hyphen.</li>
     * </ul>
     * Not found: the informal "you" (să trimiți, Dacă repeți, Alege, importă-l), plural nouns and
     * participles (soldați, invitați, poeți, "utilizatori conectați"), and a formal verb that is not in the
     * list. (?U): \b and case folding for ă, â, î, ș, ț.
     */
    private static final Pattern FORMAL_ROMANIAN = Pattern.compile("(?iU)"
            + "\\b(?:" + withOrWithoutDiacritics("dumneavoastră") + "|" + withOrWithoutDiacritics("d-voastră")
            + "|dvs|vă|ați)\\b|\\bdvs?\\."
            + "|\\bva\\s+(?:rog|voi|\\p{L}+m)\\b|-va\\b"
            + "|\\b(?-i:[Vv]i)(?:\\s+se\\b|\\s+s-|-)|\\bv-\\p{L}"
            + "|\\b(?-i:[Aa]ti)\\s+\\p{L}"
            + "|\\b(?:" + String.join("|", FORMAL_ROMANIAN_VERBS.stream().map(MessagesTest::withOrWithoutDiacritics).toList())
            + ")\\b");

    /** The word as a regular expression in which each letter with a diacritic can also be the letter without it. */
    private static String withOrWithoutDiacritics(String word) {
        StringBuilder regex = new StringBuilder();
        for (char letter : word.toCharArray()) {
            regex.append(switch (letter) {
                case 'ă', 'â' -> "[" + letter + "a]";
                case 'î' -> "[îi]";
                case 'ș' -> "[șs]";
                case 'ț' -> "[țt]";
                default -> String.valueOf(letter);
            });
        }
        return regex.toString();
    }

    /** ş and ţ with a cedilla (U+015F, U+0163: older keyboards and fonts) as ș and ț with a comma below. */
    private static String withCommaBelow(String text) {
        return text.replace('ş', 'ș').replace('Ş', 'Ș').replace('ţ', 'ț').replace('Ţ', 'Ț');
    }

    private static boolean formalRomanian(String text) {
        return FORMAL_ROMANIAN.matcher(withCommaBelow(text)).find();
    }

    @Test
    void theFormalRomanianCheckFindsTheFormalYou() {
        assertThat(List.of("Alegeți o dată", "Ați introdus un cod greșit", "Salvați, apoi importați-l", "contul dvs.",
                "Vă rugăm", "dumneavoastră", "V-am trimis", "v-ați conectat", "Conectați-vă din nou",
                // ş and ţ with a cedilla
                "Alegeţi o dată", "Aţi introdus", "Ştergeţi vehiculul",
                // verbs in -âți
                "Coborâți", "Hotărâți",
                // the clitic "vi"
                "Vi se va trimite un cod", "Vi s-a trimis un cod", "Vi-l trimitem",
                // without diacritics, and the short forms
                "dumneavoastra", "Va rugam", "va multumim", "Va rog", "Conectati-va", "D-voastră", "contul d-voastra",
                "contul Dv.", "contul dvs", "Ati introdus un cod gresit", "Alegeti o data", "Stergeti vehiculul",
                "Incercati din nou", "Introduceți codul",
                // the listed verbs with a clitic
                "Salvați-le", "Trimiteți-o", "Adăugați-i", "importati-l",
                "Nu aveți permisiunea", "Sunteți sigur?", "Puteți alege"))
                .allSatisfy(text -> assertThat(formalRomanian(text)).as(text).isTrue());
    }

    @Test
    void theFormalRomanianCheckDoesNotFindTheInformalYouOrPluralNouns() {
        assertThat(List.of("Alege o dată", "Introdu codul", "importă-l", "Contul tău", "câți", "clienți",
                "băieți", "frați", "Ai introdus",
                // the informal "you" of verbs with a stem in -t, also with a cedilla
                "Trebuie să trimiți mesajul", "Dacă repeți parola", "Ce permiți", "îl transmiți", "Dacă omiți un câmp",
                "Când bați", "să trimiţi",
                // plural nouns and participles
                "soldați", "avocați", "candidați", "invitați", "angajați", "poeți", "utilizatori conectați",
                "utilizatori înregistrați", "utilizatori blocați",
                // the future tense, a Roman number, an abbreviation, a word with "v-" inside
                "Codul va fi trimis", "la reactivare va trebui să scanezi", "Codul va expira", "Capitolul VI se termină",
                "secția ATI a spitalului", "TV-ul"))
                .allSatisfy(text -> assertThat(formalRomanian(text)).as(text).isFalse());
    }

    @Test
    void romanianTextsUseTheInformalYouAsTheRestOfTheSite() {
        Properties romanian = LANGUAGES.get("messages_ro.properties");

        // "Contul tău", "Alege", "Introdu codul": a formal text in between reads as another author
        assertThat(romanian.stringPropertyNames()).allSatisfy(key ->
                assertThat(formalRomanian(romanian.getProperty(key))).as(key + ": " + romanian.getProperty(key)).isFalse());
    }

    /** Polite imperatives without an object (Jelentkezzen be, Válasszon, Lépjen be): formal wherever they are. */
    private static final String POLITE_IMPERATIVE = "(?:Jelentkezz|Lépj|Válassz|Kattints|Próbálj|Írj|Adj|Várj|Használj"
            + "|Ellenőrizz|Javíts|Olvass|Kérj|Nyomj)(?:on|en)|Töltsön";
    /**
     * Polite imperatives with an object (Használja, Adja meg, Válassza ki). Elsewhere than at the start of a
     * sentence or after a comma, the same word is the third person ("a kinézet ... a világos témát használja").
     */
    private static final String POLITE_IMPERATIVE_WITH_OBJECT = "(?:Használj|Adj|Válassz|Próbálj|Írj|Javíts|Olvass"
            + "|Kapcsolj|Nyomj)a|(?:Ellenőrizz|Tölts|Kérj|Engedélyezz)e";

    /**
     * The formal "you" of Hungarian: the pronoun Ön in any form (ön, Önök, Önnel, Önnek, Önt, Öné), "Kérem"
     * (the formal "please"; the informal one is "Kérlek", and "Kérjük" goes with both), and the polite
     * imperatives of the two lists above. The lists name the verbs that a text of the site would use; a text
     * with another formal verb is not found. (?iU): case folding and \b for ö, é, í.
     */
    private static final Pattern FORMAL_HUNGARIAN = Pattern.compile("(?iU)\\bön(?:ök)?(?:t|et|nek|nel|kel|é|ké|re|ről"
            + "|től|höz|nél)?\\b|\\bkérem\\b|\\b(?:" + POLITE_IMPERATIVE + ")\\b"
            + "|(?:^|[.!?:;,]\\s*)(?:" + POLITE_IMPERATIVE_WITH_OBJECT + ")\\b");

    @Test
    void theFormalHungarianPatternFindsTheFormalYouButNotTheInformalYouOrTheThirdPerson() {
        assertThat(List.of("Nem dátum. Használja az év-hónap-nap formátumot", "Adja meg a kódot",
                "Kérem, adja meg a kódot.", "Jelentkezzen be újra.", "Kérjük, válasszon egy fájlt.", "Lépjen be.",
                "Ön kijelentkezett.", "ön kijelentkezett", "Önök", "Önnel", "Önnek", "Önt", "Öné a döntés"))
                .allSatisfy(text -> assertThat(text).containsPattern(FORMAL_HUNGARIAN));
        assertThat(List.of("Nem dátum. Használd az év-hónap-nap formátumot", "Add meg a kódot", "Kérlek, add meg a kódot.",
                "Kérjük, próbáld újra.", "Jelentkezz be újra.", "Válassz egy fájlt.", "Lépj be.",
                "A klasszikus kinézet mindig a világos témát használja.", "Önkéntes", "önálló"))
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
