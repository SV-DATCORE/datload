package com.svdatcore.datload.resources.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Datload logo, drawn on a 64x64 grid.
 * Same geometry as assets/logo/app_logo_with_background.svg and scripts/branding/generate_icons.py.
 */
private const val GRID = 64f
private const val TILE_RADIUS = 14f
private const val D_STROKE = 5f
private const val ARROW_STROKE = 4.5f

private val TilePurple = Color(0xFF3C3489)
private val DLavender = Color(0xFFAFA9EC)
private val ArrowWhite = Color(0xFFFFFFFF)

/** Full-colour logo: purple tile, lavender "D", white download arrow. */
val DatloadIcons.AppIcon: ImageVector
    get() {
        _AppIcon?.let { return it }
        return datloadLogo(
            name = "AppIcon",
            withTile = true,
            letterColor = DLavender,
            arrowColor = ArrowWhite,
        ).also { _AppIcon = it }
    }

/**
 * Glyph only ("D" and arrow, no tile), for places where the system paints the icon
 * in a single colour, such as the macOS menu bar.
 */
val DatloadIcons.AppIconMonochrome: ImageVector
    get() {
        _AppIconMonochrome?.let { return it }
        return datloadLogo(
            name = "AppIconMonochrome",
            withTile = false,
            letterColor = Color.Black,
            arrowColor = Color.Black,
        ).also { _AppIconMonochrome = it }
    }

private fun datloadLogo(
    name: String,
    withTile: Boolean,
    letterColor: Color,
    arrowColor: Color,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 48.dp,
    defaultHeight = 48.dp,
    viewportWidth = GRID,
    viewportHeight = GRID,
).apply {
    if (withTile) {
        path(fill = SolidColor(TilePurple)) { roundedTile() }
    }
    path(
        stroke = SolidColor(letterColor),
        strokeLineWidth = D_STROKE,
        strokeLineJoin = StrokeJoin.Round,
    ) { letterD() }
    path(
        stroke = SolidColor(arrowColor),
        strokeLineWidth = ARROW_STROKE,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ) { downloadArrow() }
}.build()

private fun PathBuilder.roundedTile() {
    val r = TILE_RADIUS
    moveTo(r, 0f)
    horizontalLineTo(GRID - r)
    arcTo(r, r, 0f, false, true, GRID, r)
    verticalLineTo(GRID - r)
    arcTo(r, r, 0f, false, true, GRID - r, GRID)
    horizontalLineTo(r)
    arcTo(r, r, 0f, false, true, 0f, GRID - r)
    verticalLineTo(r)
    arcTo(r, r, 0f, false, true, r, 0f)
    close()
}

private fun PathBuilder.letterD() {
    moveTo(17f, 13f)
    horizontalLineTo(29f)
    arcTo(19f, 19f, 0f, false, true, 29f, 51f)
    horizontalLineTo(17f)
    close()
}

private fun PathBuilder.downloadArrow() {
    moveTo(30f, 21f)
    verticalLineTo(40f)
    moveTo(23f, 33f)
    lineTo(30f, 40f)
    lineTo(37f, 33f)
}

@Suppress("ObjectPropertyName")
private var _AppIcon: ImageVector? = null

@Suppress("ObjectPropertyName")
private var _AppIconMonochrome: ImageVector? = null
