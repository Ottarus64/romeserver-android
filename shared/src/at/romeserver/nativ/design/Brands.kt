package at.romeserver.nativ.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

/**
 * Die echten Zeichen der Dienste (Formen und Farben aus ihren eigenen Vorlagen), als Vektor: bleiben auf jedem Bildschirm
 * scharf und sind sofort da. Unbekannte Dienste: null.
 */
object Brands {
    fun of(name: String): ImageVector? = when (name) { "IMDb" -> imdb; "TMDB" -> tmdb; "Seerr" -> seerr; else -> null }

    private fun ImageVector.Builder.fill(d: String, b: Brush, odd: Boolean = false, alpha: Float = 1f) =
        addPath(addPathNodes(d), fill = b, fillAlpha = alpha, pathFillType = if (odd) PathFillType.EvenOdd else PathFillType.NonZero)

    private val imdb by lazy {
        ImageVector.Builder("IMDb", 27.dp, 14.dp, 21.6f, 11.2f).apply {
            fill("M1.6 0H20A1.6 1.6 0 0 1 21.6 1.6V9.6A1.6 1.6 0 0 1 20 11.2H1.6A1.6 1.6 0 0 1 0 9.6V1.6A1.6 1.6 0 0 1 1.6 0z", SolidColor(Color(0xFFF5C518)))
            group(translationX = -1.23f, translationY = -6.34f) { fill(IMDB, SolidColor(Color.Black)) }
        }.build()
    }

    private val tmdb by lazy {
        ImageVector.Builder("TMDB", 25.dp, 18.dp, 512f, 369.1f).apply {
            group(translationY = -71.4f) { fill(TMDB, Brush.linearGradient(0f to Color(0xFF90CEA1), 0.56f to Color(0xFF3CBEC9), 1f to Color(0xFF00B3E5), start = Offset(0f, 0f), end = Offset(512f, 0f))) }
        }.build()
    }

