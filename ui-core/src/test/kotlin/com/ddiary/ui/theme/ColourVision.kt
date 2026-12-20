package com.ddiary.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/** Colour-vision types of the design-system validation record (design system 2.4). */
internal enum class ColourVision(val matrix: List<List<Double>>?) {
    NORMAL(null),
    PROTANOPIA(
        listOf(
            listOf(0.152286, 1.052583, -0.204868),
            listOf(0.114503, 0.786281, 0.099216),
            listOf(-0.003882, -0.048116, 1.051998),
        ),
    ),
    DEUTERANOPIA(
        listOf(
            listOf(0.367322, 0.860646, -0.227968),
            listOf(0.280085, 0.672501, 0.047413),
            listOf(-0.011820, 0.042940, 0.968881),
        ),
    ),
    TRITANOPIA(
        listOf(
            listOf(1.255528, -0.076749, -0.178779),
            listOf(-0.078411, 0.930809, 0.147602),
            listOf(0.004733, 0.691367, 0.303900),
        ),
    ),
}

private const val SRGB_KNEE = 0.04045
private const val SRGB_DIVISOR = 12.92
private const val SRGB_OFFSET = 0.055
private const val SRGB_SCALE = 1.055
private const val SRGB_GAMMA = 2.4
private const val OKLAB_SCALE = 100.0

/** OKLab distance x100 between two colours as seen with [vision] (the dataviz validator's measure). */
internal fun oklabDistance(a: Color, b: Color, vision: ColourVision): Double {
    val first = oklab(simulate(a, vision))
    val second = oklab(simulate(b, vision))
    return OKLAB_SCALE * sqrt(first.indices.sumOf { (first[it] - second[it]).pow(2) })
}

private fun simulate(color: Color, vision: ColourVision): List<Double> {
    val linear = listOf(color.red, color.green, color.blue).map { channel ->
        val c = channel.toDouble()
        if (c <= SRGB_KNEE) c / SRGB_DIVISOR else ((c + SRGB_OFFSET) / SRGB_SCALE).pow(SRGB_GAMMA)
    }
    val matrix = vision.matrix ?: return linear
    return matrix.map { row -> (row[0] * linear[0] + row[1] * linear[1] + row[2] * linear[2]).coerceIn(0.0, 1.0) }
}

private fun oklab(rgb: List<Double>): List<Double> {
    val (r, g, b) = rgb
    val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
    val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
    val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
    return listOf(
        0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
        1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
        0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s,
    )
}
