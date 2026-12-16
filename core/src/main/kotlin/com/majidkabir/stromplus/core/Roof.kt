package com.majidkabir.stromplus.core

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

import java.time.Instant

/**
 * The roof of your home, measured: Strøm+'s own server (api.stromplus.dk) finds the building at the home's pin on
 * GeoDanmark's map and fits the national laser heights (Danmarks Højdemodel, 0.4 m) to it, giving each side of the
 * roof, which way it faces, its tilt, and how many of today's panels fit in a tidy block with 40 cm kept free along
 * its edges and around skylights. It also says whether BBR has a solar plant registered on the house.
 * Same rules as the iOS app's Roof.swift.
 */
data class Roof(
    /** Every part of the house: corners as fractions of the photo (0..1 from the top left), the main part first. */
    val outlines: List<List<List<Double>>>,
    /** EPSG:25832 metres: minx, miny, maxx, maxy. */
    val photoBbox: List<Double>,
    /** Path on api.stromplus.dk (empty in demo mode). */
    val photoPath: String,
    val panelWatt: Double,
    val sides: List<Side>,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val panelWidth: Double = 1.134,
    val panelHeight: Double = 1.722,
    /** Kept free along every edge of a side (metres). */
    val edgeM: Double = 0.4,
    /** Solar plants BBR (the national building register) has on the house. */
    val solar: Registered? = null,
    /** The server's way of measuring; an older one on the phone is fetched again. */
    val version: Int = 1,
) {
    /** What the owner or installer reported to BBR. */
    data class Registered(val plants: Int, val kw: Double?, val areaM2: Double?, val year: Int?)

    data class Side(
        /** Compass point the side faces ("S", "WSW"), or "flat". */
        val facing: String,
        /** Degrees from north, clockwise; null when flat. */
        val azimuth: Double?,
        val tilt: Double,
        val areaM2: Double,
        val panels: Int,
        /** Each panel's four corners as fractions of the photo. */
        val quads: List<List<List<Double>>>,
    ) {
        val isFlat: Boolean get() = azimuth == null
        /** Names this side across fetches of the same roof (for "your panels are here"). Same as iOS. */
        val key: String get() = "$facing-${Math.round(azimuth ?: -1.0)}-${Math.round(tilt)}-${Math.round(areaM2 / 5)}"
        /** Strøm+'s own convention: degrees from south, west positive. */
        val fromSouth: Double
            get() {
                val a = azimuth ?: return 0.0
                var v = a - 180
                if (v > 180) v -= 360
                if (v <= -180) v += 360
                return v
            }
    }

    /** Sides with room for at least one panel, biggest first. */
    val usable: List<Side> get() = sides.filter { it.panels > 0 }
    /** Sides big enough to hold panels of any kind (where yours can be), biggest first. */
    val roofSides: List<Side> get() = sides.filter { it.areaM2 >= 4 }.sortedByDescending { it.areaM2 }
    val edgeCm: Int get() = Math.round(edgeM * 100).toInt()
    val aspect: Double get() = if (photoBbox.size == 4 && photoBbox[3] > photoBbox[1]) (photoBbox[2] - photoBbox[0]) / (photoBbox[3] - photoBbox[1]) else 1.0
    fun isFor(lat: Double, lon: Double) = kotlin.math.abs(latitude - lat) < 1e-5 && kotlin.math.abs(longitude - lon) < 1e-5
}

/**
 * Panels already on the roof, as you tell the app (how many on each side). New panels are only suggested on the
 * sides without any: mixing new panels into an old row rarely pays, and the old ones need their place.
 */
data class OwnPanels(
    /** Side key -> panels there. */
    val perSide: Map<String, Int> = emptyMap(),
    /** You said there are none (a BBR registration can be old or wrong). */
    val none: Boolean = false,
) {
    val total: Int get() = perSide.values.sum()
    fun on(side: Roof.Side): Int = perSide[side.key] ?: 0
    fun with(side: Roof.Side, n: Int): OwnPanels = copy(perSide = if (n > 0) perSide + (side.key to n) else perSide - side.key)
}

object RoofCheck {
    /** The server's current way of measuring (40 cm edges, blocks, skylights, BBR's solar plants). */
    const val CURRENT = 4

    enum class Rating { GOOD, OK, POOR }

    data class Assessment(
        val side: Int,
        /** kWh one panel delivers to the house in a year (null without a year of sun for the place). */
        val kWhPerPanel: Double?,
        /** Compared with the best way to face at this place (south, 35°). */
        val share: Double,
        val rating: Rating,
    )

    data class Direction(val azimuth: Double, val tilt: Double, val share: Double)

    /**
     * On a flat roof panels stand on low frames in east-west pairs, 10° each way: nearly full cover, and the way
     * most Danish flat roofs are done.
     */
    const val FLAT_TILT = 10.0

    /** The directions one side's panels get: one for a sloped side, east and west halves for a flat one. */
    fun directions(s: Roof.Side): List<Direction> =
        if (s.isFlat) listOf(Direction(-90.0, FLAT_TILT, 0.5), Direction(90.0, FLAT_TILT, 0.5)) else listOf(Direction(s.fromSouth, s.tilt, 1.0))

