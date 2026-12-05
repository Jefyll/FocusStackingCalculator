package focusstack.app

const val OTHER_BRAND = "Autres"

/** Marques proposées en saisie rapide, en plus de celles déjà présentes dans la bibliothèque. */
val COMMON_BRANDS = listOf(
    "Canon", "Nikon", "Sony", "Fujifilm", "Panasonic", "OM System", "Olympus", "Leica",
    "Pentax", "Sigma", "Tamron", "Laowa", "Zeiss", "Samyang", "Tokina",
)

fun brandLabel(brand: String): String = brand.trim().ifEmpty { OTHER_BRAND }

/** Regroupe par marque (ordre alphabétique, « Autres » en dernier) en conservant l'ordre des éléments dans chaque groupe. */
fun <T> groupByBrand(items: List<T>, brand: (T) -> String): List<Pair<String, List<T>>> =
    items.groupBy { brandLabel(brand(it)) }
        .toList()
        .sortedWith(compareBy<Pair<String, List<T>>>({ it.first == OTHER_BRAND }, { it.first.lowercase() }))

fun suggestBrands(existing: List<String>): List<String> =
    (existing.map { it.trim() }.filter { it.isNotEmpty() } + COMMON_BRANDS).distinctBy { it.lowercase() }
