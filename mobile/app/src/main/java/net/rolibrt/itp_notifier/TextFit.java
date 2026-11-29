package net.rolibrt.itp_notifier;

/** Finds a text size at which no word of a label is wider than the space for it. No Android code. */
final class TextFit {

    /** The width of a word at a text size, in the same unit as the space. */
    interface WordWidth {
        float of(String word, float textSize);
    }

    private TextFit() {
    }

    /**
     * The largest text size, from maxSize down in steps, at which every word of the text fits on one
     * line of the given width; minSize when even that is too wide. Lines can still break between words.
     */
    static float largestSizeWithoutBrokenWords(String text, float maxSize, float minSize, float step,
                                               float width, WordWidth wordWidth) {
        String[] words = text.trim().split("\\s+");
        for (float size = maxSize; size > minSize; size -= step) {
            if (allFit(words, size, width, wordWidth)) {
                return size;
            }
        }
        return minSize;
    }

    private static boolean allFit(String[] words, float size, float width, WordWidth wordWidth) {
        for (String word : words) {
            if (wordWidth.of(word, size) > width) {
                return false;
            }
        }
        return true;
    }
}
