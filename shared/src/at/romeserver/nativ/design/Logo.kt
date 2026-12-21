package at.romeserver.nativ.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

/** Romeserver-Zeichen (Ring hell, Dreieck Terrakotta-Verlauf) – als Code statt Android-Ressource, damit Linux es auch hat */
val RsLogoMark: ImageVector by lazy {
    ImageVector.Builder("rs_logo_mark", 96.dp, 96.dp, 470f, 470f).apply {
        group(translationX = -21.58f, translationY = -22.00f) {
            addPath(
                addPathNodes("M256,201.62c-20.44,0-86.23,119.29-76.2,139.43s142.48,19.92,152.4,0S276.47,201.63,256,201.62Z"),
                fill = Brush.linearGradient(
                    0.05f to Color(0xFFF1BCAA), 0.5f to Color(0xFFD97757), 1f to Color(0xFFBD5D3A),
                    start = Offset(186f, 214f), end = Offset(330f, 350f),
                ),
            )
            addPath(
                addPathNodes("M256,23.3C194.44,23.3-3.82,382.73,26.41,443.43s429.34,60,459.24,0S317.62,23.3,256,23.3ZM406.51,390.76c-19.59,39.33-281.08,39.77-300.89,0S215.71,115.48,256.06,115.48,426.1,351.42,406.51,390.76Z"),
                fill = SolidColor(Color(0xFFD4D5D9)),
            )
        }
    }.build()
}
