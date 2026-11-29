package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Android backup and device transfer copy everything as before, also the settings (app_settings),
 * but never the marks that wait for the server (pending_marks.xml): restored on another phone they
 * would mark vehicles that this phone never sent an SMS to.
 */
public class BackupRulesTest {

    private static final File XML = new File("src/main/res/xml");

    private static Element root(String file) throws Exception {
        return DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new File(XML, file)).getDocumentElement();
    }

    /** The section has no include (so everything else stays in) and excludes only pending_marks.xml. */
    private static void assertOnlyThePendingMarksAreLeftOut(Element section, String name) {
        assertEquals(name + ": no include, everything else is copied", 0,
                section.getElementsByTagName("include").getLength());
        NodeList excludes = section.getElementsByTagName("exclude");
        assertEquals(name + ": one exclude", 1, excludes.getLength());
        Element exclude = (Element) excludes.item(0);
        assertEquals(name, "sharedpref", exclude.getAttribute("domain"));
        assertEquals(name, PendingMarks.PREFS_NAME + ".xml", exclude.getAttribute("path"));
    }

    @Test
    public void androidElevenAndOlderBackUpEverythingButThePendingMarks() throws Exception {
        assertOnlyThePendingMarksAreLeftOut(root("backup_rules.xml"), "full-backup-content");
    }

    @Test
    public void androidTwelveAndNewerCopyEverythingButThePendingMarks() throws Exception {
        Element rules = root("data_extraction_rules.xml");
        for (String section : new String[]{"cloud-backup", "device-transfer"}) {
            NodeList found = rules.getElementsByTagName(section);
            assertEquals(section, 1, found.getLength());
            assertOnlyThePendingMarksAreLeftOut((Element) found.item(0), section);
        }
    }

    @Test
    public void theManifestUsesBothRuleFiles() throws Exception {
        String manifest = new String(Files.readAllBytes(new File("src/main/AndroidManifest.xml").toPath()),
                StandardCharsets.UTF_8);
        assertTrue(manifest.contains("android:allowBackup=\"true\""));
        assertTrue(manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""));
        assertTrue(manifest.contains("android:fullBackupContent=\"@xml/backup_rules\""));
    }
}
