package com.majidkabir.stromplus.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * The text Strøm+ hands evcc and Home Assistant for a fixed price setup. The iOS app's CI prints the same from
 * its Swift code (tools/smarthome-check) and compares it with the same file, so both apps hand out the same.
 */
class GoldenTest {
    private fun fixture(): PriceSetup {
        val change = Instant.parse("2027-04-01T00:00:00Z")
        val grid = List(96) { q -> val h = q / 4; if (h in 17..20) 0.5203 else if (h in 6..16 || h in 21..23) 0.2081 else 0.1388 }
        val grid2 = List(96) { q -> val h = q / 4; if (h in 17..20) 0.4012 else 0.1201 }
        return PriceSetup(
            area = PriceArea.DK2, supplierOrePerKWh = 4.95,
            tariffs = listOf(
                Tariff("Nettarif C time", "5790000705689", Instant.parse("2026-10-01T00:00:00Z"), change, grid),
                Tariff("Nettarif C time", "5790000705689", change, null, grid2),
                Tariff("Systemtarif", "5790000432752", Instant.parse("2026-01-01T00:00:00Z"), null, List(96) { 0.0763 }),
            ),
        )
    }

    private fun render(): String = buildString {
        val now = Instant.parse("2026-12-09T17:15:00Z")
        val s = fixture()
        appendLine(EvccPrices.formula(s, now))
        appendLine("----")
        appendLine(EvccPrices.yaml(s, now))
        appendLine("----")
        appendLine(EdsSetup.template(s))
        appendLine("----")
        val q = s.copy(tariffs = s.tariffs + Tariff("Quarterly", "x", Instant.parse("2026-01-01T00:00:00Z"), null, List(96) { 0.01 * (it % 4) }))
        appendLine(EvccPrices.formula(q, now))
        appendLine("----")
        appendLine(EvccPrices.goodUntil(s.copy(tariffs = listOf(s.tariffs[0], s.tariffs[2])), now))
        appendLine("----")
        val c = HaAutomation.config("Dishwasher", "button.start", Instant.parse("2026-03-29T00:45:00Z"), ZoneId.of("Europe/Copenhagen"))
        appendLine(HaAutomation.yaml(c))
        appendLine(HaAutomation.id("3F2A9C1E-1234-4ABC-9DEF-0123456789AB"))
    }

    @Test
    fun sameAsTheGoldenFile() {
        val golden = javaClass.getResource("/smarthome-golden.txt")!!.readText()
        assertEquals(golden, render())
    }
}
