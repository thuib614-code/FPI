package com.fpi.app

import com.fpi.app.data.Codec
import com.fpi.app.data.NotificationCategory
import com.fpi.app.notifications.Reminders
import com.fpi.engine.heatmap.HeatZone
import com.fpi.engine.model.Metric
import com.fpi.engine.model.StatKey
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class AppUnitTest {
    @Test fun statsCodecRoundTrip() {
        val m = mapOf(StatKey.PASSES_COMPLETED to 26.0, StatKey.DISTANCE_KM to 9.75, StatKey.POSITIONING to 7.0)
        assertEquals(m, Codec.decodeStats(Codec.encodeStats(m)))
        assertTrue(Codec.decodeStats("").isEmpty())
        assertEquals(mapOf(StatKey.GOALS to 1.0), Codec.decodeStats("GOALS=1.0;UNKNOWN=3;BROKEN"))
    }

    @Test fun zonesCodecRoundTrip() {
        val z = listOf(HeatZone(0.25, 0.5, 3), HeatZone(0.9, 0.1, 1, 0.05))
        val back = Codec.decodeZones(Codec.encodeZones(z))
        assertEquals(2, back.size)
        assertEquals(0.25, back[0].x, 1e-4); assertEquals(3, back[0].intensity); assertEquals(0.05, back[1].radius, 1e-4)
        assertEquals(1, Codec.decodeZones("2.0,-1,9").single().let { if (it.x == 1.0 && it.y == 0.0 && it.intensity == 3) 1 else 0 })
    }

    @Test fun targetsCodec() {
        val t = mapOf(Metric.PASS_ACCURACY to 80.0, Metric.MAX_SPEED to 29.0)
        assertEquals(t, Codec.decodeTargets(Codec.encodeTargets(t)))
    }

    @Test fun atMostOneNotificationAndRespectsToggles() {
        val all = NotificationCategory.entries.toSet()
        val monday = LocalDate.of(2026, 12, 14)
        assertEquals(NotificationCategory.PROGRESS, Reminders.pick(all, monday, false, "Technique", false, 1)!!.first)
        val tuesday = monday.plusDays(1)
        assertEquals(NotificationCategory.READINESS, Reminders.pick(all, tuesday, false, "Technique", false, 1)!!.first)
        assertEquals(NotificationCategory.TRAINING, Reminders.pick(all, tuesday, true, "Technique", false, 1)!!.first)
        assertNull(Reminders.pick(emptySet(), tuesday, false, "Technique", true, 3))
        assertNull(Reminders.pick(setOf(NotificationCategory.HYDRATION), tuesday, true, null, false, 0))
        assertEquals(NotificationCategory.HYDRATION, Reminders.pick(setOf(NotificationCategory.HYDRATION), tuesday, true, null, true, 0)!!.first)
    }
}
