package com.probob.ctrlphone.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object ReplockIcons {

    val Bolt: ImageVector by lazy {
        strokeIcon("ReplockBolt") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(13f, 2f)
                lineTo(4.5f, 13.5f)
                horizontalLineTo(12f)
                lineTo(11f, 22f)
                lineTo(19.5f, 10.5f)
                horizontalLineTo(12f)
                close()
            }
        }
    }

    val Lock: ImageVector by lazy {
        strokeIcon("ReplockLock") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 11f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 20f, 13f)
                verticalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 18f, 21f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 4f, 19f)
                verticalLineTo(13f)
                arcTo(2f, 2f, 0f, false, true, 6f, 11f)
                close()
                moveTo(8f, 11f)
                verticalLineTo(7f)
                arcTo(4f, 4f, 0f, false, true, 16f, 7f)
                verticalLineTo(11f)
            }
        }
    }

    val Home: ImageVector by lazy {
        strokeIcon("ReplockHome") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 10.5f)
                lineTo(12f, 3f)
                lineTo(21f, 10.5f)
                verticalLineTo(19.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 19.5f, 21f)
                horizontalLineTo(4.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 3f, 19.5f)
                close()
                moveTo(9.5f, 21f)
                verticalLineTo(14f)
                horizontalLineTo(14.5f)
                verticalLineTo(21f)
            }
        }
    }

    val AppsGrid: ImageVector by lazy {
        strokeIcon("ReplockAppsGrid") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Top-left
                moveTo(4f, 4f)
                horizontalLineTo(10f)
                verticalLineTo(10f)
                horizontalLineTo(4f)
                close()
                // Top-right
                moveTo(14f, 4f)
                horizontalLineTo(20f)
                verticalLineTo(10f)
                horizontalLineTo(14f)
                close()
                // Bottom-left
                moveTo(4f, 14f)
                horizontalLineTo(10f)
                verticalLineTo(20f)
                horizontalLineTo(4f)
                close()
                // Bottom-right
                moveTo(14f, 14f)
                horizontalLineTo(20f)
                verticalLineTo(20f)
                horizontalLineTo(14f)
                close()
            }
        }
    }

    val Sliders: ImageVector by lazy {
        strokeIcon("ReplockSliders") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 7f)
                horizontalLineTo(20f)
                moveTo(4f, 17f)
                horizontalLineTo(20f)
                moveTo(9f, 4f)
                verticalLineTo(10f)
                moveTo(15f, 14f)
                verticalLineTo(20f)
            }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("ReplockSearch") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(11f, 4f)
                arcTo(7f, 7f, 0f, true, true, 10.99f, 4f)
                moveTo(16.2f, 16.2f)
                lineTo(20.5f, 20.5f)
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("ReplockCheck") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 12.5f)
                lineTo(9.8f, 17.3f)
                lineTo(19f, 7.5f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("ReplockShield") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2.5f)
                lineTo(19.5f, 5.5f)
                verticalLineTo(11.5f)
                curveTo(19.5f, 16.4f, 16.3f, 20.1f, 12f, 21.5f)
                curveTo(7.7f, 20.1f, 4.5f, 16.4f, 4.5f, 11.5f)
                verticalLineTo(5.5f)
                close()
            }
        }
    }

    val Clock: ImageVector by lazy {
        strokeIcon("ReplockClock") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
                moveTo(12f, 7.5f)
                verticalLineTo(12f)
                lineTo(15.5f, 14f)
            }
        }
    }

    val ActivityPulse: ImageVector by lazy {
        strokeIcon("ReplockPulse") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(2.5f, 12f)
                horizontalLineTo(6.5f)
                lineTo(9.5f, 5f)
                lineTo(14.5f, 19f)
                lineTo(17.5f, 12f)
                horizontalLineTo(21.5f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ReplockChevronRight") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 5.5f)
                lineTo(15.5f, 12f)
                lineTo(9f, 18.5f)
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("ReplockClose") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
        }
    }

    val Warning: ImageVector by lazy {
        strokeIcon("ReplockWarning") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f)
                lineTo(21f, 19.5f)
                horizontalLineTo(3f)
                close()
                moveTo(12f, 10f)
                verticalLineTo(14f)
                moveTo(12f, 16.8f)
                verticalLineTo(17f)
            }
        }
    }

    val Camera: ImageVector by lazy {
        strokeIcon("ReplockCamera") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 7f)
                horizontalLineTo(7.5f)
                lineTo(9.5f, 4.5f)
                horizontalLineTo(14.5f)
                lineTo(16.5f, 7f)
                horizontalLineTo(20f)
                arcTo(1.5f, 1.5f, 0f, false, true, 21.5f, 8.5f)
                verticalLineTo(18f)
                arcTo(1.5f, 1.5f, 0f, false, true, 20f, 19.5f)
                horizontalLineTo(4f)
                arcTo(1.5f, 1.5f, 0f, false, true, 2.5f, 18f)
                verticalLineTo(8.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 4f, 7f)
                close()
                moveTo(12f, 10f)
                arcTo(3.2f, 3.2f, 0f, true, true, 11.99f, 10f)
            }
        }
    }

    val Play: ImageVector by lazy {
        strokeIcon("ReplockPlay") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 5f)
                lineTo(19f, 12f)
                lineTo(7f, 19f)
                close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        strokeIcon("ReplockPause") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8.5f, 5.5f)
                verticalLineTo(18.5f)
                moveTo(15.5f, 5.5f)
                verticalLineTo(18.5f)
            }
        }
    }

    val FlipCamera: ImageVector by lazy {
        strokeIcon("ReplockFlipCamera") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 9f)
                curveTo(5.8f, 5.6f, 9.5f, 4f, 13.3f, 4.8f)
                curveTo(16.1f, 5.4f, 18.4f, 7.2f, 19.6f, 9.5f)
                moveTo(20f, 5f)
                verticalLineTo(9.5f)
                horizontalLineTo(15.5f)
                moveTo(20f, 15f)
                curveTo(18.2f, 18.4f, 14.5f, 20f, 10.7f, 19.2f)
                curveTo(7.9f, 18.6f, 5.6f, 16.8f, 4.4f, 14.5f)
                moveTo(4f, 19f)
                verticalLineTo(14.5f)
                horizontalLineTo(8.5f)
            }
        }
    }

    val Info: ImageVector by lazy {
        strokeIcon("ReplockInfo") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3f)
                arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
                moveTo(12f, 11f)
                verticalLineTo(16.5f)
                moveTo(12f, 7.6f)
                verticalLineTo(7.8f)
            }
        }
    }

    private inline fun strokeIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }
}
