package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight hand-crafted vector icons so the app does not bundle the ~12 MB
 * material-icons-extended library, keeping APK size minimal.
 */
object AppIcons {

    val Download: ImageVector by lazy {
        ImageVector.Builder(
            name = "Download",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                lineTo(12f, 15f)
                moveTo(7f, 10f)
                lineTo(12f, 15.5f)
                lineTo(17f, 10f)
                moveTo(4f, 19f)
                lineTo(20f, 19f)
            }
        }.build()
    }

    val Globe: ImageVector by lazy {
        ImageVector.Builder(
            name = "Globe",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2f)
                arcTo(10f, 10f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12f, 22f)
                arcTo(10f, 10f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12f, 2f)
                moveTo(2f, 12f)
                lineTo(22f, 12f)
                moveTo(12f, 2f)
                curveTo(14.8f, 5.2f, 16f, 8.5f, 16f, 12f)
                curveTo(16f, 15.5f, 14.8f, 18.8f, 12f, 22f)
                curveTo(9.2f, 18.8f, 8f, 15.5f, 8f, 12f)
                curveTo(8f, 8.5f, 9.2f, 5.2f, 12f, 2f)
            }
        }.build()
    }

    val FolderVideo: ImageVector by lazy {
        ImageVector.Builder(
            name = "FolderVideo",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 6f)
                curveTo(3f, 4.9f, 3.9f, 4f, 5f, 4f)
                lineTo(9.5f, 4f)
                lineTo(11.5f, 6.5f)
                lineTo(19f, 6.5f)
                curveTo(20.1f, 6.5f, 21f, 7.4f, 21f, 8.5f)
                lineTo(21f, 18f)
                curveTo(21f, 19.1f, 20.1f, 20f, 19f, 20f)
                lineTo(5f, 20f)
                curveTo(3.9f, 20f, 3f, 19.1f, 3f, 18f)
                close()
            }
        }.build()
    }

    val Paste: ImageVector by lazy {
        ImageVector.Builder(
            name = "Paste",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 4f)
                lineTo(15f, 4f)
                lineTo(15f, 6.5f)
                lineTo(9f, 6.5f)
                close()
                moveTo(15f, 5f)
                lineTo(18f, 5f)
                curveTo(19.1f, 5f, 20f, 5.9f, 20f, 7f)
                lineTo(20f, 19f)
                curveTo(20f, 20.1f, 19.1f, 21f, 18f, 21f)
                lineTo(6f, 21f)
                curveTo(4.9f, 21f, 4f, 20.1f, 4f, 19f)
                lineTo(4f, 7f)
                curveTo(4f, 5.9f, 4.9f, 5f, 6f, 5f)
                lineTo(9f, 5f)
            }
        }.build()
    }

    val LinkChain: ImageVector by lazy {
        ImageVector.Builder(
            name = "LinkChain",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10f, 13f)
                curveTo(10.8f, 13.8f, 12f, 14f, 13f, 13.5f)
                lineTo(17.5f, 9f)
                curveTo(18.8f, 7.7f, 18.8f, 5.5f, 17.5f, 4.2f)
                curveTo(16.2f, 2.9f, 14f, 2.9f, 12.7f, 4.2f)
                lineTo(10.5f, 6.4f)
                moveTo(14f, 11f)
                curveTo(13.2f, 10.2f, 12f, 10f, 11f, 10.5f)
                lineTo(6.5f, 15f)
                curveTo(5.2f, 16.3f, 5.2f, 18.5f, 6.5f, 19.8f)
                curveTo(7.8f, 21.1f, 10f, 21.1f, 11.3f, 19.8f)
                lineTo(13.5f, 17.6f)
            }
        }.build()
    }

    val Pause: ImageVector by lazy {
        ImageVector.Builder(
            name = "Pause",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6f, 5f)
                lineTo(10f, 5f)
                lineTo(10f, 19f)
                lineTo(6f, 19f)
                close()
                moveTo(14f, 5f)
                lineTo(18f, 5f)
                lineTo(18f, 19f)
                lineTo(14f, 19f)
                close()
            }
        }.build()
    }

    val MusicNote: ImageVector by lazy {
        ImageVector.Builder(
            name = "MusicNote",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 18f)
                lineTo(9f, 5f)
                lineTo(20f, 3.5f)
                lineTo(20f, 16f)
                moveTo(6f, 18f)
                arcTo(3f, 3f, 0f, true, false, 6f, 17.99f)
                moveTo(17f, 16f)
                arcTo(3f, 3f, 0f, true, false, 17f, 15.99f)
            }
        }.build()
    }

    val VideoFilm: ImageVector by lazy {
        ImageVector.Builder(
            name = "VideoFilm",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 6f)
                curveTo(3f, 4.9f, 3.9f, 4f, 5f, 4f)
                lineTo(15f, 4f)
                curveTo(16.1f, 4f, 17f, 4.9f, 17f, 6f)
                lineTo(17f, 18f)
                curveTo(17f, 19.1f, 16.1f, 20f, 15f, 20f)
                lineTo(5f, 20f)
                curveTo(3.9f, 20f, 3f, 19.1f, 3f, 18f)
                close()
                moveTo(17f, 10f)
                lineTo(21.5f, 7.5f)
                lineTo(21.5f, 16.5f)
                lineTo(17f, 14f)
            }
        }.build()
    }
}
