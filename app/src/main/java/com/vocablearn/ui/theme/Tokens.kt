package com.vocablearn.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * One corner language for the whole app: child-friendly softness that still reads as
 * Material. Screens should prefer `MaterialTheme.shapes.*` over ad-hoc radii so a card's
 * roundness means the same thing everywhere.
 */
val VocabShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** 4dp rhythm tokens — keeps vertical/horizontal spacing consistent across screens. */
object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val huge = 32.dp
}

/** Shared layout limits so phone and tablet screens agree on reading widths. */
object Sizes {
    /** Content column cap: keeps phone layouts from stretching on tablets. */
    val contentMaxWidth = 720.dp

    /** Learning/practice column cap: narrower so a quiz card stays a comfortable read. */
    val practiceMaxWidth = 640.dp

    /** Minimum comfortable touch target (also used as `heightIn` floor). */
    val touchTarget = 48.dp
}
