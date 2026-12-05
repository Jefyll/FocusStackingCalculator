package focusstack.engine

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/** Paramètres d'une séquence. Longueurs en mm, chevauchement en fraction (0.30 = 30 %). */
data class StackInput(
    val sensor: SensorProfile,
    val lens: LensProfile,
    val aperture: Double,
    val magnification: Double,
    val subjectDepthMm: Double,
    val overlap: Double,
    /** Marge de sécurité ajoutée avant ET après le sujet. */
    val safetyMarginMm: Double = 0.0,
    val wavelengthNm: Double = 550.0,
    /** Multiplicateur du critère de netteté (1.0 par défaut ; < 1 = plus strict). */
    val blurBudgetFactor: Double = 1.0,
    val secondsPerShot: Double? = null,
    /** Critère de netteté : au pixel (défaut, recommandé pour le stacking) ou tirage classique. */
    val criterion: SharpnessCriterion = SharpnessCriterion.PIXEL,
    /** Nombre de pixels de flou toléré pour le critère [SharpnessCriterion.PIXEL]. */
    val pixelCriterion: Double = Optics.DEFAULT_PIXEL_CRITERION,
    /** Plus petit déplacement possible du rail (mm), ex. 0,005 pour un rail motorisé. Null = continu (rail manuel). */
    val railStepMm: Double? = null,
) {
    init {
        require(aperture > 0) { "Ouverture invalide" }
        require(magnification > 0) { "Le grossissement doit être > 0" }
        require(subjectDepthMm > 0) { "La profondeur du sujet doit être > 0" }
        require(overlap >= 0.0 && overlap <= MAX_OVERLAP) { "Chevauchement hors de [0 ; $MAX_OVERLAP]" }
        require(safetyMarginMm >= 0) { "Marge de sécurité négative" }
        require(wavelengthNm > 0) { "Longueur d'onde invalide" }
        require(blurBudgetFactor > 0) { "Facteur de flou invalide" }
        require(secondsPerShot == null || secondsPerShot >= 0) { "Temps par prise invalide" }
        require(pixelCriterion > 0) { "Critère en pixels invalide" }
        require(railStepMm == null || railStepMm > 0) { "Pas du rail invalide" }
    }

    companion object {
        const val MAX_OVERLAP = 0.95
    }
}

enum class StackStatus {
    OK,
    /** Le plus petit pas du rail dépasse le pas maximal permis par le chevauchement demandé. */
    RAIL_TOO_COARSE,
    /** Nombre de prises supérieur à [StackCalculator.MAX_SHOTS]. */
    TOO_MANY_SHOTS,
}

/** Une ligne du tableau des prises. L'axe z part du premier plan du sujet (z = 0) vers le dernier (z = profondeur). */
data class ShotRow(
    val index: Int,
    /** Position du plan de mise au point sur l'axe du sujet (mm). */
    val focusPositionMm: Double,
    /** Déplacement cumulé depuis la première prise (mm). */
    val cumulativeTravelMm: Double,
    val sharpStartMm: Double,
    val sharpEndMm: Double,
    /** Zone propre à cette prise (frontières au milieu des recouvrements, bornes = marges). */
    val coverageStartMm: Double,
    val coverageEndMm: Double,
    /** Recouvrement avec la prise précédente (null pour la première). */
    val overlapWithPreviousMm: Double?,
    val overlapWithPreviousPct: Double?,
)

