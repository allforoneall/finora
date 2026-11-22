package com.mark1.tax.form16;

import java.util.List;

/** The layouts learned so far; the parser tries them before falling back to the label reader. */
@FunctionalInterface
public interface FormatSource {

    FormatSource NONE = List::of;

    List<LearnedFormat> active();
}
