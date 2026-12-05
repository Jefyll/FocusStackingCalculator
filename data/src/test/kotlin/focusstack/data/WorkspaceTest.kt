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

    @Test fun criterionAndRailStepAreStoredAndValidated() {
        val lib = DefaultLibrary.create()
        val p = project().copy(criterion = "PRINT", railStepMm = 0.005)
        val input = p.toStackInput(lib)
        assertEquals(focusstack.engine.SharpnessCriterion.PRINT, input.criterion)
        assertEquals(0.005, input.railStepMm)
        val ws = Workspace().upsertProject(p)
        assertEquals(ws, WorkspaceCodec.decode(WorkspaceCodec.encode(ws)))
        assertFailsWith<IllegalArgumentException> { project().copy(criterion = "FLOU").toStackInput(lib) }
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
