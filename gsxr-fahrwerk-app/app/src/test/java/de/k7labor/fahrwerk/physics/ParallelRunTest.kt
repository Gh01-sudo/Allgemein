package de.k7labor.fahrwerk.physics

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.9: Die parallele Gesamtrechnung muss genau dasselbe liefern wie die bisherige der Reihe nach. */
class ParallelRunTest {
    private val st = Setup.STOCK.with("fReb", 9.0).with("rLS", 10.0)

    @Test fun parallelEqualsSequential() = runBlocking {
        val seq = Physics.runAll(st, 80.0)
        val t0 = System.nanoTime()
        val par = Physics.runAllParallel(st, 80.0)
        val ms = (System.nanoTime() - t0) / 1e6
        assertEquals(seq.results.keys.toList(), par.results.keys.toList())
        for ((id, r) in seq.results) assertEquals("$id", r.score, par.results.getValue(id).score, 1e-12)
        assertEquals(seq.overall, par.overall, 1e-12)
        println("runAllParallel: ${"%.0f".format(ms)} ms")
    }

    @Test fun reusesGivenResult() = runBlocking {
        val bump = runScenario(ScenarioId.BUMP, st, 80.0, Physics.calibration)
        val par = Physics.runAllParallel(st, 80.0, have = mapOf(ScenarioId.BUMP to bump))
        assertSame(bump, par.results[ScenarioId.BUMP])
        assertEquals(ScenarioId.CLASSIC.size, par.results.size)
    }

    @Test fun cancelledGivesNoPartialRun() = runBlocking {
        val par = Physics.runAllParallel(st, 80.0, cancelled = { true })
        assertTrue(par.results.isEmpty())
    }
}
