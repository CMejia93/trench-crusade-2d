package tc.engine.platform

private val SPEC = Regex("%([-+0]*)(\\d+)?(?:\\.(\\d+))?([dfsc%])")

/** [formatted] in plain Kotlin, equal to Java's for the patterns named there (FormatTest compares them). Not supported: anything else, left as it is. */
internal fun formatCommon(pattern: String, args: Array<out Any?>): String {
    var next = 0
    return SPEC.replace(pattern) { m ->
        val (flags, width, decimals, kind) = m.destructured
        if (kind == "%") return@replace "%"
        val arg = args[next++]
        var s = if (kind == "f") fixed((arg as Number).toDouble(), decimals.toIntOrNull() ?: 6) else arg.toString()
        if ('+' in flags && !s.startsWith("-")) s = "+$s"
        val w = width.toIntOrNull() ?: 0
        when {
            '-' in flags -> s.padEnd(w)
            '0' in flags && s.firstOrNull().let { it == '-' || it == '+' } -> s.take(1) + s.drop(1).padStart(w - 1, '0')
            else -> s.padStart(w, if ('0' in flags) '0' else ' ')
        }
    }
}

/** [x] with [decimals] decimals, the shortest digits that name it rounded half up, as Java's Formatter does. */
private fun fixed(x: Double, decimals: Int): String {
    if (x.isNaN()) return "NaN"
    if (x.isInfinite()) return if (x > 0) "Infinity" else "-Infinity"
    val text = x.toString().removePrefix("-")
    val mantissa = text.substringBefore('E').substringBefore('e')
    val exponent = text.substringAfter('E', text.substringAfter('e', "0")).toInt()
    val digits = mantissa.replace(".", "")
    var point = mantissa.substringBefore('.').length + exponent      // the decimal point stands before digits[point]
    var all = digits
    if (point < 0) { all = "0".repeat(-point) + all; point = 0 }
    if (all.length < point + decimals + 1) all = all.padEnd(point + decimals + 1, '0')
    val kept = all.substring(0, point + decimals).toCharArray()
    var up = all[point + decimals] >= '5'
    var i = kept.size - 1
    while (up && i >= 0) { if (kept[i] == '9') kept[i--] = '0' else { kept[i]++; up = false } }
    val n = (if (up) "1" else "") + kept.concatToString()
    val whole = n.dropLast(decimals).trimStart('0').ifEmpty { "0" }
    return (if (x < 0 || (x == 0.0 && 1 / x < 0)) "-" else "") + whole + (if (decimals > 0) "." + n.takeLast(decimals) else "")
}
