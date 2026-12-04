package focusstack.data

import focusstack.engine.StackCalculator
import focusstack.engine.StackStatus
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class WorkspaceTest {

    private fun project(id: String = "p1", advanced: Boolean = false) = ProjectDto(
        id = id, name = "Test $id",
        sensorId = DefaultLibrary.R7_ID, lensId = DefaultLibrary.RF100_ID,
        aperture = 5.6, magnification = 1.0, subjectDepthMm = 5.0, overlap = 0.3,
        advancedMode = advanced, wavelengthNm = 450.0, blurBudgetFactor = 0.8, secondsPerShot = 3.0,
    )

    @Test fun defaultLibraryHasRequiredPresets() {
        val lib = DefaultLibrary.create()
        val r7 = lib.sensors.single { it.id == DefaultLibrary.R7_ID }.toEngine()
        assertEquals(0.019, r7.circleOfConfusionMm)
        assertEquals(6960, r7.widthPx)
        val rf = lib.lenses.single { it.id == DefaultLibrary.RF100_ID }.toEngine()
        assertEquals(100.0, rf.focalLengthMm)
        assertEquals(1.4, rf.maxMagnification)
    }

    @Test fun profileCrud() {
        var ws = Workspace()
        val n = ws.library.sensors.size
        ws = ws.upsertSensor(SensorDto("s2", "Plein format", 36.0, 24.0, 6000, 4000, 0.030))
        assertEquals(n + 1, ws.library.sensors.size)
        ws = ws.upsertSensor(SensorDto("s2", "Plein format 24 MP", 36.0, 24.0, 6000, 4000, 0.029))
        assertEquals(n + 1, ws.library.sensors.size)
        assertEquals("Plein format 24 MP", ws.library.sensors.first { it.id == "s2" }.name)
        ws = ws.removeSensor("s2")
        assertEquals(n, ws.library.sensors.size)
    }

    @Test fun canonPresetsAreValidAndUnique() {
        val lib = DefaultLibrary.create()
        assertTrue(lib.sensors.size >= 10 && lib.lenses.size >= 8)
        lib.sensors.forEach { it.toEngine() }
        lib.lenses.forEach { it.toEngine() }
        assertEquals(lib.sensors.size, lib.sensors.map { it.id }.toSet().size)
        assertEquals(lib.sensors.size, lib.sensors.map { it.name.lowercase() }.toSet().size)
        assertEquals(lib.lenses.size, lib.lenses.map { it.id }.toSet().size)
        assertEquals(lib.lenses.size, lib.lenses.map { it.name.lowercase() }.toSet().size)
        WorkspaceCodec.decode(WorkspaceCodec.encode(Workspace()))
    }

    @Test fun fullFrameAndApscUseExpectedCircleOfConfusion() {
        val lib = DefaultLibrary.create()
        lib.sensors.forEach {
            val expected = if (it.widthMm > 30) 0.030 else 0.019
            assertEquals(expected, it.circleOfConfusionMm, "${it.name}")
        }
    }

    @Test fun addMissingRestoresDeletedPresetsWithoutTouchingUserData() {
        var ws = Workspace()
        ws = ws.upsertSensor(SensorDto("mine", "Mon boîtier", 36.0, 24.0, 6000, 4000, 0.03))
        ws = ws.removeSensor("preset-canon-eos-r1").removeLens(DefaultLibrary.RF100_ID)
        val restored = DefaultLibrary.addMissing(ws.library)
        assertTrue(restored.sensors.any { it.id == "preset-canon-eos-r1" })
        assertTrue(restored.lenses.any { it.id == DefaultLibrary.RF100_ID })
        assertTrue(restored.sensors.any { it.id == "mine" })
        assertEquals(restored, DefaultLibrary.addMissing(restored))
    }

    @Test fun invalidOrDuplicateProfilesAreRejected() {
        val ws = Workspace()
        assertFailsWith<IllegalArgumentException> { ws.upsertSensor(SensorDto("x", "Mauvais", -1.0, 1.0, 1, 1, 0.02)) }
        assertFailsWith<IllegalArgumentException> { ws.upsertSensor(SensorDto("x", "canon eos r7", 22.3, 14.8, 6960, 4640, 0.019)) }
        assertFailsWith<IllegalArgumentException> { ws.upsertLens(LensDto("l", " ", 100.0, 2.8)) }
    }

    @Test fun cannotRemoveProfileUsedByProject() {
        val ws = Workspace().upsertProject(project())
        assertFailsWith<IllegalStateException> { ws.removeSensor(DefaultLibrary.R7_ID) }
        assertFailsWith<IllegalStateException> { ws.removeLens(DefaultLibrary.RF100_ID) }
        assertEquals(0, ws.removeProject("p1").removeSensor(DefaultLibrary.R7_ID).projects.size)
    }

    @Test fun projectWithUnknownProfileIsRejected() {
        assertFailsWith<NoSuchElementException> { Workspace().upsertProject(project().copy(sensorId = "nope")) }
    }

    @Test fun simpleModeIgnoresAdvancedFields() {
        val lib = DefaultLibrary.create()
        val simple = project(advanced = false).toStackInput(lib)
        assertEquals(550.0, simple.wavelengthNm)
        assertEquals(1.0, simple.blurBudgetFactor)
        assertEquals(null, simple.secondsPerShot)
        val adv = project(advanced = true).toStackInput(lib)
        assertEquals(450.0, adv.wavelengthNm)
        assertEquals(0.8, adv.blurBudgetFactor)
        assertEquals(3.0, adv.secondsPerShot)
    }

    @Test fun projectComputesThroughEngine() {
        val lib = DefaultLibrary.create()
        val r = StackCalculator.compute(project().toStackInput(lib))
        assertEquals(StackStatus.OK, r.status)
        assertTrue(r.numberOfShots > 1)
    }

    @Test fun jsonRoundTripIsLossless() {
        val ws = Workspace().upsertProject(project("a")).upsertProject(project("b", advanced = true))
        val decoded = WorkspaceCodec.decode(WorkspaceCodec.encode(ws))
        assertEquals(ws, decoded)
    }

    @Test fun fileRoundTrip() {
        val dir = Files.createTempDirectory("fsc")
        val file = dir.resolve("workspace.json")
        val ws = Workspace().upsertProject(project())
        WorkspaceCodec.write(file, ws)
        assertEquals(ws, WorkspaceCodec.read(file))
        Files.deleteIfExists(file)
        Files.deleteIfExists(dir)
    }

    @Test fun unknownKeysAreIgnoredForForwardCompatibility() {
        val text = WorkspaceCodec.encode(Workspace()).replaceFirst("{", "{\n  \"futureField\": 42,")
        assertEquals(Workspace(), WorkspaceCodec.decode(text))
    }

    @Test fun futureVersionIsRejected() {
        val text = WorkspaceCodec.encode(Workspace(formatVersion = 99))
        assertFailsWith<DataFormatException> { WorkspaceCodec.decode(text) }
    }

    @Test fun garbageAndInconsistentFilesAreRejected() {
        assertFailsWith<DataFormatException> { WorkspaceCodec.decode("pas du json") }
        val bad = Workspace(projects = listOf(project().copy(sensorId = "inconnu")))
        assertFailsWith<DataFormatException> { WorkspaceCodec.decode(WorkspaceCodec.encode(bad)) }
    }
}

