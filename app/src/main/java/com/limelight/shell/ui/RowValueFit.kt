package com.limelight.shell.ui

/**
 * Where a [SettingRow]'s value stands in a narrow list ([LocalRowValueUnder]): beside its name at the right, exactly as in a wide list,
 * whenever the name and the value fit on one line of that row; under the name only when they do not (owner, 2026-12-18). Stage px at
 * interface size 1; the room keeps the row's side paddings, its icon and the gaps, so the focus air of the list (L11/L13) is untouched.
 */
internal object RowValueFit {
    /** The row's side padding, its icon column (a compact row's narrower) and the gap after the icon and between the name and the value. */
    const val PADDING = 26f
    const val ICON = 52f
    const val ICON_COMPACT = 44f
    const val GAP = 22f

    /**
     * A choice: its two arrows (a 30 px glyph each) 12 px from its label. In a wide list the label is at most [CHOICE_LABEL] (a compact
     * stage [CHOICE_LABEL_TIGHT]); in a narrow list it has its natural width, beside the name or under it, never cut where the row has room.
     */
    const val ARROW = 30f
    const val VALUE_GAP = 12f
    const val CHOICE_LABEL = 360f
    const val CHOICE_LABEL_TIGHT = 260f

    /** A slider: its track ([SLIDER_TRACK] × `compactScale`), 12 px, then its number ([SLIDER_NUMBER], a compact stage [SLIDER_NUMBER_TIGHT]). */
    const val SLIDER_TRACK = 220f
    const val SLIDER_NUMBER = 160f
    const val SLIDER_NUMBER_TIGHT = 130f

    /**
     * A row that does not fit one line stacks (owner, 2026-12-19; prototype `build/stacked-row-proto`, variant A "selector pill"): the name,
     * [STACK_GAP] under it the value in a full-width pill [PILL_HEIGHT] high with [PILL_PADDING] inside its ends (a choice's arrows at the
     * ends, a slider's track inset [PILL_TRACK_INSET] more so the focused knob's halo stays inside), [STACK_GAP] under it the impact chips.
     * The pill's fill is the text colour at [PILL_FILL] ([PILL_FILL_FOCUSED] on the focused row), its edge the line colour (accent2 at
     * [PILL_EDGE_FOCUSED] on the focused row). Stage px, not scaled with a compact stage: the pill holds 25 px text and 30 px arrows.
     */
    const val PILL_HEIGHT = 56f
    const val PILL_PADDING = 14f
    const val PILL_TRACK_INSET = 14f
    const val STACK_GAP = 10f
    const val PILL_FILL = .06f
    const val PILL_FILL_FOCUSED = .10f
    const val PILL_EDGE_FOCUSED = .45f

    /** The width the name and the value share in a row [rowWidth] wide: its side paddings, its icon and the gap after the icon taken off. */
    fun room(rowWidth: Float, compactScale: Float, compactRow: Boolean = false): Float =
        rowWidth - (2f * PADDING + (if (compactRow) ICON_COMPACT else ICON) + GAP) * compactScale

    /**
     * True when the name ([name] wide), [gap] ([GAP] × `compactScale`) and the value ([value], at its natural width) do not fit [room]: the
     * value goes under the name. Any one unit for all four.
     */
    fun under(room: Float, name: Float, value: Float, gap: Float): Boolean = name + gap + value > room
}
