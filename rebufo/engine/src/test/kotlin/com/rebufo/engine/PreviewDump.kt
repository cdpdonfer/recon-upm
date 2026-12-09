package com.rebufo.engine

import java.io.File
import kotlin.test.Test

/** Vuelca la geometría de cada circuito a build/preview para revisarla visualmente. */
class PreviewDump {
    @Test
    fun dump() {
        val dir = File("build/preview").apply { mkdirs() }
        for (c in Circuits.ALL) {
            val t = Circuits.track(c.id)
            val sb = StringBuilder("{\"name\":\"${c.name}\",\"cells\":[")
            for (s in 0 until t.n) for (l in 0 until Track.LANES) {
                val poly = t.cellPolygon(s, l).joinToString(",") { "%.1f".format(java.util.Locale.ROOT, it) }
                val corner = t.cornerAt(s)
                sb.append("{\"s\":$s,\"l\":$l,\"c\":${corner?.id ?: -1},\"st\":${corner?.stops ?: 0},\"p\":[$poly]},")
            }
            sb.setLength(sb.length - 1)
            sb.append("],\"corners\":[")
            sb.append(t.corners.joinToString(",") { "{\"n\":\"${it.name}\",\"a\":${it.start},\"b\":${it.end},\"st\":${it.stops},\"len\":${it.length(t.n)}}" })
            sb.append("]}")
            File(dir, "${c.id}.json").writeText(sb.toString())
        }
    }
}
