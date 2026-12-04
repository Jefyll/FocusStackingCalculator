package focusstack.engine

/** Ouvertures nominales par tiers de diaphragme (f/1 à f/45). */
val STANDARD_APERTURES: List<Double> = listOf(
    1.0, 1.1, 1.2, 1.4, 1.6, 1.8, 2.0, 2.2, 2.5, 2.8, 3.2, 3.5, 4.0, 4.5, 5.0, 5.6, 6.3, 7.1,
    8.0, 9.0, 10.0, 11.0, 13.0, 14.0, 16.0, 18.0, 20.0, 22.0, 25.0, 29.0, 32.0, 36.0, 40.0, 45.0,
)

/** Ouvertures réellement disponibles sur l'objectif : valeurs standard dans sa plage, plus ses ouvertures maximale et minimale. */
fun standardAperturesFor(lens: LensProfile): List<Double> =
    (STANDARD_APERTURES.filter { it >= lens.maxAperture - 1e-9 && it <= lens.minAperture + 1e-9 } +
        lens.maxAperture + lens.minAperture).distinct().sorted()

/** Variante à comparer : seuls l'ouverture et le chevauchement changent. */
data class Variant(val label: String, val aperture: Double, val overlap: Double)

data class ComparisonEntry(val label: String, val result: StackResult)

data class Candidate(val aperture: Double, val overlap: Double, val result: StackResult)

object Planner {

    /** Compare plusieurs configurations en ne faisant varier que l'ouverture et le chevauchement. */
    fun compare(base: StackInput, variants: List<Variant>): List<ComparisonEntry> =
        variants.map { v ->
            ComparisonEntry(v.label, StackCalculator.compute(base.copy(aperture = v.aperture, overlap = v.overlap)))
        }

    /**
     * Calculateur inverse : configurations (ouverture × chevauchement) donnant au plus [maxShots] prises.
     * Tri : meilleure résolution conservée d'abord, puis chevauchement le plus élevé (plus sûr), puis moins de prises.
     */
    fun findConfigurations(
        base: StackInput,
        maxShots: Int,
        overlaps: List<Double> = listOf(0.10, 0.20, 0.30, 0.40, 0.50),
        apertures: List<Double> = standardAperturesFor(base.lens),
    ): List<Candidate> {
        require(maxShots >= 1) { "Nombre maximal de prises invalide" }
        return apertures.flatMap { n -> overlaps.map { o -> n to o } }
            .map { (n, o) -> Candidate(n, o, StackCalculator.compute(base.copy(aperture = n, overlap = o))) }
            .filter { it.result.status == StackStatus.OK && it.result.numberOfShots <= maxShots }
            .sortedWith(
                compareByDescending<Candidate> { it.result.retainedResolutionPct }
                    .thenByDescending { it.overlap }
                    .thenBy { it.result.numberOfShots },
            )
    }
}