data class StackResult(
    val input: StackInput,
    val status: StackStatus,
    val effectiveAperture: Double,
    val airyDiskMm: Double,
    val conventionalDofMm: Double,
    /** Flou toléré par le critère choisi (mm). */
    val blurBudgetMm: Double,
    /** Flou équivalent de diffraction 2·λ·N_eff (mm). */
    val diffractionBlurMm: Double,
    /** Flou de défocalisation réellement retenu = max(critère, diffraction) (mm). */
    val usableBlurMm: Double,
    val usableDofMm: Double,
    val totalCoverageMm: Double,
    val requestedStepMm: Double,
    val effectiveStepMm: Double,
    val effectiveOverlap: Double,
    val numberOfShots: Int,
    val totalTravelMm: Double,
    val diffractionToPixelRatio: Double,
    /** Part de la résolution limitée par le capteur conservée malgré la diffraction (indicatif). */
    val retainedResolutionPct: Double,
    val estimatedSeconds: Double?,
    val shots: List<ShotRow>,
    val warnings: List<String>,
    /** Ouverture nominale la plus fermée conseillée pour ce grossissement (null si aucune). */
    val recommendedMaxAperture: Double? = null,
    /** Nombre de pas du rail entre deux prises (si [StackInput.railStepMm] est renseigné). */
    val railStepsPerMove: Int? = null,
) {
    /** La diffraction, et non le critère choisi, fixe la profondeur de champ (image plus douce). */
    val diffractionDominated: Boolean get() = diffractionBlurMm > blurBudgetMm

    /** Décalage du 1er plan de mise au point par rapport à l'avant du sujet (mm, positif = vers l'arrière du sujet). */
    val firstFocusOffsetMm: Double get() = shots.firstOrNull()?.focusPositionMm ?: 0.0

    val disclaimer: String get() = DISCLAIMER

    companion object {
        const val DISCLAIMER =
            "Valeurs issues d'un modèle optique théorique (voir docs/FORMULES.md), pas des mesures physiques exactes."
    }
}

object StackCalculator {

    const val MAX_SHOTS = 100_000
    private const val EPS = 1e-9

