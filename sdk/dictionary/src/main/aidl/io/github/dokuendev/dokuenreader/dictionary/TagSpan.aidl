package io.github.dokuendev.dokuenreader.dictionary;

/**
 * Marks a range of text as a "tag", such as a part-of-speech marker or similar, which the host
 * draws as a small rounded box behind the text.
 *
 * A TagSpan draws a box and nothing else. The host owns the corner radius, the padding, and the
 * border width, so tags look the same whichever plugin sends them.
 *
 * Rules:
 * - The text keeps the size, weight, and color that its StyledSpans give it, and hover text and
 *   links work on it as on any other text. A plugin that fills a tag should give its text a
 *   foregroundColor that is legible on the fill.
 * - Joining: when one tag's endIndex equals another's startIndex, the two are drawn as one box.
 *   The corners where they meet are square, and there is no gap between them. Any number of tags
 *   can be chained this way, for example a filled label joined to an outlined value. Joined tags
 *   can have different text sizes, such as a smaller label joined to a value in body text: the box
 *   is as tall as the largest text needs, and each smaller part is centered in it. Tags separated
 *   by at least one character are separate boxes, and the spacing between them is whatever that
 *   text is (normally a space).
 * - TagSpans must not overlap. The host drops a span that overlaps one that starts before it, or
 *   at the same index earlier in the array.
 * - A tag is meant to sit on one line. The host keeps a tag, and a chain of joined tags, on one
 *   line unless it is wider than the line.
 * - Continuation: a tag that ends up on more than one line (because it wrapped, or because it
 *   crosses a newline or a block boundary) is drawn as one box per piece. Only the tag's real
 *   start and end are rounded. An edge where the tag was cut is square, to show that the tag
 *   continues.
 * - Combining a tag with InlineStyle.textBackgroundColor on the same text is not useful, because
 *   the highlight is drawn over the box. Use one or the other.
 * - A PitchAccentSpan that overlaps a tag is shown as plain text, and the part of a tag over the
 *   base text of a RubySpan has no box.
 * - The host ignores a span when startIndex < 0, endIndex > text.length, or
 *   startIndex >= endIndex.
 * - Hosts older than 0.11.0 ignore tag spans and show the text with whatever its StyledSpans
 *   give it.
 *
 * Fields:
 * - startIndex, endIndex: The range of the tag in StyledText.text, inclusive and exclusive, as on
 *   every other span.
 * - color: ARGB. The fill of a filled tag, or the border of an outlined one. 0 means the host's
 *   default tag color, which depends on the theme.
 * - outlined: false draws a filled box, and true draws a border with no fill.
 *
 * @since 0.11.0
 */
parcelable TagSpan {
    /**
     * Start index in the text (inclusive).
     */
    int startIndex;

    /**
     * End index in the text (exclusive).
     */
    int endIndex;

    /**
     * ARGB color of the fill of a filled tag, or of the border of an outlined one. 0 means the
     * host's default tag color.
     */
    int color;

    /**
     * false draws a filled box, and true draws a border with no fill.
     */
    boolean outlined;
}