class BrandAndBracketingTest {
    private fun cal(id: String = "k1", setting: Int = 3, system: String = DefaultBracketing.CANON_ID) = CalibrationDto(
        id, system, "Canon EOS R7", "Canon RF100mm F2.8 L Macro IS USM", 4.0, 1.0, setting, 0.17, "mesure personnelle",
    )

    @Test fun canonPresetsCarryTheirBrand() {
        val lib = DefaultLibrary.create()
        assertTrue(lib.sensors.all { it.brand == "Canon" } && lib.lenses.all { it.brand == "Canon" })
    }

    @Test fun oldFilesWithoutBrandAreMigrated() {
        val old = Workspace(library = ProfileLibrary(
            sensors = listOf(SensorDto("preset-canon-eos-r7", "Canon EOS R7", 22.3, 14.8, 6960, 4640, 0.019)),
            lenses = listOf(LensDto("mine", "Mon objectif", 50.0, 1.8)),
        ))
        val text = WorkspaceCodec.encode(old).replace("\"brand\": \"\"", "\"brand\": \"\"")
        val decoded = WorkspaceCodec.decode(text)
        assertEquals("Canon", decoded.library.sensors.single().brand)
        assertEquals("", decoded.library.lenses.single().brand)
    }

    @Test fun fileWithoutBracketingKeysStillLoads() {
        val minimal = """{"formatVersion":1,"library":{"sensors":[],"lenses":[]},"projects":[]}"""
        val ws = WorkspaceCodec.decode(minimal)
        assertTrue(ws.bracketingSystems.any { it.id == DefaultBracketing.CANON_ID })
        assertTrue(ws.calibrations.isEmpty())
    }

