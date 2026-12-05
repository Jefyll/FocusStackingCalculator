package focusstack.app

import focusstack.data.BracketingSystemDto
import focusstack.data.DefaultBracketing
import focusstack.data.DefaultLibrary
import focusstack.engine.BracketingPlan
import focusstack.engine.BracketingPlanner
import focusstack.engine.Reliability
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class EvolutionTest {
    private val library = DefaultLibrary.create()
    private val base = FormFields(sensorId = DefaultLibrary.R7_ID, lensId = DefaultLibrary.RF100_ID, aperture = "4")

    // ---- Marques ----
    @Test fun groupsByBrandAlphabeticallyWithOthersLast() {
        data class Item(val brand: String, val name: String)
        val items = listOf(Item("Sony", "a"), Item("", "b"), Item("Canon", "c"), Item("canon ", "d"), Item("Nikon", "e"))
        val groups = groupByBrand(items) { it.brand }
        assertEquals(listOf("Canon", "canon", "Nikon", "Sony", OTHER_BRAND).map { it.lowercase() }, groups.map { it.first.lowercase() })
        assertEquals(OTHER_BRAND, groups.last().first)
    }

    @Test fun groupsKeepOrderInsideABrand() {
        val groups = groupByBrand(listOf("z", "a", "m")) { "Canon" }
        assertEquals(listOf("z", "a", "m"), groups.single().second)
    }

    @Test fun libraryGroupsIntoCanonOnly() {
        val groups = groupByBrand(library.sensors) { it.brand }
        assertEquals(listOf("Canon"), groups.map { it.first })
        assertEquals(library.sensors.size, groups.single().second.size)
    }

    @Test fun brandSuggestionsAreDeduplicated() {
        val s = suggestBrands(listOf("Canon", "nikon", " ", "Mon Atelier"))
        assertEquals(s.map { it.lowercase() }.toSet().size, s.size)
        assertTrue("Mon Atelier" in s && "Sony" in s)
    }

    @Test fun formsKeepTheBrand() {
        val dto = SensorForm(brand = " Sony ", name = "A7R", widthMm = "36", heightMm = "24", widthPx = "9504", heightPx = "6336", coc = "0,03").toDto()
        assertEquals("Sony", dto.brand)
        assertEquals("Sony", SensorForm.from(dto).brand)
    }

    // ---- Calculateur : cercle de confusion personnalisé ----
    @Test fun cocOverrideChangesResultsOnlyInAdvancedMode() {
        val plain = (FormParser.compute(base, library) as Computation.Success).result
        val ignored = (FormParser.compute(base.copy(cocOverride = "0,03"), library) as Computation.Success).result
        assertEquals(plain.usableDofMm, ignored.usableDofMm)
        val advanced = (FormParser.compute(base.copy(advanced = true, cocOverride = "0,03"), library) as Computation.Success).result
        assertTrue(advanced.usableDofMm > plain.usableDofMm)
        assertEquals(0.03, advanced.input.sensor.circleOfConfusionMm)
    }

    @Test fun invalidCocOverrideIsReported() {
        val c = FormParser.compute(base.copy(advanced = true, cocOverride = "abc"), library)
        assertTrue(c is Computation.Invalid && c.message.contains("Cercle"))
    }

    // ---- Paramètres affichés ----
    @Test fun parameterLinesExposeTheValuesActuallyUsed() {
        val r = (FormParser.compute(base, library) as Computation.Success).result
        val lines = parameterLines(r).toMap()
        assertEquals("f/4", lines["Ouverture nominale N"])
        assertTrue(lines.getValue("Rapport pupillaire P").contains("par défaut"))
        assertEquals("f/${fmt(r.effectiveAperture, 2)}", lines["Ouverture effective  N_eff = N · (1 + m/P)"])
        assertEquals("${fmt(r.usableDofMm, 3)} mm", lines["DOF exploitable  2 · N_eff · √(B² − d²) / m²"])
        assertTrue(assumptionNotes(r).any { it.contains("symétrique") })
        assertTrue(assumptionNotes(r).any { it.contains("rapport pupillaire") })
    }

    // ---- Systèmes et calibrations : formulaires ----
    @Test fun calibrationFormRequiresSourceAndChoices() {
        val ok = CalibrationForm(
            systemId = DefaultBracketing.CANON_ID, camera = "Canon EOS R7", lens = "Canon RF100mm F2.8 L Macro IS USM",
            aperture = "4", magnification = "1", setting = "3", stepMm = "0,17", source = "Mesure sur règle micrométrique",
        )
        val dto = ok.toDto()
        assertEquals(0.17, dto.measuredStepMm)
        assertEquals(Reliability.USER_MEASURED.name, dto.reliability)
        assertEquals(ok.copy(id = dto.id), CalibrationForm.from(dto).copy(reliability = ok.reliability, notes = ""))
        assertFailsWith<IllegalArgumentException> { ok.copy(source = " ").toDto() }
        assertFailsWith<IllegalArgumentException> { ok.copy(systemId = "").toDto() }
        assertFailsWith<IllegalArgumentException> { ok.copy(setting = "x").toDto() }
        assertFailsWith<IllegalArgumentException> { ok.copy(camera = "").toDto() }
    }

    @Test fun systemFormBuildsAndValidates() {
        val dto = BracketingSystemForm(brand = "Nikon", name = "Décalage de mise au point").toDto()
        assertEquals(1, dto.minSetting)
        assertEquals(10, dto.maxSetting)
        assertFailsWith<IllegalArgumentException> { BracketingSystemForm(name = " ").toDto() }
        assertFailsWith<IllegalArgumentException> { BracketingSystemForm(name = "x", minSetting = "a").toDto() }
        assertEquals(BracketingSystemForm.from(dto).toDto().copy(id = dto.id), dto)
    }

    @Test fun reliabilityLabelsAreFrench() {
        assertEquals("Mesure personnelle", reliabilityLabel("USER_MEASURED"))
        assertEquals("Non vérifiée", reliabilityLabel("UNVERIFIED"))
    }

    // ---- Texte du plan de bracketing ----
    private val system = DefaultBracketing.systems().single().toEngine()

    @Test fun planWithoutCalibrationNeverShowsASetting() {
        val r = (FormParser.compute(base, library) as Computation.Success).result
        val plan = BracketingPlanner.plan(r, system, emptyList(), "Canon EOS R7", "Canon RF100mm F2.8 L Macro IS USM")
        val text = describePlan(plan, system).joinToString("\n")
        assertTrue(text.contains("Aucune calibration"))
        assertTrue(text.contains("Estimation théorique seule"))
        assertTrue(!text.contains("Réglage recommandé"))
    }

    @Test fun planWithCalibrationShowsSettingSourceAndReliability() {
        val r = (FormParser.compute(base.copy(magnification = "1"), library) as Computation.Success).result
        val cal = CalibrationForm(
            systemId = DefaultBracketing.CANON_ID, camera = "Canon EOS R7", lens = "Canon RF100mm F2.8 L Macro IS USM",
            aperture = "4", magnification = "1", setting = "3", stepMm = "0,05", source = "Ma mesure", reliability = "UNVERIFIED",
        ).toDto().toEngine()
        val plan = BracketingPlanner.plan(r, system, listOf(cal), "Canon EOS R7", "Canon RF100mm F2.8 L Macro IS USM")
        assertTrue(plan is BracketingPlan.Calibrated)
        val text = describePlan(plan, system).joinToString("\n")
        assertTrue(text.contains("Réglage recommandé : 3"))
        assertTrue(text.contains("Ma mesure"))
        assertTrue(text.contains("Non vérifiée"))
        assertTrue(text.contains("ne vaut que pour ce boîtier"))
    }

    @Test fun defaultSystemDoesNotCarryAnyInventedCalibration() {
        val sys: BracketingSystemDto = DefaultBracketing.systems().single()
        assertTrue(sys.notes.contains("pas de déplacement physique fixe"))
    }
}
