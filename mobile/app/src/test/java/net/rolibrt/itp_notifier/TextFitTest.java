package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The text size of a classic button label, with a fake width: half the text size per letter. */
public class TextFitTest {

    private static final TextFit.WordWidth HALF_SIZE_PER_LETTER = (word, size) -> word.length() * size / 2;

    private static float size(String label, float width) {
        return TextFit.largestSizeWithoutBrokenWords(label, 17, 11, 0.5f, width, HALF_SIZE_PER_LETTER);
    }

    @Test
    public void aLabelThatFitsKeepsItsSize() {
        assertEquals(17, size("Select all", 100), 0.001); // "Select": 6 × 8.5 = 51
        assertEquals(17, size("Settings", 68), 0.001);    // exactly the width
    }

    @Test
    public void aLongWordMakesTheTextSmallerUntilItFits() {
        // "Beállítások": 11 letters; 11 × 15 / 2 = 82.5 ≤ 85, 11 × 15.5 / 2 = 85.25 > 85
        assertEquals(15, size("Beállítások", 85), 0.001);
        // Only the longest word counts: the other words go to the next line
        assertEquals(15, size("Összes Beállítások", 85), 0.001);
    }

    @Test
    public void theTextNeverGetsSmallerThanTheMinimum() {
        assertEquals(11, size("Tesztküldésekkelszerűen", 20), 0.001);
    }

    @Test
    public void spacesAroundTheLabelDoNotCount() {
        assertEquals(17, size("  Send SMS  ", 40), 0.001);
    }
}