    @Test fun defaultCanonSystemShipsWithoutAnyCalibration() {
        val ws = Workspace()
        assertEquals(1, ws.bracketingSystems.size)
        assertEquals(1, ws.bracketingSystems.single().minSetting)
        assertEquals(10, ws.bracketingSystems.single().maxSetting)
        assertTrue(ws.calibrations.isEmpty())
    }

    @Test fun calibrationCrudAndValidation() {
        var ws = Workspace().upsertCalibration(cal())
        assertEquals(1, ws.calibrations.size)
        ws = ws.upsertCalibration(cal(setting = 4))
        assertEquals(1, ws.calibrations.size)
        assertEquals(4, ws.calibrations.single().setting)
        assertFailsWith<IllegalArgumentException> { ws.upsertCalibration(cal(id = "k2", setting = 11)) }
        assertFailsWith<NoSuchElementException> { ws.upsertCalibration(cal(id = "k3", system = "inconnu")) }
        assertFailsWith<IllegalArgumentException> { ws.upsertCalibration(cal(id = "k4").copy(source = " ")) }
        assertFailsWith<IllegalArgumentException> { ws.upsertCalibration(cal(id = "k5").copy(reliability = "FANTAISIE")) }
        assertFailsWith<IllegalArgumentException> { ws.upsertCalibration(cal(id = "k6").copy(measuredStepMm = 0.0)) }
        assertEquals(0, ws.removeCalibration("k1").calibrations.size)
    }

    @Test fun systemWithCalibrationsCannotBeRemoved() {
        val ws = Workspace().upsertCalibration(cal())
        assertFailsWith<IllegalStateException> { ws.removeSystem(DefaultBracketing.CANON_ID) }
        assertEquals(0, ws.removeCalibration("k1").removeSystem(DefaultBracketing.CANON_ID).bracketingSystems.size)
    }

    @Test fun systemsAndCalibrationsRoundTripThroughJson() {
        val ws = Workspace()
            .upsertSystem(BracketingSystemDto("sys2", "Nikon", "Nikon décalage de mise au point", 1, 10))
            .upsertCalibration(cal())
        assertEquals(ws, WorkspaceCodec.decode(WorkspaceCodec.encode(ws)))
        assertFailsWith<IllegalArgumentException> { ws.upsertSystem(BracketingSystemDto("sys3", "X", "canon focus bracketing")) }
    }

    @Test fun inconsistentCalibrationFileIsRejected() {
        val bad = Workspace(calibrations = listOf(cal(system = "inconnu")))
        assertFailsWith<DataFormatException> { WorkspaceCodec.decode(WorkspaceCodec.encode(bad)) }
    }

    @Test fun cocOverrideOnlyAppliesInAdvancedMode() {
        val lib = DefaultLibrary.create()
        val p = ProjectDto(
            "p", "p", DefaultLibrary.R7_ID, DefaultLibrary.RF100_ID, 5.6, 1.0, 5.0, 0.3,
            advancedMode = false, cocOverrideMm = 0.025,
        )
        assertEquals(0.019, p.toStackInput(lib).sensor.circleOfConfusionMm)
        assertEquals(0.025, p.copy(advancedMode = true).toStackInput(lib).sensor.circleOfConfusionMm)
    }
}
