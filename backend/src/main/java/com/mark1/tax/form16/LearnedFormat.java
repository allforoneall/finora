package com.mark1.tax.form16;

import java.util.Map;

/**
 * A Form 16 layout learned from Case 3 uploads: the caption each figure is printed under, normalised by
 * {@link Captions#normalise}. A PDF uses this format only when every one of its captions is printed in it.
 */
public record LearnedFormat(int caseNumber, Map<String, String> captions) {

    public LearnedFormat {
        captions = Map.copyOf(captions);
    }

    public String formatCase() {
        return Form16Case.of(caseNumber);
    }
}
