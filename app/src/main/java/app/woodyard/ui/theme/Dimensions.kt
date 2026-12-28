package app.woodyard.ui.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.dp

/** Shared frame and control sizes. Feature-specific layouts can choose their own insets. */
object WySize {
    val Gutter = 16.dp
    /** Inside a card of words or figures. */
    val PagePadding = PaddingValues(horizontal = Gutter, vertical = 14.dp)
    /** Around the content of every screen, so the space under the header is the same everywhere. */
    val ScreenPadding = PaddingValues(start = Gutter, end = Gutter, top = 4.dp, bottom = Gutter)
    val CardRadius = 20.dp
    val Header = 60.dp
    /** Photo beside the name in a detail page's header. */
    val HeaderPhoto = 40.dp
    val Navigation = 64.dp
    val SheetRadius = 28.dp
    /** The most a sheet with a long list or form takes. */
    val TallSheet = 640.dp
    /** How far a bottom bar covers the page, so the page shows in its round corners. */
    val BarOverlap = 24.dp
    /** Between the cards of a page. */
    val CardGap = 14.dp
    /** Around what is in a list row. */
    val RowPadding = PaddingValues(horizontal = Gutter, vertical = 12.dp)
    /** Between a picture and the words beside it, and between the parts of a card. */
    val SectionGap = 12.dp
    /** Between boxes, buttons and small cards beside each other. */
    val FieldGap = 10.dp
    /** Between small things that belong together: a label and its chips, the lines of a sum. */
    val LabelGap = 8.dp
    /** Between the boxes of a form, and above its button: room for the small label on the edge of each box. */
    val FormGap = 14.dp
    /** A row straight on a sheet, in line with its title. A sheet is a white card already, so it never holds another one. */
    val SheetRow = PaddingValues(vertical = 12.dp)
    /** Extra room above the button that ends a form or a sheet, so it stands apart from the last box. */
    val SubmitGap = 6.dp
    /** Extra room above a dashed "+ Add" button, so it does not crowd the field over it. */
    val AddGap = 8.dp
}

/** Milliseconds. Compose applies the user's animation duration scale. */
object WyMotion {
    const val Press = 80
    const val Toggle = 150
    const val Segment = 180
    const val Tab = 220
    const val Sheet = 220
    const val Step = 190
    const val FadeIn = 180
    const val FadeOut = 140
    const val Enter = 240
    const val Pulse = 900
}