    private val seerr by lazy {
        ImageVector.Builder("Seerr", 18.dp, 18.dp, 96f, 96f).apply {
            fill(SEERR_1, Brush.linearGradient(listOf(Color(0xFFC395FC), Color(0xFF4F65F5)), Offset(48f, 0f), Offset(117.5f, 69.5f)), odd = true)
            fill(SEERR_2, SolidColor(Color(0xFF131928)), odd = true, alpha = 0.2f)
            fill(SEERR_3, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.4f), Color.White.copy(alpha = 0f)), Offset(28f, 8f), Offset(28f, 48f)), odd = true)
        }.build()
    }

    private const val IMDB = "M4.7954 8.2603v7.3636H2.8899V8.2603h1.9055zm6.5367 0v7.3636H9.6707v-4.9704l-.6711 4.9704H7.813l-.6986-4.8618-.0066 4.8618h-1.668V8.2603h2.468c.0748.4476.1492.9694.2307 1.5734l.2712 1.8713.4407-3.4447h2.4817zm2.9772 1.3289c.0742.0404.122.108.1417.2034.0279.0953.0345.3118.0345.6442v2.8548c0 .4881-.0345.7867-.0955.8954-.0609.1152-.2304.1695-.5018.1695V9.5211c.204 0 .3457.0205.4211.0681zm-.0211 6.0347c.4543 0 .8006-.0265 1.0245-.0742.2304-.0477.4204-.1357.5694-.2648.1556-.1218.2642-.298.3251-.5219.0611-.2238.1021-.6648.1021-1.3224v-2.5832c0-.6986-.0271-1.1668-.0742-1.4039-.041-.237-.1431-.4543-.3126-.6437-.1695-.1973-.4198-.3324-.7456-.421-.3191-.0808-.8542-.1285-1.7694-.1285h-1.4244v7.3636h2.3051zm5.14-1.7827c0 .3523-.0199.5762-.0544.6708-.033.0947-.1894.1424-.3046.1424-.1086 0-.19-.0477-.2238-.1351-.041-.0887-.0609-.2986-.0609-.6238v-1.9469c0-.3324.0199-.5423.0543-.6237.0338-.0808.1086-.122.2171-.122.1153 0 .2709.0412.3114.1425.041.0947.0609.2986.0609.6032v1.8926zm-2.4747-5.5809v7.3636h1.7157l.1152-.4675c.1556.1894.3251.3324.5152.4271.1828.0881.4608.1357.678.1357.3047 0 .5629-.0748.7802-.237.2165-.1562.3589-.3462.4198-.5628.0543-.2173.0887-.543.0887-.9841v-2.0675c0-.4409-.0139-.7324-.0344-.8681-.0199-.1357-.0742-.2781-.1695-.4204-.1021-.1425-.2437-.251-.4272-.3325-.1834-.0742-.3999-.1152-.6576-.1152-.2172 0-.4952.0477-.6846.1285-.1835.0887-.353.2238-.5086.4007V8.2603h-1.8309z"
    private const val TMDB = "M141.2 256c0-27 21.8-48.9 48.8-49h.1-.3c27 0 48.9 21.9 48.9 48.9v.1c0 27-21.9 48.9-48.9 48.9h.3c-27 0-48.9-21.9-48.9-48.9m228.7-86.7h91c27 0 48.9-21.9 48.9-48.9S488 71.5 461 71.4h-91.1c-27 0-48.9 21.9-48.9 48.9v.1c0 27.1 21.9 48.9 48.9 48.9M57.3 440.4h176.8c27 0 48.9-21.9 48.9-48.9s-21.8-48.9-48.8-49H57.3c-27 0-48.9 21.9-48.9 48.9v.1c.1 27 21.9 48.9 48.9 48.9m232.2-135.5h17.3l40.4-97.8h-23.1l-24.6 64.2h-.3L275 207h-24.6zm89.7 0h21.6V207h-21.6zm61.4 0h69V285h-47.4v-19.9h42.5v-19.9h-42.5V227h44.9v-20h-66.4zM27.9 169.4h21.6V90.6h27.9V71.5H0v19.1h27.9zm80 0h21.6v-42.3h41.8v42.3h21.6V71.5h-21.6V108h-41.9V71.5H108v97.9zm114.1 0h69.2v-19.9h-47.7v-19.9H286v-19.9h-42.5V91.4h44.9V71.5H222zM3.5 305h21.4v-75.1h.3L50.1 305h16.3l25.7-75.1h.3V305H114v-98H81.5l-22.7 63.9h-.3L36 207H3.3zm310 135.5h35c7.1 0 14.1-1 20.9-3.2 6.4-2 12.3-5.2 17.6-9.3 5.1-4.1 9.2-9.3 12.1-15.2 3.2-6.5 4.8-13.7 4.8-21 .2-7.9-1.4-15.7-4.6-22.8-2.9-6-7.2-11.3-12.5-15.3-5.6-4-11.9-6.8-18.6-8.4-7.3-1.8-14.8-2.8-22.3-2.8h-32.4zm21.6-78h12.7c4.4 0 8.7.6 12.9 1.7 3.9 1.1 7.5 2.8 10.7 5.2 3.1 2.3 5.5 5.3 7.2 8.8 1.9 3.9 2.8 8.2 2.8 12.5.1 4.8-.8 9.6-2.8 14.1-1.7 3.6-4.2 6.8-7.4 9.2-3.3 2.4-7.1 4.1-11.1 5.1-4.5 1-9.2 1.6-13.8 1.5H335zm100 78h40.1c4.4 0 8.8-.5 13.1-1.4 4.2-.8 8.2-2.4 11.8-4.6 3.5-2.1 6.4-4.9 8.6-8.3 2.3-3.9 3.5-8.4 3.3-12.9 0-3-.5-6-1.5-8.9-1-2.7-2.4-5.1-4.3-7.2s-4.2-3.8-6.8-5.1c-2.8-1.4-5.7-2.3-8.8-2.8v-.3c4.8-1.4 9-4.1 12.3-7.8 3.2-3.9 4.8-8.8 4.6-13.8.2-4.5-.9-9-3.2-12.9-2.1-3.2-4.9-5.8-8.3-7.6-3.6-1.8-7.5-3.1-11.5-3.6-4.2-.6-8.5-.9-12.8-.9h-36.5v98.1zm21.6-79.7h14.7c1.7 0 3.4.2 5.1.5 1.6.3 3.2.8 4.7 1.6 1.4.7 2.6 1.8 3.4 3.1.9 1.5 1.4 3.3 1.3 5 0 1.7-.4 3.4-1.2 5-.7 1.4-1.8 2.5-3.1 3.3-1.3.9-2.8 1.5-4.3 1.8-1.6.4-3.3.6-4.9.6h-15.9zm0 39.2H473c1.9 0 3.8.1 5.7.4s3.8.8 5.5 1.5 3.2 1.8 4.4 3.2c1.2 1.6 1.8 3.5 1.7 5.5.1 1.9-.4 3.7-1.3 5.4-.8 1.4-2 2.7-3.4 3.6s-3 1.6-4.6 1.9c-1.7.4-3.4.5-5.1.6h-19.4z"
    private const val SEERR_1 = "M48 96C74.5097 96 96 74.5097 96 48C96 21.4903 74.5097 0 48 0C21.4903 0 0 21.4903 0 48C0 74.5097 21.4903 96 48 96ZM80.0001 52C80.0001 67.464 67.4641 80 52.0001 80C36.5361 80 24.0001 67.464 24.0001 52C24.0001 49.1303 24.4318 46.3615 25.2338 43.7548C27.4288 48.6165 32.3194 52 38.0001 52C45.7321 52 52.0001 45.732 52.0001 38C52.0001 32.3192 48.6166 27.4287 43.755 25.2337C46.3616 24.4317 49.1304 24 52.0001 24C67.4641 24 80.0001 36.536 80.0001 52Z"
    private const val SEERR_2 = "M80.0002 52C80.0002 67.464 67.4642 80 52.0002 80C36.864 80 24.5329 67.9897 24.017 52.9791C24.0057 53.318 24 53.6583 24 54C24 70.5685 37.4315 84 54 84C70.5685 84 84 70.5685 84 54C84 37.4315 70.5685 24 54 24C53.6597 24 53.3207 24.0057 52.9831 24.0169C67.9919 24.5347 80.0002 36.865 80.0002 52Z"
    private const val SEERR_3 = "M48 12C28.1177 12 12 28.1177 12 48C12 50.2091 10.2091 52 8 52C5.79086 52 4 50.2091 4 48C4 23.6995 23.6995 4 48 4C50.2091 4 52 5.79086 52 8C52 10.2091 50.2091 12 48 12Z"
}

@Composable
fun BrandLogo(v: ImageVector, modifier: Modifier = Modifier) = Image(v, null, modifier.width(v.defaultWidth).height(v.defaultHeight))
