package sk.vespal.lekar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class LogicTest {
    // 14. 12. 2026 je pondelok
    private fun at(h: String, day: Int, hh: Int, mm: Int = 0) =
        Hours.parse(h)!!.at(LocalDateTime.of(2026, 12, 13 + day, hh, mm))

    @Test fun bezneHodiny() {
        val h = "Mo-Fr 08:00-12:00,13:00-17:00; Sa 08:00-12:00; PH off"
        assertEquals(OpenState(Open.YES, 720), at(h, 1, 9))
        assertEquals(Open.NO, at(h, 1, 12, 30).state)
        assertEquals(OpenState(Open.YES, 1020), at(h, 5, 16, 59))
        assertEquals(Open.NO, at(h, 5, 17).state)
        assertEquals(Open.YES, at(h, 6, 11).state)
        assertEquals(Open.NO, at(h, 7, 11).state)
    }

    @Test fun viacPravidiel() {
        val h = "Mo 08:00-12:00, Tu,We 09:00-13:00, Mo 14:00-16:00"
        assertEquals(Open.YES, at(h, 1, 15).state)
        assertEquals(Open.YES, at(h, 3, 12).state)
        assertEquals(Open.NO, at(h, 2, 8).state)
        assertEquals(Open.NO, at("Mo-Su 08:00-20:00; We off", 3, 10).state)
    }

    @Test fun nonstopAcezPolnoc() {
        assertTrue(Hours.parse("24/7")!!.nonstop)
        assertEquals(OpenState(Open.YES, 120), at("Fr-Sa 20:00-02:00", 6, 1))
        assertEquals(Open.YES, at("Su 20:00-02:00", 7, 23).state)
        assertEquals(Open.NO, at("Fr 20:00-02:00", 5, 1).state)
    }

    @Test fun neznameSaNehada() {
        assertNull(Hours.parse("Apr-Oct: Mo-Fr 08:00-16:00"))
        assertNull(Hours.parse("\"podľa dohody\""))
        assertNull(Hours.parse("Mo-Fr 08:00+"))
        assertNull(Hours.parse(""))
        // sviatok bez pravidla PH
        assertEquals(Open.UNKNOWN, Hours.parse("Mo-Su 08:00-16:00")!!.at(LocalDateTime.of(2026, 12, 25, 10, 0)).state)
    }

    @Test fun sviatky() {
        assertTrue(Hours.isHoliday(LocalDate.of(2027, 3, 26))) // Veľký piatok
        assertTrue(Hours.isHoliday(LocalDate.of(2027, 3, 29))) // Veľkonočný pondelok
        assertTrue(!Hours.isHoliday(LocalDate.of(2026, 12, 15)))
    }

    @Test fun vzdialenost() {
        val d = distKm(Pos(48.774, 18.624), Pos(48.713, 18.535))
        assertTrue("$d", d in 9.0..10.0)
        assertTrue(ring(Pos(48.7, 18.6), 20.0).all { distKm(Pos(48.7, 18.6), it) in 19.8..20.2 })
        assertEquals("zilina", fold("Žilina"))
    }
}
