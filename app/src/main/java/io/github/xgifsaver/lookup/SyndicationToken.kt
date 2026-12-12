package io.github.xgifsaver.lookup

import kotlin.math.PI
import kotlin.math.floor

/** Port of the embed loader's `((id / 1e15) * Math.PI).toString(36).replace(/(0+|\.)/g, '')`. */
object SyndicationToken {
    fun of(postId: String): String =
        jsToString36(postId.toDouble() / 1e15 * PI).replace(Regex("(0+|\\.)"), "")

    private const val DIGITS = "0123456789abcdefghijklmnopqrstuvwxyz"

    /** V8's DoubleToRadixCString for radix 36 and positive finite values. */
    internal fun jsToString36(value: Double): String {
        val radix = 36
        var integer = floor(value)
        var fraction = value - integer
        var delta = maxOf(0.5 * (Math.nextUp(value) - value), Math.nextUp(0.0))
        val frac = StringBuilder()
        if (fraction >= delta) {
            do {
                fraction *= radix
                delta *= radix
                val digit = fraction.toInt()
                frac.append(DIGITS[digit])
                fraction -= digit
                if (fraction > 0.5 || (fraction == 0.5 && (digit and 1) == 1)) {
                    if (fraction + delta > 1) {
                        while (true) {
                            if (frac.isEmpty()) {
                                integer += 1
                                break
                            }
                            val d = DIGITS.indexOf(frac.last())
                            frac.setLength(frac.length - 1)
                            if (d + 1 < radix) {
                                frac.append(DIGITS[d + 1])
                                break
                            }
                        }
                        break
                    }
                }
            } while (fraction >= delta)
        }
        val int = StringBuilder()
        do {
            val remainder = integer % radix
            int.append(DIGITS[remainder.toInt()])
            integer = (integer - remainder) / radix
        } while (integer > 0)
        int.reverse()
        return if (frac.isEmpty()) int.toString() else "$int.$frac"
    }
}
