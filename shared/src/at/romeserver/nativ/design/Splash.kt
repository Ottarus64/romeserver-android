package at.romeserver.nativ.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/*
 * Startbild wie in der bisherigen App („Präzise“, Handy-Fassung): erst baut sich der helle Ring auf (wächst leicht,
 * blendet auf), dann steigt das Dreieck hinein, zuletzt hebt sich der Schriftzug aus einer Kante; dahinter ein warmer
 * Schein. Dauert das Laden länger, atmet nur das Dreieck ganz ruhig. Abgang: das Zeichen gleitet an seinen Platz oben links
 * im Kopf der Startseite, die Seite entsteht darunter. Ohne Ziel (Anmeldung): leicht nach vorn und durchsichtig.
 * Antippen überspringt. Farbe immer Terrakotta (wie bisher).
 *
 * Android selbst zeigt vorher nur den ruhigen Grund (ohne Zeichen) – derselbe Ton, der Übergang ist unsichtbar.
 */

private object Logo {
    // Formen des Zeichens (Ring, Dreieck) – Ansicht 10 … 502
    val outer: Path = PathParser().parsePathString(
        "M256,23.3C194.44,23.3-3.82,382.73,26.41,443.43s429.34,60,459.24,0S317.62,23.3,256,23.3ZM406.51,390.76c-19.59,39.33-281.08,39.77-300.89,0S215.71,115.48,256.06,115.48,426.1,351.42,406.51,390.76Z",
    ).toPath().apply { fillType = PathFillType.EvenOdd }
    val inner: Path = PathParser().parsePathString(
        "M256,201.62c-20.44,0-86.23,119.29-76.2,139.43s142.48,19.92,152.4,0S276.47,201.63,256,201.62Z",
    ).toPath()

