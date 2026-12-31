package ru.moypoezd.app.util

/**
 * Сравнение номеров поездов «в любом формате»:
 * «6001», «№ 6001», «006Ч», «6Ч», «102M» (латиница), «6001/6002».
 */
object TrainNumber {
    private val latinToCyr = mapOf(
        'A' to 'А', 'B' to 'В', 'C' to 'С', 'E' to 'Е', 'H' to 'Н', 'K' to 'К',
        'M' to 'М', 'O' to 'О', 'P' to 'Р', 'T' to 'Т', 'X' to 'Х', 'Y' to 'У',
    )

    fun normalize(s: String): String {
        val up = s.uppercase().replace("№", "").replace(Regex("[^0-9A-ZА-ЯЁ]"), "")
        val mapped = up.map { latinToCyr[it] ?: it }.joinToString("")
        val digits = mapped.takeWhile { it.isDigit() }.trimStart('0')
        val rest = mapped.dropWhile { it.isDigit() }
        return digits + rest
    }

    private fun digits(s: String): String = s.filter { it.isDigit() }.trimStart('0')

    private fun parts(s: String): List<String> =
        s.split('/', ',', ';', '\\').map { it.trim() }.filter { it.isNotEmpty() }

    fun matches(query: String, number: String): Boolean {
        if (query.isBlank()) return true
        val qs = parts(query)
        val ns = parts(number)
        for (q in qs) {
            val qd = digits(q)
            val qn = normalize(q)
            for (n in ns) {
                if (qn.isNotEmpty() && normalize(n) == qn) return true
                if (qd.isNotEmpty() && digits(n) == qd) return true
            }
        }
        return false
    }
}