    /**
     * Rates every usable side by a year of sun on it. Without real sun data (no meter yet), the shares come from
     * clear-sky sun and no kWh are given.
     */
    fun assess(roof: Roof, sun: SunData?, losses: Double, now: Instant = Instant.now()): List<Assessment> {
        val sides = roof.usable
        if (sides.isEmpty()) return emptyList()
        val s = sun ?: Solar.demoSun(if (roof.latitude == 0.0) 56.0 else roof.latitude, if (roof.longitude == 0.0) 10.5 else roof.longitude,
            now.minusSeconds(365L * 86400), now)
        val geo = SunGeometry(s)
        val groups = mutableListOf<PanelGroup>()
        val dirIndex = sides.map { side ->
            directions(side).map { d ->
                groups.add(PanelGroup(id = "d${groups.size}", panels = 1, wattPeak = 1000.0, azimuth = d.azimuth, tilt = d.tilt))
                (groups.size - 1) to d.share
            }
        }
        groups.add(PanelGroup(id = "best", panels = 1, wattPeak = 1000.0, azimuth = 0.0, tilt = 35.0))
        val setup = SolarSetup(groups = groups, losses = losses)
        val sums = DoubleArray(groups.size)
        var hours = 0
        for (i in 0 until s.count) {
            if (s.ghi[i] <= SunData.MISSING + 1 || s.dhi[i] <= SunData.MISSING + 1 || s.dni[i] <= SunData.MISSING + 1) continue
            hours++
            Solar.groupEnergy(s, geo, i, setup).forEachIndexed { k, e -> sums[k] += e }
        }
        if (hours <= 24 * 30) return emptyList()
        val perYear = 8760.0 / hours
        val bestKWh = sums.last() * perYear
        return sides.indices.map { k ->
            val perKWp = dirIndex[k].sumOf { (g, share) -> sums[g] * share } * perYear
            val share = if (bestKWh > 0) perKWp / bestKWh else 0.0
            val rating = if (share >= 0.8) Rating.GOOD else if (share >= 0.65) Rating.OK else Rating.POOR
            Assessment(k, if (sun == null) null else perKWp * roof.panelWatt / 1000, share, rating)
        }
    }

    data class Suggestion(
        /** Indexes into roof.usable, in the order the groups use them. */
        val sides: List<Int>,
        /** Panels used on each of those sides. */
        val counts: List<Int>,
        val groups: List<PanelGroup>,
        /** kWh a year, when the sun is known. */
        val kWh: Double?,
        /** Every side worth using is in it. */
        val everyGoodSide: Boolean,
    ) {
        val panels: Int get() = groups.sumOf { it.panels }
        val kWp: Double get() = groups.sumOf { it.kWp }
    }

    /**
     * Panel groups for so many panels on each side (by side key): one group per way a side faces (two on a flat
     * roof), in the order of `roof.usable`. Counts above a side's room are cut to it. Same as iOS.
     */
    fun groups(roof: Roof, plan: Map<String, Int>, watt: Double? = null): List<PanelGroup> {
        val out = ArrayList<PanelGroup>()
        for (side in roof.usable) {
            val n = min(side.panels, max(0, plan[side.key] ?: 0))
            if (n <= 0) continue
            val dirs = directions(side)
            var left = n
            dirs.forEachIndexed { k, d ->
                val p = if (k == dirs.size - 1) left else floor(n * d.share).toInt()
                left -= p
                if (p > 0) out += PanelGroup(panels = p, wattPeak = watt ?: roof.panelWatt, azimuth = d.azimuth, tilt = Math.round(d.tilt).toDouble())
            }
        }
        return out
    }

    /** The suggestion as panels per side key. */
    fun plan(roof: Roof, s: Suggestion): Map<String, Int> {
        val out = HashMap<String, Int>()
        s.sides.zip(s.counts).forEach { (k, n) -> val key = roof.usable[k].key; out[key] = max(out[key] ?: 0, n) }
        return out
    }

    /** The fewest panels a suggestion asks for. */
    const val MIN_PANELS = 6

    /**
     * The sides worth panels, best first, until the panels make about your own use in a year: the last side gets only
     * the panels needed (at least [MIN_PANELS] in all). Since 2024 surplus is only sold at the spot price minus a fee,
     * so panels beyond your own use pay back slowest. At most four groups (the page's limit).
     */
    fun suggest(roof: Roof, rated: List<Assessment>, yearlyUse: Double?, own: OwnPanels = OwnPanels()): Suggestion? {
        val sides = roof.usable
        val worth = rated.filter { it.rating != Rating.POOR && own.on(sides[it.side]) == 0 }.sortedByDescending { it.share }
        if (worth.isEmpty()) return null
        val picked = mutableListOf<Int>()
        val counts = mutableListOf<Int>()
        val groups = mutableListOf<PanelGroup>()
        var kWh = 0.0
        var known = true
        var trimmed = false
        for (a in worth) {
            val side = sides[a.side]
            val dirs = directions(side)
            if (groups.size + dirs.size > 4) break
            val per = a.kWhPerPanel
            val use = yearlyUse
            var n = side.panels
            if (use != null && use > 0 && per != null && per > 0 && known) {
                if (picked.isNotEmpty() && kWh >= use) break
                val need = Math.ceil((use - kWh) / per).toInt()
                val have = groups.sumOf { it.panels }
                n = minOf(side.panels, maxOf(need, MIN_PANELS - have, 1))
                if (n < side.panels) trimmed = true
            }
            picked.add(a.side)
            counts.add(n)
            var left = n
            dirs.forEachIndexed { k, d ->
                val count = if (k == dirs.size - 1) left else Math.floor(n * d.share).toInt()
                left -= count
                if (count > 0) groups.add(PanelGroup(panels = count, wattPeak = roof.panelWatt, azimuth = d.azimuth, tilt = Math.rint(d.tilt)))
            }
            if (per != null) kWh += per * n else known = false
            if (trimmed) break
        }
        if (groups.isEmpty()) return null
        return Suggestion(picked, counts, groups, if (known) kWh else null, picked.size == worth.size && !trimmed)
    }
}
