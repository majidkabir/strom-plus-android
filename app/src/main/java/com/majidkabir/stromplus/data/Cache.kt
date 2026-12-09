package com.majidkabir.stromplus.data

import android.content.Context
import com.majidkabir.stromplus.core.Slot
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/** Series of numbers per slot, kept as small binary files in the app's own storage. */
class Cache(context: Context) {
    private val folder = File(context.filesDir, "cache").apply { mkdirs() }

    fun loadSeries(name: String): Map<Slot, Double> {
        val f = File(folder, "$name.bin")
        if (!f.exists()) return emptyMap()
        return runCatching {
            DataInputStream(f.inputStream().buffered()).use { input ->
                val n = input.readInt()
                HashMap<Slot, Double>(n * 2).apply { repeat(n) { put(input.readInt(), input.readDouble()) } }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveSeries(series: Map<Slot, Double>, name: String) {
        val tmp = File(folder, "$name.tmp")
        DataOutputStream(tmp.outputStream().buffered()).use { out ->
            out.writeInt(series.size)
            for (k in series.keys.sorted()) {
                out.writeInt(k)
                out.writeDouble(series.getValue(k))
            }
        }
        tmp.renameTo(File(folder, "$name.bin"))
    }

    fun loadText(name: String): String? = File(folder, name).takeIf { it.exists() }?.readText()
    fun saveText(text: String, name: String) = File(folder, name).writeText(text)
    fun remove(name: String) {
        File(folder, name).delete()
        File(folder, "$name.bin").delete()
    }
}