    fun compute(input: StackInput): StackResult {
        val sensor = input.sensor
        val lens = input.lens
        val warnings = mutableListOf<String>()

        val nEff = Optics.effectiveAperture(input.aperture, input.magnification, lens.pupilRatio)
        val lambdaMm = input.wavelengthNm * 1e-6
        val airy = Optics.airyDiskDiameterMm(nEff, lambdaMm)
        val conventional = Optics.conventionalDofMm(nEff, sensor.circleOfConfusionMm, input.magnification)
        val budget = Optics.criterionBlurMm(sensor, input.criterion, input.pixelCriterion, input.blurBudgetFactor)
        val diffBlur = Optics.diffractionBlurMm(nEff, lambdaMm)
        val usableBlur = Optics.usableBlurMm(budget, diffBlur)
        val usable = Optics.usableDofMm(nEff, usableBlur, input.magnification)

        val pitch = sensor.pixelPitchMm
        val ratio = airy / pitch
        val retained = Optics.retainedResolutionPct(pitch, airy)
        val coverage = input.subjectDepthMm + 2 * input.safetyMarginMm
        val recommended = Optics.recommendedMaxAperture(sensor, lens, input.magnification, lambdaMm)

        if (input.aperture < lens.maxAperture - EPS || input.aperture > lens.minAperture + EPS) {
            warnings += "Ouverture f/${input.aperture} hors de la plage de l'objectif (f/${lens.maxAperture} à f/${lens.minAperture})."
        }
        lens.maxMagnification?.let {
            if (input.magnification > it + EPS) warnings += "Grossissement ${input.magnification}× supérieur au maximum déclaré de l'objectif (${it}×)."
        }
        if (input.magnification < 0.1) {
            warnings += "Grossissement faible (< 0,1×) : utilisez plutôt le mode « Produit / paysage » (distances), plus juste à cette échelle."
        }
        if (budget < pitch) warnings += "Le flou toléré est inférieur à un pixel : critère irréaliste pour ce capteur."
        if (recommended != null && input.aperture > recommended + EPS) {
            warnings += "Au-delà de f/$recommended à ce grossissement, la diffraction adoucit nettement l'image : moins de prises, mais détails plus mous."
        }

        fun failed(status: StackStatus, msg: String) = StackResult(
            input, status, nEff, airy, conventional, budget, diffBlur, usableBlur, usable, coverage,
            requestedStepMm = 0.0, effectiveStepMm = 0.0, effectiveOverlap = 0.0,
            numberOfShots = 0, totalTravelMm = 0.0, diffractionToPixelRatio = ratio,
            retainedResolutionPct = retained, estimatedSeconds = null,
            shots = emptyList(), warnings = warnings + msg, recommendedMaxAperture = recommended,
        )

        val requestedStep = usable * (1.0 - input.overlap)
        val n: Int
        val effStep: Double
        val firstCenter: Double

        if (coverage <= usable + EPS) {
            n = 1
            effStep = 0.0
            firstCenter = input.subjectDepthMm / 2.0
        } else {
            val rawShots = max(1.0, ceil((coverage - usable) / requestedStep - EPS)) + 1.0
            if (rawShots > MAX_SHOTS) {
                return failed(StackStatus.TOO_MANY_SHOTS, "Plus de $MAX_SHOTS prises nécessaires : paramètres irréalistes.")
            }
            val q = input.railStepMm
            if (q == null) {
                n = rawShots.toInt()
                // Pas réel réparti uniformément : le dernier plan atteint exactement la fin de la zone à couvrir.
                effStep = (coverage - usable) / (n - 1)
            } else {
                // Rail à pas fixe : le pas doit être un multiple entier de q, sans dépasser le pas recommandé.
                val maxMultiples = floor(requestedStep / q + EPS)
                if (maxMultiples < 1.0) {
                    return failed(
                        StackStatus.RAIL_TOO_COARSE,
                        "Le pas minimal du rail (${q} mm) dépasse le pas maximal permis (${"%.4f".format(requestedStep)} mm) : " +
                            "fermez le diaphragme, baissez le chevauchement ou utilisez un rail plus fin.",
                    )
                }
                val nq = ceil((coverage - usable) / (maxMultiples * q) - EPS) + 1.0
                if (nq > MAX_SHOTS) {
                    return failed(StackStatus.TOO_MANY_SHOTS, "Plus de $MAX_SHOTS prises nécessaires : paramètres irréalistes.")
                }
                n = nq.toInt()
                // Plus petit multiple de q qui couvre la zone avec ces n prises (dépassement final < q).
                effStep = ceil((coverage - usable) / (n - 1) / q - EPS) * q
            }
            firstCenter = -input.safetyMarginMm + usable / 2.0
        }

        val half = usable / 2.0
        val shots = (0 until n).map { i ->
            val z = firstCenter + i * effStep
            val covStart = if (i == 0) -input.safetyMarginMm else z - effStep / 2.0
            val covEnd = if (i == n - 1) maxOf(input.subjectDepthMm + input.safetyMarginMm, z - effStep / 2.0) else z + effStep / 2.0
            val ovMm = if (i == 0) null else usable - effStep
            ShotRow(
                index = i + 1,
                focusPositionMm = z,
                cumulativeTravelMm = i * effStep,
                sharpStartMm = z - half,
                sharpEndMm = z + half,
                coverageStartMm = if (n == 1) z - half else covStart,
                coverageEndMm = if (n == 1) z + half else covEnd,
                overlapWithPreviousMm = ovMm,
                overlapWithPreviousPct = ovMm?.let { 100.0 * it / usable },
            )
        }

        val effOverlap = if (n == 1) 0.0 else 1.0 - effStep / usable
        if (n >= 300) warnings += "Séquence très longue ($n prises) : envisagez une ouverture plus fermée ou un chevauchement plus faible."
        if (n == 1) warnings += "Une seule prise suffit : la profondeur de champ exploitable couvre tout le sujet."

        return StackResult(
            input = input, status = StackStatus.OK,
            effectiveAperture = nEff, airyDiskMm = airy,
            conventionalDofMm = conventional, blurBudgetMm = budget,
            diffractionBlurMm = diffBlur, usableBlurMm = usableBlur, usableDofMm = usable,
            totalCoverageMm = coverage,
            requestedStepMm = requestedStep, effectiveStepMm = effStep,
            effectiveOverlap = effOverlap, numberOfShots = n,
            totalTravelMm = (n - 1) * effStep,
            diffractionToPixelRatio = ratio, retainedResolutionPct = retained,
            estimatedSeconds = input.secondsPerShot?.let { it * n },
            shots = shots, warnings = warnings,
            recommendedMaxAperture = recommended,
            railStepsPerMove = input.railStepMm?.let { q -> if (n == 1) 0 else Math.round(effStep / q).toInt() },
        )
    }
}