    // Schriftzug „Romeserver“ aus Quicksand (SemiBold, SIL OFL) als Umriss – dieselbe runde Schrift wie der alte Schriftzug
    const val WORD_X = 81f
    const val WORD_Y = -700f
    const val WORD_W = 5728f
    const val WORD_H = 710f
    val word: Path = PathParser().parsePathString("M141 0Q117 0 99.0 -14.5Q81 -29 81 -51V-649Q81 -671 96.0 -685.5Q111 -700 132 -700H414Q468 -700 513.0 -673.5Q558 -647 585.5 -600.5Q613 -554 613 -494Q613 -454 597.0 -417.5Q581 -381 554 -353Q533 -331 508 -318Q523 -310 536 -299Q559 -278 572.5 -250.5Q586 -223 587 -188Q590 -157 592.5 -136.5Q595 -116 600.0 -103.0Q605 -90 618 -83Q636 -73 640.5 -53.0Q645 -33 632 -17Q623 -5 609.5 -1.5Q596 2 582.0 -0.5Q568 -3 558 -8Q542 -18 525.5 -36.5Q509 -55 499.0 -88.0Q489 -121 489 -175Q489 -200 481.0 -218.0Q473 -236 459.0 -247.5Q445 -259 426.0 -264.5Q407 -270 384 -270H186V-51Q186 -29 174.0 -14.5Q162 0 141 0ZM186 -357H412Q435 -358 456.5 -375.5Q478 -393 491.5 -423.0Q505 -453 505 -491Q505 -539 476.5 -571.5Q448 -604 409 -604H186ZM1255 -263Q1255 -183 1220.0 -121.5Q1185 -60 1125.0 -25.0Q1065 10 990 10Q915 10 855.0 -25.0Q795 -60 759.5 -121.5Q724 -183 724 -263Q724 -344 759.5 -405.5Q795 -467 855.0 -502.5Q915 -538 990 -538Q1065 -538 1125.0 -502.5Q1185 -467 1220.0 -405.5Q1255 -344 1255 -263ZM1155 -263Q1155 -318 1133.0 -358.5Q1111 -399 1073.5 -422.5Q1036 -446 990 -446Q944 -446 906.0 -422.5Q868 -399 846.0 -358.5Q824 -318 824 -263Q824 -210 846.0 -169.0Q868 -128 906.0 -105.0Q944 -82 990 -82Q1036 -82 1073.5 -105.0Q1111 -128 1133.0 -169.0Q1155 -210 1155 -263ZM1632 -535Q1706 -535 1746 -499Q1777 -470 1792 -425Q1805 -449 1830 -474Q1856 -500 1893.0 -517.5Q1930 -535 1972 -535Q2041 -535 2079.0 -505.5Q2117 -476 2132.0 -426.5Q2147 -377 2147 -316V-51Q2147 -29 2133.0 -14.5Q2119 0 2097 0Q2076 0 2061.5 -14.5Q2047 -29 2047 -51V-315Q2047 -350 2037.5 -379.0Q2028 -408 2004.5 -425.5Q1981 -443 1940 -443Q1901 -443 1870.5 -425.5Q1840 -408 1823.0 -379.0Q1806 -350 1806 -315V-51Q1806 -29 1792.0 -14.5Q1778 0 1756.0 0.0Q1734 0 1720.0 -14.5Q1706 -29 1706 -51V-316Q1706 -351 1696.5 -380.0Q1687 -409 1664.0 -426.0Q1641 -443 1600 -443Q1561 -443 1531.0 -426.0Q1501 -409 1484.5 -380.0Q1468 -351 1468 -316V-51Q1468 -29 1453.5 -14.5Q1439 0 1418 0Q1396 0 1382.0 -14.5Q1368 -29 1368 -51V-475Q1368 -497 1382.0 -511.5Q1396 -526 1418 -526Q1439 -526 1453.5 -511.5Q1468 -497 1468 -475V-444Q1470 -447 1472 -450Q1488 -473 1512.5 -492.0Q1537 -511 1567.0 -523.0Q1597 -535 1632 -535ZM2532 10Q2449 10 2388.0 -24.5Q2327 -59 2293.5 -119.5Q2260 -180 2260 -258Q2260 -346 2295.5 -408.5Q2331 -471 2388.0 -504.5Q2445 -538 2509 -538Q2558 -538 2602.0 -518.5Q2646 -499 2680.5 -464.5Q2715 -430 2735.0 -383.5Q2755 -337 2756 -282Q2755 -262 2740.0 -249.0Q2725 -236 2705 -236H2358Q2362 -198 2379 -168Q2402 -127 2441.0 -104.5Q2480 -82 2527 -82Q2564 -82 2588.0 -89.5Q2612 -97 2628.0 -108.0Q2644 -119 2656 -129Q2671 -138 2686 -138Q2704 -138 2716.0 -125.5Q2728 -113 2728 -96Q2728 -74 2706 -56Q2679 -30 2631.5 -10.0Q2584 10 2532 10ZM2361 -321H2649V-328Q2647 -363 2626.0 -389.5Q2605 -416 2574.0 -430.5Q2543 -445 2509 -445Q2479 -445 2451.5 -435.5Q2424 -426 2402.5 -405.0Q2381 -384 2369 -350Q2364 -336 2361 -321ZM2838 -82Q2829 -96 2830.0 -114.5Q2831 -133 2851 -146Q2865 -155 2880.5 -153.5Q2896 -152 2910 -138Q2938 -107 2972.5 -89.0Q3007 -71 3056 -71Q3076 -72 3097.0 -77.5Q3118 -83 3133.0 -97.5Q3148 -112 3148 -140Q3148 -165 3132.0 -180.0Q3116 -195 3090.0 -204.5Q3064 -214 3034 -222Q3002 -231 2969.5 -242.0Q2937 -253 2911.0 -270.5Q2885 -288 2868.5 -316.0Q2852 -344 2852 -385Q2852 -432 2878.5 -466.0Q2905 -500 2947.5 -519.0Q2990 -538 3040 -538Q3069 -538 3101.0 -530.5Q3133 -523 3163.0 -507.0Q3193 -491 3215 -465Q3225 -452 3226.5 -434.0Q3228 -416 3210 -402Q3198 -392 3181.0 -393.0Q3164 -394 3153 -404Q3134 -428 3104.0 -441.5Q3074 -455 3036 -455Q3017 -455 2996.5 -449.5Q2976 -444 2962.0 -430.0Q2948 -416 2948 -389Q2948 -364 2964.5 -349.0Q2981 -334 3008.0 -324.0Q3035 -314 3067 -306Q3098 -298 3128.5 -287.0Q3159 -276 3183.5 -258.5Q3208 -241 3223.5 -213.5Q3239 -186 3239 -144Q3239 -95 3210.5 -60.5Q3182 -26 3138.5 -8.0Q3095 10 3047 10Q2990 10 2933.5 -10.5Q2877 -31 2838 -82ZM3592 10Q3509 10 3448.0 -24.5Q3387 -59 3353.5 -119.5Q3320 -180 3320 -258Q3320 -346 3355.5 -408.5Q3391 -471 3448.0 -504.5Q3505 -538 3569 -538Q3618 -538 3662.0 -518.5Q3706 -499 3740.5 -464.5Q3775 -430 3795.0 -383.5Q3815 -337 3816 -282Q3815 -262 3800.0 -249.0Q3785 -236 3765 -236H3418Q3422 -198 3439 -168Q3462 -127 3501.0 -104.5Q3540 -82 3587 -82Q3624 -82 3648.0 -89.5Q3672 -97 3688.0 -108.0Q3704 -119 3716 -129Q3731 -138 3746 -138Q3764 -138 3776.0 -125.5Q3788 -113 3788 -96Q3788 -74 3766 -56Q3739 -30 3691.5 -10.0Q3644 10 3592 10ZM3421 -321H3709V-328Q3707 -363 3686.0 -389.5Q3665 -416 3634.0 -430.5Q3603 -445 3569 -445Q3539 -445 3511.5 -435.5Q3484 -426 3462.5 -405.0Q3441 -384 3429 -350Q3424 -336 3421 -321ZM3979 0Q3957 0 3943.0 -14.5Q3929 -29 3929 -51V-475Q3929 -497 3943.0 -511.5Q3957 -526 3979 -526Q4000 -526 4014.5 -511.5Q4029 -497 4029 -475V-433Q4035 -446 4044 -458Q4060 -482 4083.0 -500.0Q4106 -518 4134.5 -528.0Q4163 -538 4194 -538Q4220 -538 4239.0 -524.0Q4258 -510 4258 -489Q4258 -462 4244.0 -449.5Q4230 -437 4213 -437Q4198 -437 4184.0 -443.5Q4170 -450 4151 -450Q4130 -450 4108.0 -439.0Q4086 -428 4068.0 -406.5Q4050 -385 4039.5 -356.0Q4029 -327 4029 -291V-51Q4029 -29 4014.5 -14.5Q4000 0 3979 0ZM4359 -531Q4374 -531 4387.5 -523.0Q4401 -515 4407 -499L4556 -154L4704 -498Q4718 -531 4749 -530Q4769 -530 4782.5 -517.5Q4796 -505 4796 -485Q4796 -479 4794.0 -472.5Q4792 -466 4789 -460L4599 -32Q4586 -2 4556 0Q4541 2 4526.5 -6.5Q4512 -15 4504 -32L4315 -460Q4313 -464 4311.0 -470.5Q4309 -477 4309 -486Q4309 -501 4322.5 -516.0Q4336 -531 4359 -531ZM5143 10Q5060 10 4999.0 -24.5Q4938 -59 4904.5 -119.5Q4871 -180 4871 -258Q4871 -346 4906.5 -408.5Q4942 -471 4999.0 -504.5Q5056 -538 5120 -538Q5169 -538 5213.0 -518.5Q5257 -499 5291.5 -464.5Q5326 -430 5346.0 -383.5Q5366 -337 5367 -282Q5366 -262 5351.0 -249.0Q5336 -236 5316 -236H4969Q4973 -198 4990 -168Q5013 -127 5052.0 -104.5Q5091 -82 5138 -82Q5175 -82 5199.0 -89.5Q5223 -97 5239.0 -108.0Q5255 -119 5267 -129Q5282 -138 5297 -138Q5315 -138 5327.0 -125.5Q5339 -113 5339 -96Q5339 -74 5317 -56Q5290 -30 5242.5 -10.0Q5195 10 5143 10ZM4972 -321H5260V-328Q5258 -363 5237.0 -389.5Q5216 -416 5185.0 -430.5Q5154 -445 5120 -445Q5090 -445 5062.5 -435.5Q5035 -426 5013.5 -405.0Q4992 -384 4980 -350Q4975 -336 4972 -321ZM5530 0Q5508 0 5494.0 -14.5Q5480 -29 5480 -51V-475Q5480 -497 5494.0 -511.5Q5508 -526 5530 -526Q5551 -526 5565.5 -511.5Q5580 -497 5580 -475V-433Q5586 -446 5595 -458Q5611 -482 5634.0 -500.0Q5657 -518 5685.5 -528.0Q5714 -538 5745 -538Q5771 -538 5790.0 -524.0Q5809 -510 5809 -489Q5809 -462 5795.0 -449.5Q5781 -437 5764 -437Q5749 -437 5735.0 -443.5Q5721 -450 5702 -450Q5681 -450 5659.0 -439.0Q5637 -428 5619.0 -406.5Q5601 -385 5590.5 -356.0Q5580 -327 5580 -291V-51Q5580 -29 5565.5 -14.5Q5551 0 5530 0Z").toPath()

