package focusstack.engine

import kotlin.math.ceil
import kotlin.math.max

/**
 * Séquence « produit / paysage » : la scène est décrite par des DISTANCES, mesurées depuis le plan du capteur
 * (repère ⦵ gravé sur le boîtier), et la mise au point se fait à la bague de l'objectif (ou par le bracketing
 * de mise au point du boîtier). Le grossissement n'a pas à être connu : il découle des distances.
 */
data class DistanceInput(
    val sensor: SensorProfile,
    val lens: LensProfile,
    val aperture: Double,
    /** Distance capteur → point le plus proche à rendre net (mm). */
    val nearMm: Double,
    /** Distance capteur → point le plus éloigné à rendre net (mm). [Double.POSITIVE_INFINITY] = jusqu'à l'infini. */
    val farMm: Double,
    val overlap: Double,
    val wavelengthNm: Double = 550.0,
    val blurBudgetFactor: Double = 1.0,
    val secondsPerShot: Double? = null,
    val criterion: SharpnessCriterion = SharpnessCriterion.PIXEL,
    val pixelCriterion: Double = Optics.DEFAULT_PIXEL_CRITERION,
) {
    init {
        require(aperture > 0) { "Ouverture invalide" }
        require(nearMm >= 4 * lens.focalLengthMm) {
            "Distance proche trop courte : au moins 4 × la focale (${(4 * lens.focalLengthMm / 1000)} m) ; en deçà, utilisez le mode macro."
        }
        require(farMm > nearMm) { "La distance la plus éloignée doit dépasser la plus proche" }
        require(overlap >= 0.0 && overlap <= StackInput.MAX_OVERLAP) { "Chevauchement hors de [0 ; ${StackInput.MAX_OVERLAP}]" }
        require(wavelengthNm > 0) { "Longueur d'onde invalide" }
        require(blurBudgetFactor > 0) { "Facteur de flou invalide" }
        require(pixelCriterion > 0) { "Critère en pixels invalide" }
        require(secondsPerShot == null || secondsPerShot >= 0) { "Temps par prise invalide" }
    }
}

/** Une prise : distance de mise au point et zone nette, toutes mesurées depuis le capteur (mm). */
data class DistanceShot(
    val index: Int,
    val focusDistanceMm: Double,
    val sharpNearMm: Double,
    /** [Double.POSITIVE_INFINITY] si la zone nette s'étend jusqu'à l'infini. */
    val sharpFarMm: Double,
)

data class DistanceResult(
    val input: DistanceInput,
    val status: StackStatus,
    val numberOfShots: Int,
    val shots: List<DistanceShot>,
    /** Distance hyperfocale (depuis le capteur, mm) avec le flou retenu. */
    val hyperfocalMm: Double,
    val blurBudgetMm: Double,
    val diffractionBlurMm: Double,
    val usableBlurMm: Double,
    val effectiveOverlap: Double,
    val recommendedMaxAperture: Double?,
    val retainedResolutionPct: Double,
    val estimatedSeconds: Double?,
    val warnings: List<String>,
) {
    val diffractionDominated: Boolean get() = diffractionBlurMm > blurBudgetMm
}

/**
 * Calcul en « dioptries » (x = 1/u, u = distance sujet → objectif). Pour une lentille mince réglée sur u,
 * un point à u' donne un flou b = A·v·|1/u' − 1/u| (A = f/N, v = tirage) ; la zone nette est donc
 * [x − δ ; x + δ] avec δ = c·N·(u − f)/(f²·u) ≈ 1/H. Elle a la même largeur pour toutes les distances :
 * les plans de mise au point sont régulièrement espacés en 1/distance (serrés devant, larges au loin).
 * Pour u → ∞ on retrouve l'hyperfocale H = f²/(N·c). En macro on retrouve exactement 2·N·c·(1+m)/m².
 */
object DistanceCalculator {

    private const val EPS = 1e-12

