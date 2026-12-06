package systems.victis.plantcare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate

class LogicTest {
    private val s = Settings()
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day).toEpochDay()
    private val july = d(2026, 7, 1)
    private val jan = d(2026, 1, 15)
    private val march = d(2026, 3, 15)

    private fun plant(summer: Int = 7, winter: Int = 14, created: Long = july) =
        Plant(id = "p1", name = "Pothos", room = "Kitchen", speciesId = "pothos", waterSummer = summer, waterWinter = winter, created = created)

    @Test fun seasonsMoveTheSchedule() {
        val p = plant()
        assertEquals(7, Schedule.waterEvery(p, july, s))
        assertEquals(14, Schedule.waterEvery(p, jan, s))
        assertEquals(11, Schedule.waterEvery(p, march, s)) // halfway, 10.5 rounds up
        val south = s.copy(hemisphere = Hemisphere.SOUTH)
        assertEquals(14, Schedule.waterEvery(p, july, south))
        assertEquals(7, Schedule.waterEvery(p, jan, south))
    }

    @Test fun newPlantIsDueToday() {
        val p = plant()
        assertEquals(july, Schedule.due(p, Care.WATER, july, s))
        assertEquals(1, Schedule.dueNow(listOf(p), july, s).size)
    }

    @Test fun wateringMovesTheDueDay() {
        val p = Schedule.done(plant(), Care.WATER, july)
        assertEquals(july + 7, Schedule.due(p, Care.WATER, july, s))
        assertTrue(Schedule.dueNow(listOf(p), july + 6, s).isEmpty())
        assertEquals(1, Schedule.dueNow(listOf(p), july + 7, s).size)
        assertEquals(EventKind.DONE, p.log.last().kind)
    }

    @Test fun stillWetAsksAgainInTwoDays() {
        val p = Schedule.stillWet(plant(), july, s)
        assertEquals(july + 2, Schedule.due(p, Care.WATER, july, s))
        val quick = Schedule.stillWet(plant(summer = 2, winter = 3), july, s)
        assertEquals(july + 1, Schedule.due(quick, Care.WATER, july, s))
        // Watering clears the snooze.
        val watered = Schedule.done(p, Care.WATER, july + 2)
        assertNull(watered.snooze[Care.WATER])
    }

    @Test fun undoPutsItBack() {
        val p0 = Schedule.done(plant(), Care.WATER, july)
        val p1 = Schedule.done(p0, Care.WATER, july + 7)
        val undone = Schedule.undoLast(p1)
        assertEquals(july, undone.last[Care.WATER])
        assertEquals(1, undone.log.size)
        val first = Schedule.undoLast(p0)
        assertNull(first.last[Care.WATER])
        val wet = Schedule.undoLast(Schedule.stillWet(p0, july + 7, s))
        assertNull(wet.snooze[Care.WATER])
        assertEquals(july, wet.last[Care.WATER])
    }

    @Test fun feedingRestsInWinter() {
        val p = plant().copy(every = mapOf(Care.FEED to 30))
        assertEquals(july + 30, Schedule.due(p, Care.FEED, july, s))
        assertNull(Schedule.due(p, Care.FEED, jan, s))
        assertNotNull(Schedule.due(p, Care.FEED, jan, s.copy(pauseFeedInWinter = false)))
        assertNull(Schedule.due(plant(), Care.MIST, july, s))
    }

    @Test fun learnsFromWatering() {
        var p = plant(summer = 7, winter = 7)
        // Watered every 10 days four times: the soil was still wet at every 7-day reminder.
        for (i in 0..4) p = Schedule.done(p, Care.WATER, july + i * 10)
        val sug = Schedule.suggestWater(p, july + 40, s)
        assertNotNull(sug)
        assertEquals(7, sug!!.now)
        assertEquals(10, sug.proposed)
        val applied = Schedule.applySuggestion(p, sug, july + 40)
        assertEquals(10, applied.waterSummer)
        assertEquals(10, applied.waterWinter)
        assertNull(Schedule.suggestWater(applied, july + 40, s))
    }

    @Test fun noSuggestionWhenOnSchedule() {
        var p = plant(summer = 7, winter = 7)
        for (i in 0..5) p = Schedule.done(p, Care.WATER, july + i * 7 + (i % 2))
        assertNull(Schedule.suggestWater(p, july + 50, s))
    }

    @Test fun holidayGapIsIgnored() {
        var p = plant(summer = 7, winter = 7)
        listOf(0, 7, 14, 50, 57, 64).forEach { p = Schedule.done(p, Care.WATER, july + it) }
        assertNull(Schedule.suggestWater(p, july + 64, s))
    }

    @Test fun dismissedSuggestionStaysQuiet() {
        var p = plant(summer = 7, winter = 7)
        for (i in 0..4) p = Schedule.done(p, Care.WATER, july + i * 10)
        p = Schedule.dismissSuggestion(p, july + 40)
        assertNull(Schedule.suggestWater(p, july + 40, s))
    }

    @Test fun tripPlan() {
        val fast = Schedule.done(plant(summer = 3, winter = 3).copy(id = "a", name = "Basil"), Care.WATER, july)
        val slow = Schedule.done(plant(summer = 30, winter = 30).copy(id = "b", name = "Cactus"), Care.WATER, july)
        val mid = Schedule.done(plant(summer = 7, winter = 7).copy(id = "c", name = "Fern"), Care.WATER, july)
        val from = july + 5
        val to = july + 14
        val plan = Trip.plan(listOf(fast, slow, mid), from, to, july + 2, s)
        assertEquals(listOf("Basil", "Fern"), plan.waterBefore.map { it.name })
        assertEquals(listOf("Cactus"), plan.fine.map { it.name })
        val basil = plan.sitter.first { it.plant.name == "Basil" }
        assertEquals(listOf(july + 7, july + 10, july + 13), basil.days)
        assertEquals(listOf(july + 11), plan.sitter.first { it.plant.name == "Fern" }.days)
        val text = Trip.sitterText(plan, s)
        assertTrue(text.contains("Basil"))
        assertTrue(text.contains("Cactus"))
    }

    @Test fun codecRoundTrip() {
        var p = plant().copy(every = mapOf(Care.FEED to 30, Care.MIST to 3), note = "By the window", photo = "p1.jpg")
        p = Schedule.done(p, Care.WATER, july)
        p = Schedule.stillWet(p, july + 7, s)
        val back = Codec.decode(Codec.encode(listOf(p)))
        assertEquals(listOf(p), back)
        val noPhoto = Codec.decode(Codec.encode(listOf(p), withPhotos = false))
        assertNull(noPhoto[0].photo)
    }

    @Test fun codecIsForgiving() {
        try { Codec.decode("not json"); fail() } catch (e: Codec.BadFile) { }
        try { Codec.decode("{\"format\":\"other\"}"); fail() } catch (e: Codec.BadFile) { }
        try { Codec.decode("{\"format\":\"plant-care\",\"version\":99}"); fail() } catch (e: Codec.BadFile) { }
        val junk = """{"format":"plant-care","version":1,"plants":[
            {"id":"x","name":"Ok","waterSummer":-5,"waterWinter":99999,"species":"nope","photo":"../../etc/passwd",
             "every":{"feed":30,"bogus":4,"water":3},"log":[[1,"water","done"],[2,"zzz","done"],"bad"]},
            {"name":"no id"}, {"id":"x","name":"duplicate"}, 7]}"""
        val ps = Codec.decode(junk)
        assertEquals(1, ps.size)
        val p = ps[0]
        assertEquals(1, p.waterSummer)
        assertEquals(Plant.MAX_DAYS, p.waterWinter)
        assertNull(p.speciesId)
        assertNull(p.photo)
        assertEquals(mapOf(Care.FEED to 30), p.every)
        assertEquals(1, p.log.size)
    }

    @Test fun guide() {
        assertTrue(Guide.all.size >= 45)
        assertEquals(Guide.all.size, Guide.all.map { it.id }.toSet().size)
        Guide.all.forEach {
            assertTrue(it.id, it.summer in 1..60 && it.winter >= it.summer && it.tip.isNotBlank())
        }
        assertEquals("snake-plant", Guide.search("sansevieria").first().id)
        assertEquals("pothos", Guide.search("devil's ivy").first().id)
        assertEquals("monstera", Guide.search("monst").first().id)
        assertTrue(Guide.search("xyz plant").isEmpty())
        assertEquals(Guide.all.size, Guide.search("  ").size)
    }

    @Test fun lightMeter() {
        assertEquals(LightCheck.Verdict.TOO_DARK, LightCheck.verdict(1_000f, Light.BRIGHT))
        assertEquals(LightCheck.Verdict.GOOD, LightCheck.verdict(15_000f, Light.BRIGHT))
        assertEquals(LightCheck.Verdict.TOO_BRIGHT, LightCheck.verdict(30_000f, Light.MEDIUM))
        assertEquals(LightCheck.Verdict.GOOD, LightCheck.verdict(80_000f, Light.SUN))
        assertEquals(LightCheck.Verdict.GOOD, LightCheck.verdict(500f, Light.LOW))
        val sm = LightCheck.Smoother(1_000)
        listOf(100f, 100f, 9_000f, 100f, 100f).forEachIndexed { i, v -> sm.add(v, i * 100L) }
        assertEquals(100f, sm.value())
        // A new reading after a quiet spell stands on its own (light sensors report only on change).
        assertEquals(300f, sm.add(300f, 10_000L))
        assertFalse(LightCheck.describe(50f).isBlank())
    }
}
