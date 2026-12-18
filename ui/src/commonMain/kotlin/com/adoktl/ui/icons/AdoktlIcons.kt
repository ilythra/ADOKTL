package com.adoktl.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Exact subset of Material Icons extracted from compose.material:material-icons-*
 * to avoid bundling the 36 MB material-icons-extended library.
 */
object Icons {
    object Filled {
        private var _allInclusive: ImageVector? = null
        val AllInclusive: ImageVector
            get() {
                _allInclusive?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.AllInclusive",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(18.6f, 6.62f)
                        curveToRelative(-1.44f, 0.0f, -2.8f, 0.56f, -3.77f, 1.53f)
                        lineTo(12.0f, 10.66f)
                        lineTo(10.48f, 12.0f)
                        horizontalLineToRelative(0.01f)
                        lineTo(7.8f, 14.39f)
                        curveToRelative(-0.64f, 0.64f, -1.49f, 0.99f, -2.4f, 0.99f)
                        curveToRelative(-1.87f, 0.0f, -3.39f, -1.51f, -3.39f, -3.38f)
                        reflectiveCurveTo(3.53f, 8.62f, 5.4f, 8.62f)
                        curveToRelative(0.91f, 0.0f, 1.76f, 0.35f, 2.44f, 1.03f)
                        lineToRelative(1.13f, 1.0f)
                        lineToRelative(1.51f, -1.34f)
                        lineTo(9.22f, 8.2f)
                        curveTo(8.2f, 7.18f, 6.84f, 6.62f, 5.4f, 6.62f)
                        curveTo(2.42f, 6.62f, 0.0f, 9.04f, 0.0f, 12.0f)
                        reflectiveCurveToRelative(2.42f, 5.38f, 5.4f, 5.38f)
                        curveToRelative(1.44f, 0.0f, 2.8f, -0.56f, 3.77f, -1.53f)
                        lineToRelative(2.83f, -2.5f)
                        lineToRelative(0.01f, 0.01f)
                        lineTo(13.52f, 12.0f)
                        horizontalLineToRelative(-0.01f)
                        lineToRelative(2.69f, -2.39f)
                        curveToRelative(0.64f, -0.64f, 1.49f, -0.99f, 2.4f, -0.99f)
                        curveToRelative(1.87f, 0.0f, 3.39f, 1.51f, 3.39f, 3.38f)
                        reflectiveCurveToRelative(-1.52f, 3.38f, -3.39f, 3.38f)
                        curveToRelative(-0.9f, 0.0f, -1.76f, -0.35f, -2.44f, -1.03f)
                        lineToRelative(-1.14f, -1.01f)
                        lineToRelative(-1.51f, 1.34f)
                        lineToRelative(1.27f, 1.12f)
                        curveToRelative(1.02f, 1.01f, 2.37f, 1.57f, 3.82f, 1.57f)
                        curveToRelative(2.98f, 0.0f, 5.4f, -2.41f, 5.4f, -5.38f)
                        reflectiveCurveToRelative(-2.42f, -5.37f, -5.4f, -5.37f)
                        close()
                    }
                }.build().also { _allInclusive = it }
            }

        private var _archive: ImageVector? = null
        val Archive: ImageVector
            get() {
                _archive?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Archive",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(20.54f, 5.23f)
                        lineToRelative(-1.39f, -1.68f)
                        curveTo(18.88f, 3.21f, 18.47f, 3.0f, 18.0f, 3.0f)
                        horizontalLineTo(6.0f)
                        curveToRelative(-0.47f, 0.0f, -0.88f, 0.21f, -1.16f, 0.55f)
                        lineTo(3.46f, 5.23f)
                        curveTo(3.17f, 5.57f, 3.0f, 6.02f, 3.0f, 6.5f)
                        verticalLineTo(19.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(14.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineTo(6.5f)
                        curveToRelative(0.0f, -0.48f, -0.17f, -0.93f, -0.46f, -1.27f)
                        close()
                        moveTo(12.0f, 17.5f)
                        lineTo(6.5f, 12.0f)
                        horizontalLineTo(10.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(4.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(3.5f)
                        lineTo(12.0f, 17.5f)
                        close()
                        moveTo(5.12f, 5.0f)
                        lineToRelative(0.81f, -1.0f)
                        horizontalLineToRelative(12.0f)
                        lineToRelative(0.94f, 1.0f)
                        horizontalLineTo(5.12f)
                        close()
                    }
                }.build().also { _archive = it }
            }

        private var _audioFile: ImageVector? = null
        val AudioFile: ImageVector
            get() {
                _audioFile?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.AudioFile",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(14.0f, 2.0f)
                        horizontalLineTo(6.0f)
                        curveTo(4.9f, 2.0f, 4.01f, 2.9f, 4.01f, 4.0f)
                        lineTo(4.0f, 20.0f)
                        curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 1.99f, 2.0f)
                        horizontalLineTo(18.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineTo(8.0f)
                        lineTo(14.0f, 2.0f)
                        close()
                        moveTo(16.0f, 13.0f)
                        horizontalLineToRelative(-3.0f)
                        verticalLineToRelative(3.75f)
                        curveToRelative(0.0f, 1.24f, -1.01f, 2.25f, -2.25f, 2.25f)
                        reflectiveCurveTo(8.5f, 17.99f, 8.5f, 16.75f)
                        curveToRelative(0.0f, -1.24f, 1.01f, -2.25f, 2.25f, -2.25f)
                        curveToRelative(0.46f, 0.0f, 0.89f, 0.14f, 1.25f, 0.38f)
                        verticalLineTo(11.0f)
                        horizontalLineToRelative(4.0f)
                        verticalLineTo(13.0f)
                        close()
                        moveTo(13.0f, 9.0f)
                        verticalLineTo(3.5f)
                        lineTo(18.5f, 9.0f)
                        horizontalLineTo(13.0f)
                        close()
                    }
                }.build().also { _audioFile = it }
            }

        private var _autoAwesome: ImageVector? = null
        val AutoAwesome: ImageVector
            get() {
                _autoAwesome?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.AutoAwesome",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(19.0f, 9.0f)
                        lineToRelative(1.25f, -2.75f)
                        lineTo(23.0f, 5.0f)
                        lineToRelative(-2.75f, -1.25f)
                        lineTo(19.0f, 1.0f)
                        lineToRelative(-1.25f, 2.75f)
                        lineTo(15.0f, 5.0f)
                        lineToRelative(2.75f, 1.25f)
                        lineTo(19.0f, 9.0f)
                        close()
                        moveTo(11.5f, 9.5f)
                        lineTo(9.0f, 4.0f)
                        lineTo(6.5f, 9.5f)
                        lineTo(1.0f, 12.0f)
                        lineToRelative(5.5f, 2.5f)
                        lineTo(9.0f, 20.0f)
                        lineToRelative(2.5f, -5.5f)
                        lineTo(17.0f, 12.0f)
                        lineToRelative(-5.5f, -2.5f)
                        close()
                        moveTo(19.0f, 15.0f)
                        lineToRelative(-1.25f, 2.75f)
                        lineTo(15.0f, 19.0f)
                        lineToRelative(2.75f, 1.25f)
                        lineTo(19.0f, 23.0f)
                        lineToRelative(1.25f, -2.75f)
                        lineTo(23.0f, 19.0f)
                        lineToRelative(-2.75f, -1.25f)
                        lineTo(19.0f, 15.0f)
                        close()
                    }
                }.build().also { _autoAwesome = it }
            }

        private var _autoMode: ImageVector? = null
        val AutoMode: ImageVector
            get() {
                _autoMode?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.AutoMode",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(19.03f, 3.56f)
                        curveToRelative(-1.67f, -1.39f, -3.74f, -2.3f, -6.03f, -2.51f)
                        verticalLineToRelative(2.01f)
                        curveToRelative(1.73f, 0.19f, 3.31f, 0.88f, 4.61f, 1.92f)
                        lineTo(19.03f, 3.56f)
                        close()
                    }
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(11.0f, 3.06f)
                        verticalLineTo(1.05f)
                        curveTo(8.71f, 1.25f, 6.64f, 2.17f, 4.97f, 3.56f)
                        lineToRelative(1.42f, 1.42f)
                        curveTo(7.69f, 3.94f, 9.27f, 3.25f, 11.0f, 3.06f)
                        close()
                    }
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(4.98f, 6.39f)
                        lineTo(3.56f, 4.97f)
                        curveTo(2.17f, 6.64f, 1.26f, 8.71f, 1.05f, 11.0f)
                        horizontalLineToRelative(2.01f)
                        curveTo(3.25f, 9.27f, 3.94f, 7.69f, 4.98f, 6.39f)
                        close()
                    }
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(20.94f, 11.0f)
                        horizontalLineToRelative(2.01f)
                        curveToRelative(-0.21f, -2.29f, -1.12f, -4.36f, -2.51f, -6.03f)
                        lineToRelative(-1.42f, 1.42f)
                        curveTo(20.06f, 7.69f, 20.75f, 9.27f, 20.94f, 11.0f)
                        close()
                    }
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(7.0f, 12.0f)
                        lineToRelative(3.44f, 1.56f)
                        lineToRelative(1.56f, 3.44f)
                        lineToRelative(1.56f, -3.44f)
                        lineToRelative(3.44f, -1.56f)
                        lineToRelative(-3.44f, -1.56f)
                        lineToRelative(-1.56f, -3.44f)
                        lineToRelative(-1.56f, 3.44f)
                        close()
                    }
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 21.0f)
                        curveToRelative(-3.11f, 0.0f, -5.85f, -1.59f, -7.46f, -4.0f)
                        horizontalLineTo(7.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineTo(1.0f)
                        verticalLineToRelative(6.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-2.7f)
                        curveToRelative(1.99f, 2.84f, 5.27f, 4.7f, 9.0f, 4.7f)
                        curveToRelative(4.87f, 0.0f, 9.0f, -3.17f, 10.44f, -7.56f)
                        lineToRelative(-1.96f, -0.45f)
                        curveTo(19.25f, 18.48f, 15.92f, 21.0f, 12.0f, 21.0f)
                        close()
                    }
                }.build().also { _autoMode = it }
            }

        private var _bolt: ImageVector? = null
        val Bolt: ImageVector
            get() {
                _bolt?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Bolt",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(11.0f, 21.0f)
                        horizontalLineToRelative(-1.0f)
                        lineToRelative(1.0f, -7.0f)
                        horizontalLineTo(7.5f)
                        curveToRelative(-0.58f, 0.0f, -0.57f, -0.32f, -0.38f, -0.66f)
                        curveToRelative(0.19f, -0.34f, 0.05f, -0.08f, 0.07f, -0.12f)
                        curveTo(8.48f, 10.94f, 10.42f, 7.54f, 13.0f, 3.0f)
                        horizontalLineToRelative(1.0f)
                        lineToRelative(-1.0f, 7.0f)
                        horizontalLineToRelative(3.5f)
                        curveToRelative(0.49f, 0.0f, 0.56f, 0.33f, 0.47f, 0.51f)
                        lineToRelative(-0.07f, 0.15f)
                        curveTo(12.96f, 17.55f, 11.0f, 21.0f, 11.0f, 21.0f)
                        close()
                    }
                }.build().also { _bolt = it }
            }

        private var _brightnessAuto: ImageVector? = null
        val BrightnessAuto: ImageVector
            get() {
                _brightnessAuto?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.BrightnessAuto",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(10.85f, 12.65f)
                        horizontalLineToRelative(2.3f)
                        lineTo(12.0f, 9.0f)
                        lineToRelative(-1.15f, 3.65f)
                        close()
                        moveTo(20.0f, 8.69f)
                        verticalLineTo(4.0f)
                        horizontalLineToRelative(-4.69f)
                        lineTo(12.0f, 0.69f)
                        lineTo(8.69f, 4.0f)
                        horizontalLineTo(4.0f)
                        verticalLineToRelative(4.69f)
                        lineTo(0.69f, 12.0f)
                        lineTo(4.0f, 15.31f)
                        verticalLineTo(20.0f)
                        horizontalLineToRelative(4.69f)
                        lineTo(12.0f, 23.31f)
                        lineTo(15.31f, 20.0f)
                        horizontalLineTo(20.0f)
                        verticalLineToRelative(-4.69f)
                        lineTo(23.31f, 12.0f)
                        lineTo(20.0f, 8.69f)
                        close()
                        moveTo(14.3f, 16.0f)
                        lineToRelative(-0.7f, -2.0f)
                        horizontalLineToRelative(-3.2f)
                        lineToRelative(-0.7f, 2.0f)
                        horizontalLineTo(7.8f)
                        lineTo(11.0f, 7.0f)
                        horizontalLineToRelative(2.0f)
                        lineToRelative(3.2f, 9.0f)
                        horizontalLineToRelative(-1.9f)
                        close()
                    }
                }.build().also { _brightnessAuto = it }
            }

        private var _centerFocusStrong: ImageVector? = null
        val CenterFocusStrong: ImageVector
            get() {
                _centerFocusStrong?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.CenterFocusStrong",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 8.0f)
                        curveToRelative(-2.21f, 0.0f, -4.0f, 1.79f, -4.0f, 4.0f)
                        reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
                        reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
                        reflectiveCurveToRelative(-1.79f, -4.0f, -4.0f, -4.0f)
                        close()
                        moveTo(5.0f, 15.0f)
                        lineTo(3.0f, 15.0f)
                        verticalLineToRelative(4.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(4.0f)
                        verticalLineToRelative(-2.0f)
                        lineTo(5.0f, 19.0f)
                        verticalLineToRelative(-4.0f)
                        close()
                        moveTo(5.0f, 5.0f)
                        horizontalLineToRelative(4.0f)
                        lineTo(9.0f, 3.0f)
                        lineTo(5.0f, 3.0f)
                        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                        verticalLineToRelative(4.0f)
                        horizontalLineToRelative(2.0f)
                        lineTo(5.0f, 5.0f)
                        close()
                        moveTo(19.0f, 3.0f)
                        horizontalLineToRelative(-4.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(4.0f)
                        verticalLineToRelative(4.0f)
                        horizontalLineToRelative(2.0f)
                        lineTo(21.0f, 5.0f)
                        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                        close()
                        moveTo(19.0f, 19.0f)
                        horizontalLineToRelative(-4.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(4.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineToRelative(-4.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(4.0f)
                        close()
                    }
                }.build().also { _centerFocusStrong = it }
            }

        private var _check: ImageVector? = null
        val Check: ImageVector
            get() {
                _check?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Check",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(9.0f, 16.17f)
                        lineTo(4.83f, 12.0f)
                        lineToRelative(-1.42f, 1.41f)
                        lineTo(9.0f, 19.0f)
                        lineTo(21.0f, 7.0f)
                        lineToRelative(-1.41f, -1.41f)
                        close()
                    }
                }.build().also { _check = it }
            }

        private var _checkCircle: ImageVector? = null
        val CheckCircle: ImageVector
            get() {
                _checkCircle?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.CheckCircle",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 2.0f)
                        curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                        reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                        reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                        reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                        close()
                        moveTo(10.0f, 17.0f)
                        lineToRelative(-5.0f, -5.0f)
                        lineToRelative(1.41f, -1.41f)
                        lineTo(10.0f, 14.17f)
                        lineToRelative(7.59f, -7.59f)
                        lineTo(19.0f, 8.0f)
                        lineToRelative(-9.0f, 9.0f)
                        close()
                    }
                }.build().also { _checkCircle = it }
            }

        private var _chevronRight: ImageVector? = null
        val ChevronRight: ImageVector
            get() {
                _chevronRight?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.ChevronRight",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(10.0f, 6.0f)
                        lineTo(8.59f, 7.41f)
                        lineTo(13.17f, 12.0f)
                        lineToRelative(-4.58f, 4.59f)
                        lineTo(10.0f, 18.0f)
                        lineToRelative(6.0f, -6.0f)
                        close()
                    }
                }.build().also { _chevronRight = it }
            }

        private var _close: ImageVector? = null
        val Close: ImageVector
            get() {
                _close?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Close",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(19.0f, 6.41f)
                        lineTo(17.59f, 5.0f)
                        lineTo(12.0f, 10.59f)
                        lineTo(6.41f, 5.0f)
                        lineTo(5.0f, 6.41f)
                        lineTo(10.59f, 12.0f)
                        lineTo(5.0f, 17.59f)
                        lineTo(6.41f, 19.0f)
                        lineTo(12.0f, 13.41f)
                        lineTo(17.59f, 19.0f)
                        lineTo(19.0f, 17.59f)
                        lineTo(13.41f, 12.0f)
                        close()
                    }
                }.build().also { _close = it }
            }

        private var _cloudDownload: ImageVector? = null
        val CloudDownload: ImageVector
            get() {
                _cloudDownload?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.CloudDownload",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(19.35f, 10.04f)
                        curveTo(18.67f, 6.59f, 15.64f, 4.0f, 12.0f, 4.0f)
                        curveTo(9.11f, 4.0f, 6.6f, 5.64f, 5.35f, 8.04f)
                        curveTo(2.34f, 8.36f, 0.0f, 10.91f, 0.0f, 14.0f)
                        curveToRelative(0.0f, 3.31f, 2.69f, 6.0f, 6.0f, 6.0f)
                        horizontalLineToRelative(13.0f)
                        curveToRelative(2.76f, 0.0f, 5.0f, -2.24f, 5.0f, -5.0f)
                        curveToRelative(0.0f, -2.64f, -2.05f, -4.78f, -4.65f, -4.96f)
                        close()
                        moveTo(17.0f, 13.0f)
                        lineToRelative(-5.0f, 5.0f)
                        lineToRelative(-5.0f, -5.0f)
                        horizontalLineToRelative(3.0f)
                        verticalLineTo(9.0f)
                        horizontalLineToRelative(4.0f)
                        verticalLineToRelative(4.0f)
                        horizontalLineToRelative(3.0f)
                        close()
                    }
                }.build().also { _cloudDownload = it }
            }

        private var _colorLens: ImageVector? = null
        val ColorLens: ImageVector
            get() {
                _colorLens?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.ColorLens",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 3.0f)
                        curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
                        reflectiveCurveToRelative(4.03f, 9.0f, 9.0f, 9.0f)
                        curveToRelative(0.83f, 0.0f, 1.5f, -0.67f, 1.5f, -1.5f)
                        curveToRelative(0.0f, -0.39f, -0.15f, -0.74f, -0.39f, -1.01f)
                        curveToRelative(-0.23f, -0.26f, -0.38f, -0.61f, -0.38f, -0.99f)
                        curveToRelative(0.0f, -0.83f, 0.67f, -1.5f, 1.5f, -1.5f)
                        lineTo(16.0f, 16.0f)
                        curveToRelative(2.76f, 0.0f, 5.0f, -2.24f, 5.0f, -5.0f)
                        curveToRelative(0.0f, -4.42f, -4.03f, -8.0f, -9.0f, -8.0f)
                        close()
                        moveTo(6.5f, 12.0f)
                        curveToRelative(-0.83f, 0.0f, -1.5f, -0.67f, -1.5f, -1.5f)
                        reflectiveCurveTo(5.67f, 9.0f, 6.5f, 9.0f)
                        reflectiveCurveTo(8.0f, 9.67f, 8.0f, 10.5f)
                        reflectiveCurveTo(7.33f, 12.0f, 6.5f, 12.0f)
                        close()
                        moveTo(9.5f, 8.0f)
                        curveTo(8.67f, 8.0f, 8.0f, 7.33f, 8.0f, 6.5f)
                        reflectiveCurveTo(8.67f, 5.0f, 9.5f, 5.0f)
                        reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
                        reflectiveCurveTo(10.33f, 8.0f, 9.5f, 8.0f)
                        close()
                        moveTo(14.5f, 8.0f)
                        curveToRelative(-0.83f, 0.0f, -1.5f, -0.67f, -1.5f, -1.5f)
                        reflectiveCurveTo(13.67f, 5.0f, 14.5f, 5.0f)
                        reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
                        reflectiveCurveTo(15.33f, 8.0f, 14.5f, 8.0f)
                        close()
                        moveTo(17.5f, 12.0f)
                        curveToRelative(-0.83f, 0.0f, -1.5f, -0.67f, -1.5f, -1.5f)
                        reflectiveCurveTo(16.67f, 9.0f, 17.5f, 9.0f)
                        reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
                        reflectiveCurveToRelative(-0.67f, 1.5f, -1.5f, 1.5f)
                        close()
                    }
                }.build().also { _colorLens = it }
            }

        private var _compress: ImageVector? = null
        val Compress: ImageVector
            get() {
                _compress?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Compress",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(8.0f, 19.0f)
                        horizontalLineToRelative(3.0f)
                        verticalLineToRelative(3.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-3.0f)
                        horizontalLineToRelative(3.0f)
                        lineToRelative(-4.0f, -4.0f)
                        lineToRelative(-4.0f, 4.0f)
                        close()
                        moveTo(16.0f, 4.0f)
                        horizontalLineToRelative(-3.0f)
                        lineTo(13.0f, 1.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(3.0f)
                        lineTo(8.0f, 4.0f)
                        lineToRelative(4.0f, 4.0f)
                        lineToRelative(4.0f, -4.0f)
                        close()
                        moveTo(4.0f, 9.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(16.0f)
                        lineTo(20.0f, 9.0f)
                        lineTo(4.0f, 9.0f)
                        close()
                    }
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(4.0f, 12.0f)
                        horizontalLineToRelative(16.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineTo(4.0f)
                        close()
                    }
                }.build().also { _compress = it }
            }

        private var _contrast: ImageVector? = null
        val Contrast: ImageVector
            get() {
                _contrast?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Contrast",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 22.0f)
                        curveToRelative(5.52f, 0.0f, 10.0f, -4.48f, 10.0f, -10.0f)
                        reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                        reflectiveCurveTo(2.0f, 6.48f, 2.0f, 12.0f)
                        reflectiveCurveTo(6.48f, 22.0f, 12.0f, 22.0f)
                        close()
                        moveTo(13.0f, 4.07f)
                        curveToRelative(3.94f, 0.49f, 7.0f, 3.85f, 7.0f, 7.93f)
                        reflectiveCurveToRelative(-3.05f, 7.44f, -7.0f, 7.93f)
                        verticalLineTo(4.07f)
                        close()
                    }
                }.build().also { _contrast = it }
            }

        private var _darkMode: ImageVector? = null
        val DarkMode: ImageVector
            get() {
                _darkMode?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.DarkMode",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 3.0f)
                        curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
                        reflectiveCurveToRelative(4.03f, 9.0f, 9.0f, 9.0f)
                        reflectiveCurveToRelative(9.0f, -4.03f, 9.0f, -9.0f)
                        curveToRelative(0.0f, -0.46f, -0.04f, -0.92f, -0.1f, -1.36f)
                        curveToRelative(-0.98f, 1.37f, -2.58f, 2.26f, -4.4f, 2.26f)
                        curveToRelative(-2.98f, 0.0f, -5.4f, -2.42f, -5.4f, -5.4f)
                        curveToRelative(0.0f, -1.81f, 0.89f, -3.42f, 2.26f, -4.4f)
                        curveTo(12.92f, 3.04f, 12.46f, 3.0f, 12.0f, 3.0f)
                        lineTo(12.0f, 3.0f)
                        close()
                    }
                }.build().also { _darkMode = it }
            }

        private var _deleteOutline: ImageVector? = null
        val DeleteOutline: ImageVector
            get() {
                _deleteOutline?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.DeleteOutline",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(6.0f, 19.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(8.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        lineTo(18.0f, 7.0f)
                        lineTo(6.0f, 7.0f)
                        verticalLineToRelative(12.0f)
                        close()
                        moveTo(8.0f, 9.0f)
                        horizontalLineToRelative(8.0f)
                        verticalLineToRelative(10.0f)
                        lineTo(8.0f, 19.0f)
                        lineTo(8.0f, 9.0f)
                        close()
                        moveTo(15.5f, 4.0f)
                        lineToRelative(-1.0f, -1.0f)
                        horizontalLineToRelative(-5.0f)
                        lineToRelative(-1.0f, 1.0f)
                        lineTo(5.0f, 4.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(14.0f)
                        lineTo(19.0f, 4.0f)
                        close()
                    }
                }.build().also { _deleteOutline = it }
            }

        private var _description: ImageVector? = null
        val Description: ImageVector
            get() {
                _description?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Description",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(14.0f, 2.0f)
                        lineTo(6.0f, 2.0f)
                        curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
                        lineTo(4.0f, 20.0f)
                        curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 1.99f, 2.0f)
                        lineTo(18.0f, 22.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        lineTo(20.0f, 8.0f)
                        lineToRelative(-6.0f, -6.0f)
                        close()
                        moveTo(16.0f, 18.0f)
                        lineTo(8.0f, 18.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(8.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(16.0f, 14.0f)
                        lineTo(8.0f, 14.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(8.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(13.0f, 9.0f)
                        lineTo(13.0f, 3.5f)
                        lineTo(18.5f, 9.0f)
                        lineTo(13.0f, 9.0f)
                        close()
                    }
                }.build().also { _description = it }
            }

        private var _developerBoard: ImageVector? = null
        val DeveloperBoard: ImageVector
            get() {
                _developerBoard?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.DeveloperBoard",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(22.0f, 9.0f)
                        lineTo(22.0f, 7.0f)
                        horizontalLineToRelative(-2.0f)
                        lineTo(20.0f, 5.0f)
                        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                        lineTo(4.0f, 3.0f)
                        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                        verticalLineToRelative(14.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(14.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(-2.0f)
                        lineTo(20.0f, 9.0f)
                        horizontalLineToRelative(2.0f)
                        close()
                        moveTo(18.0f, 19.0f)
                        lineTo(4.0f, 19.0f)
                        lineTo(4.0f, 5.0f)
                        horizontalLineToRelative(14.0f)
                        verticalLineToRelative(14.0f)
                        close()
                        moveTo(6.0f, 13.0f)
                        horizontalLineToRelative(5.0f)
                        verticalLineToRelative(4.0f)
                        lineTo(6.0f, 17.0f)
                        close()
                        moveTo(12.0f, 7.0f)
                        horizontalLineToRelative(4.0f)
                        verticalLineToRelative(3.0f)
                        horizontalLineToRelative(-4.0f)
                        close()
                        moveTo(6.0f, 7.0f)
                        horizontalLineToRelative(5.0f)
                        verticalLineToRelative(5.0f)
                        lineTo(6.0f, 12.0f)
                        close()
                        moveTo(12.0f, 11.0f)
                        horizontalLineToRelative(4.0f)
                        verticalLineToRelative(6.0f)
                        horizontalLineToRelative(-4.0f)
                        close()
                    }
                }.build().also { _developerBoard = it }
            }

        private var _downloading: ImageVector? = null
        val Downloading: ImageVector
            get() {
                _downloading?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Downloading",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(18.32f, 4.26f)
                        curveTo(16.84f, 3.05f, 15.01f, 2.25f, 13.0f, 2.05f)
                        verticalLineToRelative(2.02f)
                        curveToRelative(1.46f, 0.18f, 2.79f, 0.76f, 3.9f, 1.62f)
                        lineTo(18.32f, 4.26f)
                        close()
                        moveTo(19.93f, 11.0f)
                        horizontalLineToRelative(2.02f)
                        curveToRelative(-0.2f, -2.01f, -1.0f, -3.84f, -2.21f, -5.32f)
                        lineTo(18.31f, 7.1f)
                        curveTo(19.17f, 8.21f, 19.75f, 9.54f, 19.93f, 11.0f)
                        close()
                        moveTo(18.31f, 16.9f)
                        lineToRelative(1.43f, 1.43f)
                        curveToRelative(1.21f, -1.48f, 2.01f, -3.32f, 2.21f, -5.32f)
                        horizontalLineToRelative(-2.02f)
                        curveTo(19.75f, 14.46f, 19.17f, 15.79f, 18.31f, 16.9f)
                        close()
                        moveTo(13.0f, 19.93f)
                        verticalLineToRelative(2.02f)
                        curveToRelative(2.01f, -0.2f, 3.84f, -1.0f, 5.32f, -2.21f)
                        lineToRelative(-1.43f, -1.43f)
                        curveTo(15.79f, 19.17f, 14.46f, 19.75f, 13.0f, 19.93f)
                        close()
                        moveTo(13.0f, 12.0f)
                        verticalLineTo(7.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(5.0f)
                        horizontalLineTo(7.0f)
                        lineToRelative(5.0f, 5.0f)
                        lineToRelative(5.0f, -5.0f)
                        horizontalLineTo(13.0f)
                        close()
                        moveTo(11.0f, 19.93f)
                        verticalLineToRelative(2.02f)
                        curveToRelative(-5.05f, -0.5f, -9.0f, -4.76f, -9.0f, -9.95f)
                        reflectiveCurveToRelative(3.95f, -9.45f, 9.0f, -9.95f)
                        verticalLineToRelative(2.02f)
                        curveTo(7.05f, 4.56f, 4.0f, 7.92f, 4.0f, 12.0f)
                        reflectiveCurveTo(7.05f, 19.44f, 11.0f, 19.93f)
                        close()
                    }
                }.build().also { _downloading = it }
            }

        private var _dragHandle: ImageVector? = null
        val DragHandle: ImageVector
            get() {
                _dragHandle?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.DragHandle",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(20.0f, 9.0f)
                        horizontalLineTo(4.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(16.0f)
                        verticalLineTo(9.0f)
                        close()
                        moveTo(4.0f, 15.0f)
                        horizontalLineToRelative(16.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineTo(4.0f)
                        verticalLineTo(15.0f)
                        close()
                    }
                }.build().also { _dragHandle = it }
            }

        private var _error: ImageVector? = null
        val Error: ImageVector
            get() {
                _error?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Error",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 2.0f)
                        curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                        reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                        reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                        reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                        close()
                        moveTo(13.0f, 17.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(13.0f, 13.0f)
                        horizontalLineToRelative(-2.0f)
                        lineTo(11.0f, 7.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(6.0f)
                        close()
                    }
                }.build().also { _error = it }
            }

        private var _errorOutline: ImageVector? = null
        val ErrorOutline: ImageVector
            get() {
                _errorOutline?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.ErrorOutline",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(11.0f, 15.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(-2.0f)
                        close()
                        moveTo(11.0f, 7.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(6.0f)
                        horizontalLineToRelative(-2.0f)
                        close()
                        moveTo(11.99f, 2.0f)
                        curveTo(6.47f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                        reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
                        curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
                        reflectiveCurveTo(17.52f, 2.0f, 11.99f, 2.0f)
                        close()
                        moveTo(12.0f, 20.0f)
                        curveToRelative(-4.42f, 0.0f, -8.0f, -3.58f, -8.0f, -8.0f)
                        reflectiveCurveToRelative(3.58f, -8.0f, 8.0f, -8.0f)
                        reflectiveCurveToRelative(8.0f, 3.58f, 8.0f, 8.0f)
                        reflectiveCurveToRelative(-3.58f, 8.0f, -8.0f, 8.0f)
                        close()
                    }
                }.build().also { _errorOutline = it }
            }

        private var _folderOpen: ImageVector? = null
        val FolderOpen: ImageVector
            get() {
                _folderOpen?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.FolderOpen",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(20.0f, 6.0f)
                        horizontalLineToRelative(-8.0f)
                        lineToRelative(-2.0f, -2.0f)
                        lineTo(4.0f, 4.0f)
                        curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
                        lineTo(2.0f, 18.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(16.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        lineTo(22.0f, 8.0f)
                        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                        close()
                        moveTo(20.0f, 18.0f)
                        lineTo(4.0f, 18.0f)
                        lineTo(4.0f, 8.0f)
                        horizontalLineToRelative(16.0f)
                        verticalLineToRelative(10.0f)
                        close()
                    }
                }.build().also { _folderOpen = it }
            }

        private var _folderZip: ImageVector? = null
        val FolderZip: ImageVector
            get() {
                _folderZip?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.FolderZip",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(20.0f, 6.0f)
                        horizontalLineToRelative(-8.0f)
                        lineToRelative(-2.0f, -2.0f)
                        horizontalLineTo(4.0f)
                        curveTo(2.9f, 4.0f, 2.01f, 4.9f, 2.01f, 6.0f)
                        lineTo(2.0f, 18.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(16.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineTo(8.0f)
                        curveTo(22.0f, 6.9f, 21.1f, 6.0f, 20.0f, 6.0f)
                        close()
                        moveTo(18.0f, 12.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineTo(8.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineTo(12.0f)
                        close()
                    }
                }.build().also { _folderZip = it }
            }

        private var _fullscreen: ImageVector? = null
        val Fullscreen: ImageVector
            get() {
                _fullscreen?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Fullscreen",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(7.0f, 14.0f)
                        lineTo(5.0f, 14.0f)
                        verticalLineToRelative(5.0f)
                        horizontalLineToRelative(5.0f)
                        verticalLineToRelative(-2.0f)
                        lineTo(7.0f, 17.0f)
                        verticalLineToRelative(-3.0f)
                        close()
                        moveTo(5.0f, 10.0f)
                        horizontalLineToRelative(2.0f)
                        lineTo(7.0f, 7.0f)
                        horizontalLineToRelative(3.0f)
                        lineTo(10.0f, 5.0f)
                        lineTo(5.0f, 5.0f)
                        verticalLineToRelative(5.0f)
                        close()
                        moveTo(17.0f, 17.0f)
                        horizontalLineToRelative(-3.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(5.0f)
                        verticalLineToRelative(-5.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(3.0f)
                        close()
                        moveTo(14.0f, 5.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(3.0f)
                        verticalLineToRelative(3.0f)
                        horizontalLineToRelative(2.0f)
                        lineTo(19.0f, 5.0f)
                        horizontalLineToRelative(-5.0f)
                        close()
                    }
                }.build().also { _fullscreen = it }
            }

        private var _fullscreenExit: ImageVector? = null
        val FullscreenExit: ImageVector
            get() {
                _fullscreenExit?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.FullscreenExit",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(5.0f, 16.0f)
                        horizontalLineToRelative(3.0f)
                        verticalLineToRelative(3.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-5.0f)
                        lineTo(5.0f, 14.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(8.0f, 8.0f)
                        lineTo(5.0f, 8.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(5.0f)
                        lineTo(10.0f, 5.0f)
                        lineTo(8.0f, 5.0f)
                        verticalLineToRelative(3.0f)
                        close()
                        moveTo(14.0f, 19.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-3.0f)
                        horizontalLineToRelative(3.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(-5.0f)
                        verticalLineToRelative(5.0f)
                        close()
                        moveTo(16.0f, 8.0f)
                        lineTo(16.0f, 5.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(5.0f)
                        horizontalLineToRelative(5.0f)
                        lineTo(19.0f, 8.0f)
                        horizontalLineToRelative(-3.0f)
                        close()
                    }
                }.build().also { _fullscreenExit = it }
            }

        private var _gavel: ImageVector? = null
        val Gavel: ImageVector
            get() {
                _gavel?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Gavel",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(5.25f, 8.069f)
                        lineToRelative(2.83f, -2.827f)
                        lineToRelative(14.134f, 14.15f)
                        lineToRelative(-2.83f, 2.827f)
                        close()
                    }
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(9.486f, 3.827f)
                        lineToRelative(2.828f, -2.829f)
                        lineToRelative(5.658f, 5.656f)
                        lineToRelative(-2.828f, 2.829f)
                        close()
                    }
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(0.999f, 12.315f)
                        lineToRelative(2.828f, -2.828f)
                        lineToRelative(5.657f, 5.657f)
                        lineToRelative(-2.828f, 2.828f)
                        close()
                    }
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(1.0f, 21.0f)
                        horizontalLineToRelative(12.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(-12.0f)
                        close()
                    }
                }.build().also { _gavel = it }
            }

        private var _graphicEq: ImageVector? = null
        val GraphicEq: ImageVector
            get() {
                _graphicEq?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.GraphicEq",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(7.0f, 18.0f)
                        horizontalLineToRelative(2.0f)
                        lineTo(9.0f, 6.0f)
                        lineTo(7.0f, 6.0f)
                        verticalLineToRelative(12.0f)
                        close()
                        moveTo(11.0f, 22.0f)
                        horizontalLineToRelative(2.0f)
                        lineTo(13.0f, 2.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(20.0f)
                        close()
                        moveTo(3.0f, 14.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-4.0f)
                        lineTo(3.0f, 10.0f)
                        verticalLineToRelative(4.0f)
                        close()
                        moveTo(15.0f, 18.0f)
                        horizontalLineToRelative(2.0f)
                        lineTo(17.0f, 6.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(12.0f)
                        close()
                        moveTo(19.0f, 10.0f)
                        verticalLineToRelative(4.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-4.0f)
                        horizontalLineToRelative(-2.0f)
                        close()
                    }
                }.build().also { _graphicEq = it }
            }

        private var _history: ImageVector? = null
        val History: ImageVector
            get() {
                _history?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.History",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(13.0f, 3.0f)
                        curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
                        lineTo(1.0f, 12.0f)
                        lineToRelative(3.89f, 3.89f)
                        lineToRelative(0.07f, 0.14f)
                        lineTo(9.0f, 12.0f)
                        lineTo(6.0f, 12.0f)
                        curveToRelative(0.0f, -3.87f, 3.13f, -7.0f, 7.0f, -7.0f)
                        reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
                        reflectiveCurveToRelative(-3.13f, 7.0f, -7.0f, 7.0f)
                        curveToRelative(-1.93f, 0.0f, -3.68f, -0.79f, -4.94f, -2.06f)
                        lineToRelative(-1.42f, 1.42f)
                        curveTo(8.27f, 19.99f, 10.51f, 21.0f, 13.0f, 21.0f)
                        curveToRelative(4.97f, 0.0f, 9.0f, -4.03f, 9.0f, -9.0f)
                        reflectiveCurveToRelative(-4.03f, -9.0f, -9.0f, -9.0f)
                        close()
                        moveTo(12.0f, 8.0f)
                        verticalLineToRelative(5.0f)
                        lineToRelative(4.28f, 2.54f)
                        lineToRelative(0.72f, -1.21f)
                        lineToRelative(-3.5f, -2.08f)
                        lineTo(13.5f, 8.0f)
                        lineTo(12.0f, 8.0f)
                        close()
                    }
                }.build().also { _history = it }
            }

        private var _info: ImageVector? = null
        val Info: ImageVector
            get() {
                _info?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Info",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 2.0f)
                        curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                        reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                        reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                        reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                        close()
                        moveTo(13.0f, 17.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(-6.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(6.0f)
                        close()
                        moveTo(13.0f, 9.0f)
                        horizontalLineToRelative(-2.0f)
                        lineTo(11.0f, 7.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        close()
                    }
                }.build().also { _info = it }
            }

        private var _inventory2: ImageVector? = null
        val Inventory2: ImageVector
            get() {
                _inventory2?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Inventory2",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(20.0f, 2.0f)
                        horizontalLineTo(4.0f)
                        curveTo(3.0f, 2.0f, 2.0f, 2.9f, 2.0f, 4.0f)
                        verticalLineToRelative(3.01f)
                        curveTo(2.0f, 7.73f, 2.43f, 8.35f, 3.0f, 8.7f)
                        verticalLineTo(20.0f)
                        curveToRelative(0.0f, 1.1f, 1.1f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(14.0f)
                        curveToRelative(0.9f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineTo(8.7f)
                        curveToRelative(0.57f, -0.35f, 1.0f, -0.97f, 1.0f, -1.69f)
                        verticalLineTo(4.0f)
                        curveTo(22.0f, 2.9f, 21.0f, 2.0f, 20.0f, 2.0f)
                        close()
                        moveTo(15.0f, 14.0f)
                        horizontalLineTo(9.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(6.0f)
                        verticalLineTo(14.0f)
                        close()
                        moveTo(20.0f, 7.0f)
                        horizontalLineTo(4.0f)
                        verticalLineTo(4.0f)
                        horizontalLineToRelative(16.0f)
                        verticalLineTo(7.0f)
                        close()
                    }
                }.build().also { _inventory2 = it }
            }

        private var _keyboardArrowDown: ImageVector? = null
        val KeyboardArrowDown: ImageVector
            get() {
                _keyboardArrowDown?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.KeyboardArrowDown",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(7.41f, 8.59f)
                        lineTo(12.0f, 13.17f)
                        lineToRelative(4.59f, -4.58f)
                        lineTo(18.0f, 10.0f)
                        lineToRelative(-6.0f, 6.0f)
                        lineToRelative(-6.0f, -6.0f)
                        lineToRelative(1.41f, -1.41f)
                        close()
                    }
                }.build().also { _keyboardArrowDown = it }
            }

        private var _keyboardArrowUp: ImageVector? = null
        val KeyboardArrowUp: ImageVector
            get() {
                _keyboardArrowUp?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.KeyboardArrowUp",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(7.41f, 15.41f)
                        lineTo(12.0f, 10.83f)
                        lineToRelative(4.59f, 4.58f)
                        lineTo(18.0f, 14.0f)
                        lineToRelative(-6.0f, -6.0f)
                        lineToRelative(-6.0f, 6.0f)
                        close()
                    }
                }.build().also { _keyboardArrowUp = it }
            }

        private var _language: ImageVector? = null
        val Language: ImageVector
            get() {
                _language?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Language",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(11.99f, 2.0f)
                        curveTo(6.47f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                        reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
                        curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
                        reflectiveCurveTo(17.52f, 2.0f, 11.99f, 2.0f)
                        close()
                        moveTo(18.92f, 8.0f)
                        horizontalLineToRelative(-2.95f)
                        curveToRelative(-0.32f, -1.25f, -0.78f, -2.45f, -1.38f, -3.56f)
                        curveToRelative(1.84f, 0.63f, 3.37f, 1.91f, 4.33f, 3.56f)
                        close()
                        moveTo(12.0f, 4.04f)
                        curveToRelative(0.83f, 1.2f, 1.48f, 2.53f, 1.91f, 3.96f)
                        horizontalLineToRelative(-3.82f)
                        curveToRelative(0.43f, -1.43f, 1.08f, -2.76f, 1.91f, -3.96f)
                        close()
                        moveTo(4.26f, 14.0f)
                        curveTo(4.1f, 13.36f, 4.0f, 12.69f, 4.0f, 12.0f)
                        reflectiveCurveToRelative(0.1f, -1.36f, 0.26f, -2.0f)
                        horizontalLineToRelative(3.38f)
                        curveToRelative(-0.08f, 0.66f, -0.14f, 1.32f, -0.14f, 2.0f)
                        curveToRelative(0.0f, 0.68f, 0.06f, 1.34f, 0.14f, 2.0f)
                        lineTo(4.26f, 14.0f)
                        close()
                        moveTo(5.08f, 16.0f)
                        horizontalLineToRelative(2.95f)
                        curveToRelative(0.32f, 1.25f, 0.78f, 2.45f, 1.38f, 3.56f)
                        curveToRelative(-1.84f, -0.63f, -3.37f, -1.9f, -4.33f, -3.56f)
                        close()
                        moveTo(8.03f, 8.0f)
                        lineTo(5.08f, 8.0f)
                        curveToRelative(0.96f, -1.66f, 2.49f, -2.93f, 4.33f, -3.56f)
                        curveTo(8.81f, 5.55f, 8.35f, 6.75f, 8.03f, 8.0f)
                        close()
                        moveTo(12.0f, 19.96f)
                        curveToRelative(-0.83f, -1.2f, -1.48f, -2.53f, -1.91f, -3.96f)
                        horizontalLineToRelative(3.82f)
                        curveToRelative(-0.43f, 1.43f, -1.08f, 2.76f, -1.91f, 3.96f)
                        close()
                        moveTo(14.34f, 14.0f)
                        lineTo(9.66f, 14.0f)
                        curveToRelative(-0.09f, -0.66f, -0.16f, -1.32f, -0.16f, -2.0f)
                        curveToRelative(0.0f, -0.68f, 0.07f, -1.35f, 0.16f, -2.0f)
                        horizontalLineToRelative(4.68f)
                        curveToRelative(0.09f, 0.65f, 0.16f, 1.32f, 0.16f, 2.0f)
                        curveToRelative(0.0f, 0.68f, -0.07f, 1.34f, -0.16f, 2.0f)
                        close()
                        moveTo(14.59f, 19.56f)
                        curveToRelative(0.6f, -1.11f, 1.06f, -2.31f, 1.38f, -3.56f)
                        horizontalLineToRelative(2.95f)
                        curveToRelative(-0.96f, 1.65f, -2.49f, 2.93f, -4.33f, 3.56f)
                        close()
                        moveTo(16.36f, 14.0f)
                        curveToRelative(0.08f, -0.66f, 0.14f, -1.32f, 0.14f, -2.0f)
                        curveToRelative(0.0f, -0.68f, -0.06f, -1.34f, -0.14f, -2.0f)
                        horizontalLineToRelative(3.38f)
                        curveToRelative(0.16f, 0.64f, 0.26f, 1.31f, 0.26f, 2.0f)
                        reflectiveCurveToRelative(-0.1f, 1.36f, -0.26f, 2.0f)
                        horizontalLineToRelative(-3.38f)
                        close()
                    }
                }.build().also { _language = it }
            }

        private var _layers: ImageVector? = null
        val Layers: ImageVector
            get() {
                _layers?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Layers",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(11.99f, 18.54f)
                        lineToRelative(-7.37f, -5.73f)
                        lineTo(3.0f, 14.07f)
                        lineToRelative(9.0f, 7.0f)
                        lineToRelative(9.0f, -7.0f)
                        lineToRelative(-1.63f, -1.27f)
                        lineToRelative(-7.38f, 5.74f)
                        close()
                        moveTo(12.0f, 16.0f)
                        lineToRelative(7.36f, -5.73f)
                        lineTo(21.0f, 9.0f)
                        lineToRelative(-9.0f, -7.0f)
                        lineToRelative(-9.0f, 7.0f)
                        lineToRelative(1.63f, 1.27f)
                        lineTo(12.0f, 16.0f)
                        close()
                    }
                }.build().also { _layers = it }
            }

        private var _lightMode: ImageVector? = null
        val LightMode: ImageVector
            get() {
                _lightMode?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.LightMode",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 7.0f)
                        curveToRelative(-2.76f, 0.0f, -5.0f, 2.24f, -5.0f, 5.0f)
                        reflectiveCurveToRelative(2.24f, 5.0f, 5.0f, 5.0f)
                        reflectiveCurveToRelative(5.0f, -2.24f, 5.0f, -5.0f)
                        reflectiveCurveTo(14.76f, 7.0f, 12.0f, 7.0f)
                        lineTo(12.0f, 7.0f)
                        close()
                        moveTo(2.0f, 13.0f)
                        lineToRelative(2.0f, 0.0f)
                        curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                        reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                        lineToRelative(-2.0f, 0.0f)
                        curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                        reflectiveCurveTo(1.45f, 13.0f, 2.0f, 13.0f)
                        close()
                        moveTo(20.0f, 13.0f)
                        lineToRelative(2.0f, 0.0f)
                        curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                        reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                        lineToRelative(-2.0f, 0.0f)
                        curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                        reflectiveCurveTo(19.45f, 13.0f, 20.0f, 13.0f)
                        close()
                        moveTo(11.0f, 2.0f)
                        verticalLineToRelative(2.0f)
                        curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                        reflectiveCurveToRelative(1.0f, -0.45f, 1.0f, -1.0f)
                        verticalLineTo(2.0f)
                        curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                        reflectiveCurveTo(11.0f, 1.45f, 11.0f, 2.0f)
                        close()
                        moveTo(11.0f, 20.0f)
                        verticalLineToRelative(2.0f)
                        curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                        reflectiveCurveToRelative(1.0f, -0.45f, 1.0f, -1.0f)
                        verticalLineToRelative(-2.0f)
                        curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                        curveTo(11.45f, 19.0f, 11.0f, 19.45f, 11.0f, 20.0f)
                        close()
                        moveTo(5.99f, 4.58f)
                        curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.41f, 0.0f)
                        curveToRelative(-0.39f, 0.39f, -0.39f, 1.03f, 0.0f, 1.41f)
                        lineToRelative(1.06f, 1.06f)
                        curveToRelative(0.39f, 0.39f, 1.03f, 0.39f, 1.41f, 0.0f)
                        reflectiveCurveToRelative(0.39f, -1.03f, 0.0f, -1.41f)
                        lineTo(5.99f, 4.58f)
                        close()
                        moveTo(18.36f, 16.95f)
                        curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.41f, 0.0f)
                        curveToRelative(-0.39f, 0.39f, -0.39f, 1.03f, 0.0f, 1.41f)
                        lineToRelative(1.06f, 1.06f)
                        curveToRelative(0.39f, 0.39f, 1.03f, 0.39f, 1.41f, 0.0f)
                        curveToRelative(0.39f, -0.39f, 0.39f, -1.03f, 0.0f, -1.41f)
                        lineTo(18.36f, 16.95f)
                        close()
                        moveTo(19.42f, 5.99f)
                        curveToRelative(0.39f, -0.39f, 0.39f, -1.03f, 0.0f, -1.41f)
                        curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.41f, 0.0f)
                        lineToRelative(-1.06f, 1.06f)
                        curveToRelative(-0.39f, 0.39f, -0.39f, 1.03f, 0.0f, 1.41f)
                        reflectiveCurveToRelative(1.03f, 0.39f, 1.41f, 0.0f)
                        lineTo(19.42f, 5.99f)
                        close()
                        moveTo(7.05f, 18.36f)
                        curveToRelative(0.39f, -0.39f, 0.39f, -1.03f, 0.0f, -1.41f)
                        curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.41f, 0.0f)
                        lineToRelative(-1.06f, 1.06f)
                        curveToRelative(-0.39f, 0.39f, -0.39f, 1.03f, 0.0f, 1.41f)
                        reflectiveCurveToRelative(1.03f, 0.39f, 1.41f, 0.0f)
                        lineTo(7.05f, 18.36f)
                        close()
                    }
                }.build().also { _lightMode = it }
            }

        private var _memory: ImageVector? = null
        val Memory: ImageVector
            get() {
                _memory?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Memory",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(15.0f, 9.0f)
                        lineTo(9.0f, 9.0f)
                        verticalLineToRelative(6.0f)
                        horizontalLineToRelative(6.0f)
                        lineTo(15.0f, 9.0f)
                        close()
                        moveTo(13.0f, 13.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(21.0f, 11.0f)
                        lineTo(21.0f, 9.0f)
                        horizontalLineToRelative(-2.0f)
                        lineTo(19.0f, 7.0f)
                        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                        horizontalLineToRelative(-2.0f)
                        lineTo(15.0f, 3.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(-2.0f)
                        lineTo(11.0f, 3.0f)
                        lineTo(9.0f, 3.0f)
                        verticalLineToRelative(2.0f)
                        lineTo(7.0f, 5.0f)
                        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                        verticalLineToRelative(2.0f)
                        lineTo(3.0f, 9.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        lineTo(3.0f, 13.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        close()
                        moveTo(17.0f, 17.0f)
                        lineTo(7.0f, 17.0f)
                        lineTo(7.0f, 7.0f)
                        horizontalLineToRelative(10.0f)
                        verticalLineToRelative(10.0f)
                        close()
                    }
                }.build().also { _memory = it }
            }

        private var _monitorHeart: ImageVector? = null
        val MonitorHeart: ImageVector
            get() {
                _monitorHeart?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.MonitorHeart",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(15.11f, 12.45f)
                        lineTo(14.0f, 10.24f)
                        lineToRelative(-3.11f, 6.21f)
                        curveTo(10.73f, 16.79f, 10.38f, 17.0f, 10.0f, 17.0f)
                        reflectiveCurveToRelative(-0.73f, -0.21f, -0.89f, -0.55f)
                        lineTo(7.38f, 13.0f)
                        horizontalLineTo(2.0f)
                        verticalLineToRelative(5.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(16.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineToRelative(-5.0f)
                        horizontalLineToRelative(-6.0f)
                        curveTo(15.62f, 13.0f, 15.27f, 12.79f, 15.11f, 12.45f)
                        close()
                    }
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(20.0f, 4.0f)
                        horizontalLineTo(4.0f)
                        curveTo(2.9f, 4.0f, 2.0f, 4.9f, 2.0f, 6.0f)
                        verticalLineToRelative(5.0f)
                        horizontalLineToRelative(6.0f)
                        curveToRelative(0.38f, 0.0f, 0.73f, 0.21f, 0.89f, 0.55f)
                        lineTo(10.0f, 13.76f)
                        lineToRelative(3.11f, -6.21f)
                        curveToRelative(0.34f, -0.68f, 1.45f, -0.68f, 1.79f, 0.0f)
                        lineTo(16.62f, 11.0f)
                        horizontalLineTo(22.0f)
                        verticalLineTo(6.0f)
                        curveTo(22.0f, 4.9f, 21.1f, 4.0f, 20.0f, 4.0f)
                        close()
                    }
                }.build().also { _monitorHeart = it }
            }

        private var _musicNote: ImageVector? = null
        val MusicNote: ImageVector
            get() {
                _musicNote?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.MusicNote",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 3.0f)
                        verticalLineToRelative(10.55f)
                        curveToRelative(-0.59f, -0.34f, -1.27f, -0.55f, -2.0f, -0.55f)
                        curveToRelative(-2.21f, 0.0f, -4.0f, 1.79f, -4.0f, 4.0f)
                        reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
                        reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
                        verticalLineTo(7.0f)
                        horizontalLineToRelative(4.0f)
                        verticalLineTo(3.0f)
                        horizontalLineToRelative(-6.0f)
                        close()
                    }
                }.build().also { _musicNote = it }
            }

        private var _newReleases: ImageVector? = null
        val NewReleases: ImageVector
            get() {
                _newReleases?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.NewReleases",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(23.0f, 12.0f)
                        lineToRelative(-2.44f, -2.78f)
                        lineToRelative(0.34f, -3.68f)
                        lineToRelative(-3.61f, -0.82f)
                        lineToRelative(-1.89f, -3.18f)
                        lineTo(12.0f, 3.0f)
                        lineTo(8.6f, 1.54f)
                        lineTo(6.71f, 4.72f)
                        lineToRelative(-3.61f, 0.81f)
                        lineToRelative(0.34f, 3.68f)
                        lineTo(1.0f, 12.0f)
                        lineToRelative(2.44f, 2.78f)
                        lineToRelative(-0.34f, 3.69f)
                        lineToRelative(3.61f, 0.82f)
                        lineToRelative(1.89f, 3.18f)
                        lineTo(12.0f, 21.0f)
                        lineToRelative(3.4f, 1.46f)
                        lineToRelative(1.89f, -3.18f)
                        lineToRelative(3.61f, -0.82f)
                        lineToRelative(-0.34f, -3.68f)
                        lineTo(23.0f, 12.0f)
                        close()
                        moveTo(13.0f, 17.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(13.0f, 13.0f)
                        horizontalLineToRelative(-2.0f)
                        lineTo(11.0f, 7.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(6.0f)
                        close()
                    }
                }.build().also { _newReleases = it }
            }

        private var _palette: ImageVector? = null
        val Palette: ImageVector
            get() {
                _palette?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Palette",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 2.0f)
                        curveTo(6.49f, 2.0f, 2.0f, 6.49f, 2.0f, 12.0f)
                        reflectiveCurveToRelative(4.49f, 10.0f, 10.0f, 10.0f)
                        curveToRelative(1.38f, 0.0f, 2.5f, -1.12f, 2.5f, -2.5f)
                        curveToRelative(0.0f, -0.61f, -0.23f, -1.2f, -0.64f, -1.67f)
                        curveToRelative(-0.08f, -0.1f, -0.13f, -0.21f, -0.13f, -0.33f)
                        curveToRelative(0.0f, -0.28f, 0.22f, -0.5f, 0.5f, -0.5f)
                        horizontalLineTo(16.0f)
                        curveToRelative(3.31f, 0.0f, 6.0f, -2.69f, 6.0f, -6.0f)
                        curveTo(22.0f, 6.04f, 17.51f, 2.0f, 12.0f, 2.0f)
                        close()
                        moveTo(17.5f, 13.0f)
                        curveToRelative(-0.83f, 0.0f, -1.5f, -0.67f, -1.5f, -1.5f)
                        curveToRelative(0.0f, -0.83f, 0.67f, -1.5f, 1.5f, -1.5f)
                        reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
                        curveTo(19.0f, 12.33f, 18.33f, 13.0f, 17.5f, 13.0f)
                        close()
                        moveTo(14.5f, 9.0f)
                        curveTo(13.67f, 9.0f, 13.0f, 8.33f, 13.0f, 7.5f)
                        curveTo(13.0f, 6.67f, 13.67f, 6.0f, 14.5f, 6.0f)
                        reflectiveCurveTo(16.0f, 6.67f, 16.0f, 7.5f)
                        curveTo(16.0f, 8.33f, 15.33f, 9.0f, 14.5f, 9.0f)
                        close()
                        moveTo(5.0f, 11.5f)
                        curveTo(5.0f, 10.67f, 5.67f, 10.0f, 6.5f, 10.0f)
                        reflectiveCurveTo(8.0f, 10.67f, 8.0f, 11.5f)
                        curveTo(8.0f, 12.33f, 7.33f, 13.0f, 6.5f, 13.0f)
                        reflectiveCurveTo(5.0f, 12.33f, 5.0f, 11.5f)
                        close()
                        moveTo(11.0f, 7.5f)
                        curveTo(11.0f, 8.33f, 10.33f, 9.0f, 9.5f, 9.0f)
                        reflectiveCurveTo(8.0f, 8.33f, 8.0f, 7.5f)
                        curveTo(8.0f, 6.67f, 8.67f, 6.0f, 9.5f, 6.0f)
                        reflectiveCurveTo(11.0f, 6.67f, 11.0f, 7.5f)
                        close()
                    }
                }.build().also { _palette = it }
            }

        private var _pause: ImageVector? = null
        val Pause: ImageVector
            get() {
                _pause?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Pause",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(6.0f, 19.0f)
                        horizontalLineToRelative(4.0f)
                        lineTo(10.0f, 5.0f)
                        lineTo(6.0f, 5.0f)
                        verticalLineToRelative(14.0f)
                        close()
                        moveTo(14.0f, 5.0f)
                        verticalLineToRelative(14.0f)
                        horizontalLineToRelative(4.0f)
                        lineTo(18.0f, 5.0f)
                        horizontalLineToRelative(-4.0f)
                        close()
                    }
                }.build().also { _pause = it }
            }

        private var _playArrow: ImageVector? = null
        val PlayArrow: ImageVector
            get() {
                _playArrow?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.PlayArrow",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(8.0f, 5.0f)
                        verticalLineToRelative(14.0f)
                        lineToRelative(11.0f, -7.0f)
                        close()
                    }
                }.build().also { _playArrow = it }
            }

        private var _public: ImageVector? = null
        val Public: ImageVector
            get() {
                _public?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Public",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 2.0f)
                        curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                        reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                        reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                        reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                        close()
                        moveTo(11.0f, 19.93f)
                        curveToRelative(-3.95f, -0.49f, -7.0f, -3.85f, -7.0f, -7.93f)
                        curveToRelative(0.0f, -0.62f, 0.08f, -1.21f, 0.21f, -1.79f)
                        lineTo(9.0f, 15.0f)
                        verticalLineToRelative(1.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        verticalLineToRelative(1.93f)
                        close()
                        moveTo(17.9f, 17.39f)
                        curveToRelative(-0.26f, -0.81f, -1.0f, -1.39f, -1.9f, -1.39f)
                        horizontalLineToRelative(-1.0f)
                        verticalLineToRelative(-3.0f)
                        curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                        lineTo(8.0f, 12.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                        lineTo(11.0f, 7.0f)
                        horizontalLineToRelative(2.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineToRelative(-0.41f)
                        curveToRelative(2.93f, 1.19f, 5.0f, 4.06f, 5.0f, 7.41f)
                        curveToRelative(0.0f, 2.08f, -0.8f, 3.97f, -2.1f, 5.39f)
                        close()
                    }
                }.build().also { _public = it }
            }

        private var _refresh: ImageVector? = null
        val Refresh: ImageVector
            get() {
                _refresh?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Refresh",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(17.65f, 6.35f)
                        curveTo(16.2f, 4.9f, 14.21f, 4.0f, 12.0f, 4.0f)
                        curveToRelative(-4.42f, 0.0f, -7.99f, 3.58f, -7.99f, 8.0f)
                        reflectiveCurveToRelative(3.57f, 8.0f, 7.99f, 8.0f)
                        curveToRelative(3.73f, 0.0f, 6.84f, -2.55f, 7.73f, -6.0f)
                        horizontalLineToRelative(-2.08f)
                        curveToRelative(-0.82f, 2.33f, -3.04f, 4.0f, -5.65f, 4.0f)
                        curveToRelative(-3.31f, 0.0f, -6.0f, -2.69f, -6.0f, -6.0f)
                        reflectiveCurveToRelative(2.69f, -6.0f, 6.0f, -6.0f)
                        curveToRelative(1.66f, 0.0f, 3.14f, 0.69f, 4.22f, 1.78f)
                        lineTo(13.0f, 11.0f)
                        horizontalLineToRelative(7.0f)
                        verticalLineTo(4.0f)
                        lineToRelative(-2.35f, 2.35f)
                        close()
                    }
                }.build().also { _refresh = it }
            }

        private var _settings: ImageVector? = null
        val Settings: ImageVector
            get() {
                _settings?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Settings",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(19.14f, 12.94f)
                        curveToRelative(0.04f, -0.3f, 0.06f, -0.61f, 0.06f, -0.94f)
                        curveToRelative(0.0f, -0.32f, -0.02f, -0.64f, -0.07f, -0.94f)
                        lineToRelative(2.03f, -1.58f)
                        curveToRelative(0.18f, -0.14f, 0.23f, -0.41f, 0.12f, -0.61f)
                        lineToRelative(-1.92f, -3.32f)
                        curveToRelative(-0.12f, -0.22f, -0.37f, -0.29f, -0.59f, -0.22f)
                        lineToRelative(-2.39f, 0.96f)
                        curveToRelative(-0.5f, -0.38f, -1.03f, -0.7f, -1.62f, -0.94f)
                        lineTo(14.4f, 2.81f)
                        curveToRelative(-0.04f, -0.24f, -0.24f, -0.41f, -0.48f, -0.41f)
                        horizontalLineToRelative(-3.84f)
                        curveToRelative(-0.24f, 0.0f, -0.43f, 0.17f, -0.47f, 0.41f)
                        lineTo(9.25f, 5.35f)
                        curveTo(8.66f, 5.59f, 8.12f, 5.92f, 7.63f, 6.29f)
                        lineTo(5.24f, 5.33f)
                        curveToRelative(-0.22f, -0.08f, -0.47f, 0.0f, -0.59f, 0.22f)
                        lineTo(2.74f, 8.87f)
                        curveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f)
                        lineToRelative(2.03f, 1.58f)
                        curveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12.0f)
                        reflectiveCurveToRelative(0.02f, 0.64f, 0.07f, 0.94f)
                        lineToRelative(-2.03f, 1.58f)
                        curveToRelative(-0.18f, 0.14f, -0.23f, 0.41f, -0.12f, 0.61f)
                        lineToRelative(1.92f, 3.32f)
                        curveToRelative(0.12f, 0.22f, 0.37f, 0.29f, 0.59f, 0.22f)
                        lineToRelative(2.39f, -0.96f)
                        curveToRelative(0.5f, 0.38f, 1.03f, 0.7f, 1.62f, 0.94f)
                        lineToRelative(0.36f, 2.54f)
                        curveToRelative(0.05f, 0.24f, 0.24f, 0.41f, 0.48f, 0.41f)
                        horizontalLineToRelative(3.84f)
                        curveToRelative(0.24f, 0.0f, 0.44f, -0.17f, 0.47f, -0.41f)
                        lineToRelative(0.36f, -2.54f)
                        curveToRelative(0.59f, -0.24f, 1.13f, -0.56f, 1.62f, -0.94f)
                        lineToRelative(2.39f, 0.96f)
                        curveToRelative(0.22f, 0.08f, 0.47f, 0.0f, 0.59f, -0.22f)
                        lineToRelative(1.92f, -3.32f)
                        curveToRelative(0.12f, -0.22f, 0.07f, -0.47f, -0.12f, -0.61f)
                        lineTo(19.14f, 12.94f)
                        close()
                        moveTo(12.0f, 15.6f)
                        curveToRelative(-1.98f, 0.0f, -3.6f, -1.62f, -3.6f, -3.6f)
                        reflectiveCurveToRelative(1.62f, -3.6f, 3.6f, -3.6f)
                        reflectiveCurveToRelative(3.6f, 1.62f, 3.6f, 3.6f)
                        reflectiveCurveTo(13.98f, 15.6f, 12.0f, 15.6f)
                        close()
                    }
                }.build().also { _settings = it }
            }

        private var _shutterSpeed: ImageVector? = null
        val ShutterSpeed: ImageVector
            get() {
                _shutterSpeed?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.ShutterSpeed",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(15.0f, 1.0f)
                        lineTo(9.0f, 1.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(6.0f)
                        lineTo(15.0f, 1.0f)
                        close()
                        moveTo(19.03f, 7.39f)
                        lineToRelative(1.42f, -1.42f)
                        curveToRelative(-0.43f, -0.51f, -0.9f, -0.99f, -1.41f, -1.41f)
                        lineToRelative(-1.42f, 1.42f)
                        curveTo(16.07f, 4.74f, 14.12f, 4.0f, 12.0f, 4.0f)
                        curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
                        reflectiveCurveToRelative(4.02f, 9.0f, 9.0f, 9.0f)
                        reflectiveCurveToRelative(9.0f, -4.03f, 9.0f, -9.0f)
                        curveToRelative(0.0f, -2.12f, -0.74f, -4.07f, -1.97f, -5.61f)
                        close()
                        moveTo(12.0f, 20.0f)
                        curveToRelative(-3.87f, 0.0f, -7.0f, -3.13f, -7.0f, -7.0f)
                        reflectiveCurveToRelative(3.13f, -7.0f, 7.0f, -7.0f)
                        reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
                        reflectiveCurveToRelative(-3.13f, 7.0f, -7.0f, 7.0f)
                        close()
                        moveTo(11.68f, 15.0f)
                        lineTo(6.35f, 15.0f)
                        curveToRelative(0.57f, 1.62f, 1.82f, 2.92f, 3.41f, 3.56f)
                        lineToRelative(-0.11f, -0.06f)
                        lineToRelative(2.03f, -3.5f)
                        close()
                        moveTo(17.65f, 11.0f)
                        curveToRelative(-0.57f, -1.6f, -1.78f, -2.89f, -3.34f, -3.54f)
                        lineTo(12.26f, 11.0f)
                        horizontalLineToRelative(5.39f)
                        close()
                        moveTo(10.61f, 18.83f)
                        curveToRelative(0.45f, 0.11f, 0.91f, 0.17f, 1.39f, 0.17f)
                        curveToRelative(1.34f, 0.0f, 2.57f, -0.45f, 3.57f, -1.19f)
                        lineToRelative(-2.11f, -3.9f)
                        lineToRelative(-2.85f, 4.92f)
                        close()
                        moveTo(7.55f, 8.99f)
                        curveTo(6.59f, 10.05f, 6.0f, 11.46f, 6.0f, 13.0f)
                        curveToRelative(0.0f, 0.34f, 0.04f, 0.67f, 0.09f, 1.0f)
                        horizontalLineToRelative(4.72f)
                        lineTo(7.55f, 8.99f)
                        close()
                        moveTo(16.34f, 17.13f)
                        curveTo(17.37f, 16.06f, 18.0f, 14.6f, 18.0f, 13.0f)
                        curveToRelative(0.0f, -0.34f, -0.04f, -0.67f, -0.09f, -1.0f)
                        horizontalLineToRelative(-4.34f)
                        lineToRelative(2.77f, 5.13f)
                        close()
                        moveTo(13.33f, 7.15f)
                        curveTo(12.9f, 7.06f, 12.46f, 7.0f, 12.0f, 7.0f)
                        curveToRelative(-1.4f, 0.0f, -2.69f, 0.49f, -3.71f, 1.29f)
                        lineToRelative(2.32f, 3.56f)
                        lineToRelative(2.72f, -4.7f)
                        close()
                    }
                }.build().also { _shutterSpeed = it }
            }

        private var _skipNext: ImageVector? = null
        val SkipNext: ImageVector
            get() {
                _skipNext?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.SkipNext",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(6.0f, 18.0f)
                        lineToRelative(8.5f, -6.0f)
                        lineTo(6.0f, 6.0f)
                        verticalLineToRelative(12.0f)
                        close()
                        moveTo(16.0f, 6.0f)
                        verticalLineToRelative(12.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineTo(6.0f)
                        horizontalLineToRelative(-2.0f)
                        close()
                    }
                }.build().also { _skipNext = it }
            }

        private var _skipPrevious: ImageVector? = null
        val SkipPrevious: ImageVector
            get() {
                _skipPrevious?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.SkipPrevious",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(6.0f, 6.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(12.0f)
                        lineTo(6.0f, 18.0f)
                        close()
                        moveTo(9.5f, 12.0f)
                        lineToRelative(8.5f, 6.0f)
                        lineTo(18.0f, 6.0f)
                        close()
                    }
                }.build().also { _skipPrevious = it }
            }

        private var _speed: ImageVector? = null
        val Speed: ImageVector
            get() {
                _speed?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Speed",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(20.38f, 8.57f)
                        lineToRelative(-1.23f, 1.85f)
                        arcToRelative(8.0f, 8.0f, 0.0f, false, true, -0.22f, 7.58f)
                        lineTo(5.07f, 18.0f)
                        arcTo(8.0f, 8.0f, 0.0f, false, true, 15.58f, 6.85f)
                        lineToRelative(1.85f, -1.23f)
                        arcTo(10.0f, 10.0f, 0.0f, false, false, 3.35f, 19.0f)
                        arcToRelative(2.0f, 2.0f, 0.0f, false, false, 1.72f, 1.0f)
                        horizontalLineToRelative(13.85f)
                        arcToRelative(2.0f, 2.0f, 0.0f, false, false, 1.74f, -1.0f)
                        arcToRelative(10.0f, 10.0f, 0.0f, false, false, -0.27f, -10.44f)
                        close()
                        moveTo(10.59f, 15.41f)
                        arcToRelative(2.0f, 2.0f, 0.0f, false, false, 2.83f, 0.0f)
                        lineToRelative(5.66f, -8.49f)
                        lineToRelative(-8.49f, 5.66f)
                        arcToRelative(2.0f, 2.0f, 0.0f, false, false, 0.0f, 2.83f)
                        close()
                    }
                }.build().also { _speed = it }
            }

        private var _stop: ImageVector? = null
        val Stop: ImageVector
            get() {
                _stop?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Stop",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(6.0f, 6.0f)
                        horizontalLineToRelative(12.0f)
                        verticalLineToRelative(12.0f)
                        horizontalLineTo(6.0f)
                        close()
                    }
                }.build().also { _stop = it }
            }

        private var _straighten: ImageVector? = null
        val Straighten: ImageVector
            get() {
                _straighten?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Straighten",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(21.0f, 6.0f)
                        lineTo(3.0f, 6.0f)
                        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                        verticalLineToRelative(8.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(18.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        lineTo(23.0f, 8.0f)
                        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                        close()
                        moveTo(21.0f, 16.0f)
                        lineTo(3.0f, 16.0f)
                        lineTo(3.0f, 8.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(4.0f)
                        horizontalLineToRelative(2.0f)
                        lineTo(7.0f, 8.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(4.0f)
                        horizontalLineToRelative(2.0f)
                        lineTo(11.0f, 8.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(4.0f)
                        horizontalLineToRelative(2.0f)
                        lineTo(15.0f, 8.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(4.0f)
                        horizontalLineToRelative(2.0f)
                        lineTo(19.0f, 8.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(8.0f)
                        close()
                    }
                }.build().also { _straighten = it }
            }

        private var _sync: ImageVector? = null
        val Sync: ImageVector
            get() {
                _sync?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Sync",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 4.0f)
                        lineTo(12.0f, 1.0f)
                        lineTo(8.0f, 5.0f)
                        lineToRelative(4.0f, 4.0f)
                        lineTo(12.0f, 6.0f)
                        curveToRelative(3.31f, 0.0f, 6.0f, 2.69f, 6.0f, 6.0f)
                        curveToRelative(0.0f, 1.01f, -0.25f, 1.97f, -0.7f, 2.8f)
                        lineToRelative(1.46f, 1.46f)
                        curveTo(19.54f, 15.03f, 20.0f, 13.57f, 20.0f, 12.0f)
                        curveToRelative(0.0f, -4.42f, -3.58f, -8.0f, -8.0f, -8.0f)
                        close()
                        moveTo(12.0f, 18.0f)
                        curveToRelative(-3.31f, 0.0f, -6.0f, -2.69f, -6.0f, -6.0f)
                        curveToRelative(0.0f, -1.01f, 0.25f, -1.97f, 0.7f, -2.8f)
                        lineTo(5.24f, 7.74f)
                        curveTo(4.46f, 8.97f, 4.0f, 10.43f, 4.0f, 12.0f)
                        curveToRelative(0.0f, 4.42f, 3.58f, 8.0f, 8.0f, 8.0f)
                        verticalLineToRelative(3.0f)
                        lineToRelative(4.0f, -4.0f)
                        lineToRelative(-4.0f, -4.0f)
                        verticalLineToRelative(3.0f)
                        close()
                    }
                }.build().also { _sync = it }
            }

        private var _systemUpdate: ImageVector? = null
        val SystemUpdate: ImageVector
            get() {
                _systemUpdate?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.SystemUpdate",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(17.0f, 1.01f)
                        lineTo(7.0f, 1.0f)
                        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                        verticalLineToRelative(18.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(10.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        lineTo(19.0f, 3.0f)
                        curveToRelative(0.0f, -1.1f, -0.9f, -1.99f, -2.0f, -1.99f)
                        close()
                        moveTo(17.0f, 19.0f)
                        lineTo(7.0f, 19.0f)
                        lineTo(7.0f, 5.0f)
                        horizontalLineToRelative(10.0f)
                        verticalLineToRelative(14.0f)
                        close()
                        moveTo(16.0f, 13.0f)
                        horizontalLineToRelative(-3.0f)
                        lineTo(13.0f, 8.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(5.0f)
                        lineTo(8.0f, 13.0f)
                        lineToRelative(4.0f, 4.0f)
                        lineToRelative(4.0f, -4.0f)
                        close()
                    }
                }.build().also { _systemUpdate = it }
            }

        private var _timeline: ImageVector? = null
        val Timeline: ImageVector
            get() {
                _timeline?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Timeline",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(23.0f, 8.0f)
                        curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
                        curveToRelative(-0.18f, 0.0f, -0.35f, -0.02f, -0.51f, -0.07f)
                        lineToRelative(-3.56f, 3.55f)
                        curveTo(16.98f, 13.64f, 17.0f, 13.82f, 17.0f, 14.0f)
                        curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
                        reflectiveCurveToRelative(-2.0f, -0.9f, -2.0f, -2.0f)
                        curveToRelative(0.0f, -0.18f, 0.02f, -0.36f, 0.07f, -0.52f)
                        lineToRelative(-2.55f, -2.55f)
                        curveTo(10.36f, 10.98f, 10.18f, 11.0f, 10.0f, 11.0f)
                        reflectiveCurveToRelative(-0.36f, -0.02f, -0.52f, -0.07f)
                        lineToRelative(-4.55f, 4.56f)
                        curveTo(4.98f, 15.65f, 5.0f, 15.82f, 5.0f, 16.0f)
                        curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
                        reflectiveCurveToRelative(-2.0f, -0.9f, -2.0f, -2.0f)
                        reflectiveCurveToRelative(0.9f, -2.0f, 2.0f, -2.0f)
                        curveToRelative(0.18f, 0.0f, 0.35f, 0.02f, 0.51f, 0.07f)
                        lineToRelative(4.56f, -4.55f)
                        curveTo(8.02f, 9.36f, 8.0f, 9.18f, 8.0f, 9.0f)
                        curveToRelative(0.0f, -1.1f, 0.9f, -2.0f, 2.0f, -2.0f)
                        reflectiveCurveToRelative(2.0f, 0.9f, 2.0f, 2.0f)
                        curveToRelative(0.0f, 0.18f, -0.02f, 0.36f, -0.07f, 0.52f)
                        lineToRelative(2.55f, 2.55f)
                        curveTo(14.64f, 12.02f, 14.82f, 12.0f, 15.0f, 12.0f)
                        reflectiveCurveToRelative(0.36f, 0.02f, 0.52f, 0.07f)
                        lineToRelative(3.55f, -3.56f)
                        curveTo(19.02f, 8.35f, 19.0f, 8.18f, 19.0f, 8.0f)
                        curveToRelative(0.0f, -1.1f, 0.9f, -2.0f, 2.0f, -2.0f)
                        reflectiveCurveTo(23.0f, 6.9f, 23.0f, 8.0f)
                        close()
                    }
                }.build().also { _timeline = it }
            }

        private var _touchApp: ImageVector? = null
        val TouchApp: ImageVector
            get() {
                _touchApp?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.TouchApp",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(9.0f, 11.24f)
                        verticalLineTo(7.5f)
                        curveTo(9.0f, 6.12f, 10.12f, 5.0f, 11.5f, 5.0f)
                        reflectiveCurveTo(14.0f, 6.12f, 14.0f, 7.5f)
                        verticalLineToRelative(3.74f)
                        curveToRelative(1.21f, -0.81f, 2.0f, -2.18f, 2.0f, -3.74f)
                        curveTo(16.0f, 5.01f, 13.99f, 3.0f, 11.5f, 3.0f)
                        reflectiveCurveTo(7.0f, 5.01f, 7.0f, 7.5f)
                        curveTo(7.0f, 9.06f, 7.79f, 10.43f, 9.0f, 11.24f)
                        close()
                        moveTo(18.84f, 15.87f)
                        lineToRelative(-4.54f, -2.26f)
                        curveToRelative(-0.17f, -0.07f, -0.35f, -0.11f, -0.54f, -0.11f)
                        horizontalLineTo(13.0f)
                        verticalLineToRelative(-6.0f)
                        curveTo(13.0f, 6.67f, 12.33f, 6.0f, 11.5f, 6.0f)
                        reflectiveCurveTo(10.0f, 6.67f, 10.0f, 7.5f)
                        verticalLineToRelative(10.74f)
                        curveToRelative(-3.6f, -0.76f, -3.54f, -0.75f, -3.67f, -0.75f)
                        curveToRelative(-0.31f, 0.0f, -0.59f, 0.13f, -0.79f, 0.33f)
                        lineToRelative(-0.79f, 0.8f)
                        lineToRelative(4.94f, 4.94f)
                        curveTo(9.96f, 23.83f, 10.34f, 24.0f, 10.75f, 24.0f)
                        horizontalLineToRelative(6.79f)
                        curveToRelative(0.75f, 0.0f, 1.33f, -0.55f, 1.44f, -1.28f)
                        lineToRelative(0.75f, -5.27f)
                        curveToRelative(0.01f, -0.07f, 0.02f, -0.14f, 0.02f, -0.2f)
                        curveTo(19.75f, 16.63f, 19.37f, 16.09f, 18.84f, 15.87f)
                        close()
                    }
                }.build().also { _touchApp = it }
            }

        private var _translate: ImageVector? = null
        val Translate: ImageVector
            get() {
                _translate?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Translate",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.87f, 15.07f)
                        lineToRelative(-2.54f, -2.51f)
                        lineToRelative(0.03f, -0.03f)
                        curveToRelative(1.74f, -1.94f, 2.98f, -4.17f, 3.71f, -6.53f)
                        lineTo(17.0f, 6.0f)
                        lineTo(17.0f, 4.0f)
                        horizontalLineToRelative(-7.0f)
                        lineTo(10.0f, 2.0f)
                        lineTo(8.0f, 2.0f)
                        verticalLineToRelative(2.0f)
                        lineTo(1.0f, 4.0f)
                        verticalLineToRelative(1.99f)
                        horizontalLineToRelative(11.17f)
                        curveTo(11.5f, 7.92f, 10.44f, 9.75f, 9.0f, 11.35f)
                        curveTo(8.07f, 10.32f, 7.3f, 9.19f, 6.69f, 8.0f)
                        horizontalLineToRelative(-2.0f)
                        curveToRelative(0.73f, 1.63f, 1.73f, 3.17f, 2.98f, 4.56f)
                        lineToRelative(-5.09f, 5.02f)
                        lineTo(4.0f, 19.0f)
                        lineToRelative(5.0f, -5.0f)
                        lineToRelative(3.11f, 3.11f)
                        lineToRelative(0.76f, -2.04f)
                        close()
                        moveTo(18.5f, 10.0f)
                        horizontalLineToRelative(-2.0f)
                        lineTo(12.0f, 22.0f)
                        horizontalLineToRelative(2.0f)
                        lineToRelative(1.12f, -3.0f)
                        horizontalLineToRelative(4.75f)
                        lineTo(21.0f, 22.0f)
                        horizontalLineToRelative(2.0f)
                        lineToRelative(-4.5f, -12.0f)
                        close()
                        moveTo(15.88f, 17.0f)
                        lineToRelative(1.62f, -4.33f)
                        lineTo(19.12f, 17.0f)
                        horizontalLineToRelative(-3.24f)
                        close()
                    }
                }.build().also { _translate = it }
            }

        private var _viewTimeline: ImageVector? = null
        val ViewTimeline: ImageVector
            get() {
                _viewTimeline?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.ViewTimeline",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(19.0f, 3.0f)
                        horizontalLineTo(5.0f)
                        curveTo(3.9f, 3.0f, 3.0f, 3.9f, 3.0f, 5.0f)
                        verticalLineToRelative(14.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(14.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineTo(5.0f)
                        curveTo(21.0f, 3.9f, 20.1f, 3.0f, 19.0f, 3.0f)
                        close()
                        moveTo(12.0f, 17.0f)
                        horizontalLineTo(6.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(6.0f)
                        verticalLineTo(17.0f)
                        close()
                        moveTo(15.0f, 13.0f)
                        horizontalLineTo(9.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(6.0f)
                        verticalLineTo(13.0f)
                        close()
                        moveTo(18.0f, 9.0f)
                        horizontalLineToRelative(-6.0f)
                        verticalLineTo(7.0f)
                        horizontalLineToRelative(6.0f)
                        verticalLineTo(9.0f)
                        close()
                    }
                }.build().also { _viewTimeline = it }
            }

        private var _warning: ImageVector? = null
        val Warning: ImageVector
            get() {
                _warning?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Warning",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(1.0f, 21.0f)
                        horizontalLineToRelative(22.0f)
                        lineTo(12.0f, 2.0f)
                        lineTo(1.0f, 21.0f)
                        close()
                        moveTo(13.0f, 18.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(13.0f, 14.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(-4.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(4.0f)
                        close()
                    }
                }.build().also { _warning = it }
            }

        private var _zoomIn: ImageVector? = null
        val ZoomIn: ImageVector
            get() {
                _zoomIn?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.ZoomIn",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(15.5f, 14.0f)
                        horizontalLineToRelative(-0.79f)
                        lineToRelative(-0.28f, -0.27f)
                        curveTo(15.41f, 12.59f, 16.0f, 11.11f, 16.0f, 9.5f)
                        curveTo(16.0f, 5.91f, 13.09f, 3.0f, 9.5f, 3.0f)
                        reflectiveCurveTo(3.0f, 5.91f, 3.0f, 9.5f)
                        reflectiveCurveTo(5.91f, 16.0f, 9.5f, 16.0f)
                        curveToRelative(1.61f, 0.0f, 3.09f, -0.59f, 4.23f, -1.57f)
                        lineToRelative(0.27f, 0.28f)
                        verticalLineToRelative(0.79f)
                        lineToRelative(5.0f, 4.99f)
                        lineTo(20.49f, 19.0f)
                        lineToRelative(-4.99f, -5.0f)
                        close()
                        moveTo(9.5f, 14.0f)
                        curveTo(7.01f, 14.0f, 5.0f, 11.99f, 5.0f, 9.5f)
                        reflectiveCurveTo(7.01f, 5.0f, 9.5f, 5.0f)
                        reflectiveCurveTo(14.0f, 7.01f, 14.0f, 9.5f)
                        reflectiveCurveTo(11.99f, 14.0f, 9.5f, 14.0f)
                        close()
                    }
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 10.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineTo(9.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineTo(7.0f)
                        verticalLineTo(9.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineTo(7.0f)
                        horizontalLineToRelative(1.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(1.0f)
                        close()
                    }
                }.build().also { _zoomIn = it }
            }

        private var _zoomOut: ImageVector? = null
        val ZoomOut: ImageVector
            get() {
                _zoomOut?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.ZoomOut",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(15.5f, 14.0f)
                        horizontalLineToRelative(-0.79f)
                        lineToRelative(-0.28f, -0.27f)
                        curveTo(15.41f, 12.59f, 16.0f, 11.11f, 16.0f, 9.5f)
                        curveTo(16.0f, 5.91f, 13.09f, 3.0f, 9.5f, 3.0f)
                        reflectiveCurveTo(3.0f, 5.91f, 3.0f, 9.5f)
                        reflectiveCurveTo(5.91f, 16.0f, 9.5f, 16.0f)
                        curveToRelative(1.61f, 0.0f, 3.09f, -0.59f, 4.23f, -1.57f)
                        lineToRelative(0.27f, 0.28f)
                        verticalLineToRelative(0.79f)
                        lineToRelative(5.0f, 4.99f)
                        lineTo(20.49f, 19.0f)
                        lineToRelative(-4.99f, -5.0f)
                        close()
                        moveTo(9.5f, 14.0f)
                        curveTo(7.01f, 14.0f, 5.0f, 11.99f, 5.0f, 9.5f)
                        reflectiveCurveTo(7.01f, 5.0f, 9.5f, 5.0f)
                        reflectiveCurveTo(14.0f, 7.01f, 14.0f, 9.5f)
                        reflectiveCurveTo(11.99f, 14.0f, 9.5f, 14.0f)
                        close()
                        moveTo(7.0f, 9.0f)
                        horizontalLineToRelative(5.0f)
                        verticalLineToRelative(1.0f)
                        lineTo(7.0f, 10.0f)
                        close()
                    }
                }.build().also { _zoomOut = it }
            }

        private var _notifications: ImageVector? = null
        val Notifications: ImageVector
            get() {
                _notifications?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Notifications",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 22.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        horizontalLineToRelative(-4.0f)
                        curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 2.0f, 2.0f)
                        close()
                        moveTo(18.0f, 16.0f)
                        verticalLineToRelative(-5.0f)
                        curveToRelative(0.0f, -3.07f, -1.64f, -5.64f, -4.5f, -6.32f)
                        lineTo(13.5f, 4.0f)
                        curveToRelative(0.0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
                        reflectiveCurveToRelative(-1.5f, 0.67f, -1.5f, 1.5f)
                        verticalLineToRelative(0.68f)
                        curveTo(7.63f, 5.36f, 6.0f, 7.92f, 6.0f, 11.0f)
                        verticalLineToRelative(5.0f)
                        lineToRelative(-2.0f, 2.0f)
                        verticalLineToRelative(1.0f)
                        horizontalLineToRelative(16.0f)
                        verticalLineToRelative(-1.0f)
                        lineToRelative(-2.0f, -2.0f)
                        close()
                    }
                }.build().also { _notifications = it }
            }

        private var _security: ImageVector? = null
        val Security: ImageVector
            get() {
                _security?.let { return it }
                return ImageVector.Builder(
                    name = "Filled.Security",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24.0f,
                    viewportHeight = 24.0f
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        moveTo(12.0f, 1.0f)
                        lineTo(3.0f, 5.0f)
                        verticalLineToRelative(6.0f)
                        curveToRelative(0.0f, 5.55f, 3.84f, 10.74f, 9.0f, 12.0f)
                        curveToRelative(5.16f, -1.26f, 9.0f, -6.45f, 9.0f, -12.0f)
                        lineTo(21.0f, 5.0f)
                        lineToRelative(-9.0f, -4.0f)
                        close()
                        moveTo(12.0f, 11.99f)
                        horizontalLineToRelative(7.0f)
                        curveToRelative(-0.53f, 4.12f, -3.28f, 7.79f, -7.0f, 8.94f)
                        lineTo(12.0f, 12.0f)
                        lineTo(5.0f, 12.0f)
                        lineTo(5.0f, 6.3f)
                        lineToRelative(7.0f, -3.11f)
                        verticalLineToRelative(8.8f)
                        close()
                    }
                }.build().also { _security = it }
            }

    }

    val Default = Filled

    object AutoMirrored {
        object Filled {
            private var _arrowBack: ImageVector? = null
            val ArrowBack: ImageVector
                get() {
                    _arrowBack?.let { return it }
                    return ImageVector.Builder(
                        name = "AutoMirrored.Filled.ArrowBack",
                        defaultWidth = 24.dp,
                        defaultHeight = 24.dp,
                        viewportWidth = 24.0f,
                        viewportHeight = 24.0f,
                        autoMirror = true
                    ).apply {
                        path(
                            fill = SolidColor(Color.Black),
                        ) {
                            moveTo(20.0f, 11.0f)
                            horizontalLineTo(7.83f)
                            lineToRelative(5.59f, -5.59f)
                            lineTo(12.0f, 4.0f)
                            lineToRelative(-8.0f, 8.0f)
                            lineToRelative(8.0f, 8.0f)
                            lineToRelative(1.41f, -1.41f)
                            lineTo(7.83f, 13.0f)
                            horizontalLineTo(20.0f)
                            verticalLineToRelative(-2.0f)
                            close()
                        }
                    }.build().also { _arrowBack = it }
                }

            private var _helpOutline: ImageVector? = null
            val HelpOutline: ImageVector
                get() {
                    _helpOutline?.let { return it }
                    return ImageVector.Builder(
                        name = "AutoMirrored.Filled.HelpOutline",
                        defaultWidth = 24.dp,
                        defaultHeight = 24.dp,
                        viewportWidth = 24.0f,
                        viewportHeight = 24.0f,
                        autoMirror = true
                    ).apply {
                        path(
                            fill = SolidColor(Color.Black),
                        ) {
                            moveTo(11.0f, 18.0f)
                            horizontalLineToRelative(2.0f)
                            verticalLineToRelative(-2.0f)
                            horizontalLineToRelative(-2.0f)
                            verticalLineToRelative(2.0f)
                            close()
                            moveTo(12.0f, 2.0f)
                            curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                            reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                            reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                            reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                            close()
                            moveTo(12.0f, 20.0f)
                            curveToRelative(-4.41f, 0.0f, -8.0f, -3.59f, -8.0f, -8.0f)
                            reflectiveCurveToRelative(3.59f, -8.0f, 8.0f, -8.0f)
                            reflectiveCurveToRelative(8.0f, 3.59f, 8.0f, 8.0f)
                            reflectiveCurveToRelative(-3.59f, 8.0f, -8.0f, 8.0f)
                            close()
                            moveTo(12.0f, 6.0f)
                            curveToRelative(-2.21f, 0.0f, -4.0f, 1.79f, -4.0f, 4.0f)
                            horizontalLineToRelative(2.0f)
                            curveToRelative(0.0f, -1.1f, 0.9f, -2.0f, 2.0f, -2.0f)
                            reflectiveCurveToRelative(2.0f, 0.9f, 2.0f, 2.0f)
                            curveToRelative(0.0f, 2.0f, -3.0f, 1.75f, -3.0f, 5.0f)
                            horizontalLineToRelative(2.0f)
                            curveToRelative(0.0f, -2.25f, 3.0f, -2.5f, 3.0f, -5.0f)
                            curveToRelative(0.0f, -2.21f, -1.79f, -4.0f, -4.0f, -4.0f)
                            close()
                        }
                    }.build().also { _helpOutline = it }
                }

            private var _volumeUp: ImageVector? = null
            val VolumeUp: ImageVector
                get() {
                    _volumeUp?.let { return it }
                    return ImageVector.Builder(
                        name = "AutoMirrored.Filled.VolumeUp",
                        defaultWidth = 24.dp,
                        defaultHeight = 24.dp,
                        viewportWidth = 24.0f,
                        viewportHeight = 24.0f,
                        autoMirror = true
                    ).apply {
                        path(
                            fill = SolidColor(Color.Black),
                        ) {
                            moveTo(3.0f, 9.0f)
                            verticalLineToRelative(6.0f)
                            horizontalLineToRelative(4.0f)
                            lineToRelative(5.0f, 5.0f)
                            lineTo(12.0f, 4.0f)
                            lineTo(7.0f, 9.0f)
                            lineTo(3.0f, 9.0f)
                            close()
                            moveTo(16.5f, 12.0f)
                            curveToRelative(0.0f, -1.77f, -1.02f, -3.29f, -2.5f, -4.03f)
                            verticalLineToRelative(8.05f)
                            curveToRelative(1.48f, -0.73f, 2.5f, -2.25f, 2.5f, -4.02f)
                            close()
                            moveTo(14.0f, 3.23f)
                            verticalLineToRelative(2.06f)
                            curveToRelative(2.89f, 0.86f, 5.0f, 3.54f, 5.0f, 6.71f)
                            reflectiveCurveToRelative(-2.11f, 5.85f, -5.0f, 6.71f)
                            verticalLineToRelative(2.06f)
                            curveToRelative(4.01f, -0.91f, 7.0f, -4.49f, 7.0f, -8.77f)
                            reflectiveCurveToRelative(-2.99f, -7.86f, -7.0f, -8.77f)
                            close()
                        }
                    }.build().also { _volumeUp = it }
                }

        }
    }
}