    const val VIEW = 492f
}

private val ease = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val flyEase = CubicBezierEasing(0.65f, 0f, 0.25f, 1f)

/** Ein Bild des Startbilds (zustandslos, auch für die Fotos in ScreensTest) */
@Composable
fun SplashFrame(
    ring: Float, tri: Float, word: Float, glow: Float, pulse: Float = 1f,
    markOffset: Offset = Offset.Zero, markScale: Float = 1f, markAlpha: Float = 1f, restAlpha: Float = 1f, bgAlpha: Float = 1f,
    modifier: Modifier = Modifier,
) {
    // fester Ton wie das Startbild von Android (@color/rs_bg) – der Übergang davon ist unsichtbar, auch bei „Schwarz“
    val bg = Color(0xFF15171B)
    val d = LocalDensity.current
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = bgAlpha }.background(bg))
        Canvas(Modifier.fillMaxSize()) {
            val mark = with(d) { 120.dp.toPx() }
            val cx = size.width / 2
            val cy = size.height / 2 - with(d) { 30.dp.toPx() }
            // warmer Schein
            if (glow > 0f && restAlpha > 0f) {
                val r = with(d) { 180.dp.toPx() } * (0.8f + 0.2f * glow)
                drawCircle(
                    Brush.radialGradient(
                        0f to Color(0xFFEE7A4F).copy(alpha = 0.24f), 0.46f to Color(0xFFEE7A4F).copy(alpha = 0.09f), 1f to Color.Transparent,
                        center = Offset(cx, cy), radius = r,
                    ),
                    radius = r, center = Offset(cx, cy), alpha = glow * restAlpha,
                )
            }
            // Zeichen (fliegt beim Abgang)
            withTransform({
                translate(markOffset.x, markOffset.y)
                scale(markScale, markScale, Offset(cx, cy))
            }) {
                translate(cx - mark / 2, cy - mark / 2) {
                    val k = mark / Logo.VIEW
                    drawMark(k, ring * markAlpha, tri * markAlpha, pulse)
                }
            }
            // Schriftzug: hebt sich aus seiner Unterkante
            // (vor der Animation gar nicht zeichnen: vorher lugte die Oberkante der Buchstaben schon unter der Kante hervor)
            if (restAlpha > 0f && word > 0f) {
                val ww = with(d) { 168.dp.toPx() }
                val wh = ww * Logo.WORD_H / Logo.WORD_W
                val top = cy + mark / 2 + with(d) { 26.dp.toPx() }
                val left = cx - ww / 2
                clipRect(left - 4f, top - 4f, left + ww + 4f, top + wh + 6f) {
                    // ganz unter die Kante (Höhe + Rand des Ausschnitts), dabei weich einblenden
                    translate(left, top + (1f - word) * (wh + 14f)) {
                        val k = ww / Logo.WORD_W
                        scale(k, k, Offset.Zero) {
                            translate(-Logo.WORD_X, -Logo.WORD_Y) {
                                drawPath(
                                    Logo.word,
                                    Brush.verticalGradient(listOf(Color.White, Color(0xFFDCDDE2)), startY = Logo.WORD_Y, endY = Logo.WORD_Y + Logo.WORD_H),
                                    alpha = restAlpha * (word * 2.5f).coerceAtMost(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawMark(k: Float, ring: Float, tri: Float, pulse: Float) {
    // Ring: wächst von 90 % auf 100 % und blendet auf; Verlauf weiß → hellgrau
    if (ring > 0f) {
        val s = 0.9f + 0.1f * ring
        withTransform({
            scale(s, s, Offset(Logo.VIEW / 2 * k, Logo.VIEW / 2 * k))
            scale(k, k, Offset.Zero)
            translate(-10f, -10f)
        }) {
            drawPath(Logo.outer, Brush.verticalGradient(0f to Color.White, 0.6f to Color(0xFFE4E5E9), 1f to Color(0xFFBFC1C8), startY = 23f, endY = 490f), alpha = ring)
        }
    }
    // Dreieck: steigt 16 dp hinein, atmet danach ganz leicht
    if (tri > 0f) {
        val dy = (1f - tri) * 16f / 120f * Logo.VIEW
        withTransform({
            scale(pulse, pulse, Offset(256f * k - 10f * k, 300f * k - 10f * k))
            scale(k, k, Offset.Zero)
            translate(-10f, -10f + dy)
        }) {
            drawPath(
                Logo.inner,
                Brush.linearGradient(0f to Color(0xFFFFB38E), 0.5f to Color(0xFFEE7A4F), 1f to Color(0xFFC4482A), start = Offset(200f, 205f), end = Offset(320f, 350f)),
                alpha = tri,
            )
        }
    }
}

/**
 * Startbild mit Ablauf. ready: Startseite steht (bzw. Anmeldung). flyTo: Mitte des Logos im Kopf der Startseite
 * (null = kein Ziel). onLeave: Abgang beginnt (die Seite darunter kommt näher). onDone: weg.
 */
@Composable
fun Splash(ready: Boolean, flyTo: Offset?, onLeave: () -> Unit, onDone: () -> Unit) {
    val ring = remember { Animatable(0f) }
    val tri = remember { Animatable(0f) }
    val word = remember { Animatable(0f) }
    val glow = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    val rest = remember { Animatable(1f) }
    val bg = remember { Animatable(1f) }
    val mark = remember { Animatable(1f) }
    val out = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val breathe = rememberInfiniteTransition(label = "atmen")
    val pulse by breathe.animateFloat(1f, 1.05f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "p")
    val skip = remember { androidx.compose.runtime.mutableStateOf(false) }

    LaunchedEffect(Unit) {
        launch { delay(40); ring.animateTo(1f, tween(500, easing = ease)) }
        launch { delay(200); glow.animateTo(1f, tween(800, easing = ease)) }
        launch { delay(220); tri.animateTo(1f, tween(450, easing = ease)) }
        launch { delay(380); word.animateTo(1f, tween(480, easing = ease)) }
    }
    LaunchedEffect(ready, skip.value) {
        if (!ready && !skip.value) return@LaunchedEffect
        // mindestens so lange, dass man das Zeichen sieht (sonst blitzt es nur) – wer tippt, wartet nicht
        if (!skip.value) withTimeoutOrNull(900) { while (word.value < 0.98f) delay(16) }
        onLeave()
        if (flyTo != null) {
            scope.launch { rest.animateTo(0f, tween(200)) }
            scope.launch { delay(120); bg.animateTo(0f, tween(400, easing = RsMotion.standard)) }
            fly.animateTo(1f, tween(560, easing = flyEase))
            mark.animateTo(0f, tween(120))
        } else {
            // alles gleichzeitig weg: Grund, Zeichen, Schriftzug und Schein mit derselben Kurve (vorher blieb das Zeichen länger stehen)
            scope.launch { bg.animateTo(0f, tween(380, easing = RsMotion.standard)) }
            out.animateTo(1f, tween(380, easing = RsMotion.standard))
        }
        onDone()
    }
    BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { skip.value = true }) {
        val d = LocalDensity.current
        val w = with(d) { maxWidth.toPx() }
        val h = with(d) { maxHeight.toPx() }
        val from = Offset(w / 2, h / 2 - with(d) { 30.dp.toPx() })
        // Zielgröße: das Zeichen im Kopf ist 22 dp breit (Form ≈ 98 % davon), hier 120 dp (Form ≈ 93 %)
        val target = 21.5f / 112f
        val f = fly.value
        val o = flyTo?.let { (it - from) * f } ?: Offset.Zero
        val sc = if (flyTo != null) 1f + (target - 1f) * f else 1f + 0.12f * out.value
        SplashFrame(
            ring.value, tri.value, word.value, glow.value,
            pulse = if (fly.value > 0f || out.value > 0f) 1f else pulse,
            markOffset = o, markScale = sc, markAlpha = mark.value * (1f - out.value), restAlpha = rest.value * (1f - out.value), bgAlpha = bg.value,
        )
    }
}

/** Mitte des Logos im Kopf der Startseite: 14 dp Rand + halber Kreis (21 dp), Kopf 16 dp unter der Statusleiste */
@Composable
fun headerLogoCenter(): Offset {
    val d = LocalDensity.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return with(d) { Offset((14.dp + 21.dp).toPx(), (top + 16.dp + 21.dp).toPx()) }
}