    fun compute(input: DistanceInput): DistanceResult {
        val sensor = input.sensor
        val lens = input.lens
        val f = lens.focalLengthMm
        val n = input.aperture
        val lambdaMm = input.wavelengthNm * 1e-6
        val warnings = mutableListOf<String>()

        val uNear = Optics.objectDistanceFromSensorDistance(input.nearMm, f)
        val uFar = if (input.farMm.isInfinite()) Double.POSITIVE_INFINITY else Optics.objectDistanceFromSensorDistance(input.farMm, f)
        val xNear = 1.0 / uNear
        val xFar = if (uFar.isInfinite()) 0.0 else 1.0 / uFar

        // Diffraction évaluée au plan le plus lointain (N_eff minimal) : choix prudent, le flou toléré y est le plus petit.
        val mFar = Optics.magnificationAtObjectDistance(uFar, f)
        val mNear = Optics.magnificationAtObjectDistance(uNear, f)
        val nEffFar = Optics.effectiveAperture(n, mFar, lens.pupilRatio)
        val budget = Optics.criterionBlurMm(sensor, input.criterion, input.pixelCriterion, input.blurBudgetFactor)
        val diffBlur = Optics.diffractionBlurMm(nEffFar, lambdaMm)
        val usableBlur = Optics.usableBlurMm(budget, diffBlur)

        // Demi-zone nette en dioptries, la plus petite (au plan le plus proche) pour garantir la couverture partout.
        val delta = usableBlur * n * (1.0 - f * xNear) / (f * f)
        val width = 2.0 * delta
        val span = xNear - xFar
        val hyperU = f * f / (n * usableBlur) + f

        val shotsCount: Int
        val step: Double
        if (span <= width + EPS) {
            shotsCount = 1
            step = 0.0
        } else {
            val requested = width * (1.0 - input.overlap)
            val raw = max(1.0, ceil((span - width) / requested - 1e-9)) + 1.0
            if (raw > StackCalculator.MAX_SHOTS) {
                return DistanceResult(
                    input, StackStatus.TOO_MANY_SHOTS, 0, emptyList(), Optics.sensorDistanceFromObjectDistance(hyperU, f),
                    budget, diffBlur, usableBlur, 0.0, null, 0.0, null,
                    warnings + "Plus de ${StackCalculator.MAX_SHOTS} prises nécessaires : paramètres irréalistes.",
                )
            }
            shotsCount = raw.toInt()
            step = (span - width) / (shotsCount - 1)
        }

        // Du plus proche au plus lointain (sens du bracketing de mise au point des boîtiers).
        val firstX = if (shotsCount == 1) (xNear + xFar) / 2.0 else xNear - delta
        val shots = (0 until shotsCount).map { i ->
            val x = firstX - i * step
            val nearX = x + delta
            val farX = x - delta
            DistanceShot(
                index = i + 1,
                focusDistanceMm = Optics.sensorDistanceFromObjectDistance(1.0 / x, f),
                sharpNearMm = Optics.sensorDistanceFromObjectDistance(1.0 / nearX, f),
                sharpFarMm = if (farX <= EPS) Double.POSITIVE_INFINITY else Optics.sensorDistanceFromObjectDistance(1.0 / farX, f),
            )
        }

        val pitch = sensor.pixelPitchMm
        val airyNear = Optics.airyDiskDiameterMm(Optics.effectiveAperture(n, mNear, lens.pupilRatio), lambdaMm)
        val recommended = Optics.recommendedMaxAperture(sensor, lens, mNear, lambdaMm)

        if (n < lens.maxAperture - 1e-9 || n > lens.minAperture + 1e-9) {
            warnings += "Ouverture f/$n hors de la plage de l'objectif (f/${lens.maxAperture} à f/${lens.minAperture})."
        }
        lens.maxMagnification?.let {
            if (mNear > it + 1e-9) warnings += "Le plan le plus proche est plus près que la distance minimale de mise au point de l'objectif."
        }
        if (recommended != null && n > recommended + 1e-9) {
            warnings += "Au-delà de f/$recommended, la diffraction adoucit nettement l'image : moins de prises, mais détails plus mous."
        }
        if (mNear > 0.25) warnings += "Sujet proche (grossissement ${"%.2f".format(mNear)}×) : un rail macro donne un pas plus régulier que la bague de mise au point."
        if (shotsCount == 1) warnings += "Une seule prise suffit : mettez au point à la distance indiquée."

        return DistanceResult(
            input = input, status = StackStatus.OK, numberOfShots = shotsCount, shots = shots,
            hyperfocalMm = Optics.sensorDistanceFromObjectDistance(hyperU, f),
            blurBudgetMm = budget, diffractionBlurMm = diffBlur, usableBlurMm = usableBlur,
            effectiveOverlap = if (shotsCount == 1) 0.0 else 1.0 - step / width,
            recommendedMaxAperture = recommended,
            retainedResolutionPct = Optics.retainedResolutionPct(pitch, airyNear),
            estimatedSeconds = input.secondsPerShot?.let { it * shotsCount },
            warnings = warnings,
        )
    }
}
