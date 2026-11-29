package io.github.simbridge

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One saved call transcript: who it was with, when, and every finished caption line. */
data class Transcript(
    val file: File,
    val who: String,
    val number: String,
    val start: Long,
    val seconds: Long,
    val lines: List<Caption>,
)

/**
 * Saved call transcripts: one small JSON file per translated call in filesDir/transcripts, so
 * they can be read later. Only finished lines are kept (the live, still-changing ones are not).
 */
object Transcripts {
    private fun dir(ctx: Context) = File(ctx.filesDir, "transcripts").apply { mkdirs() }

    /** Saves a call's captions; nothing is written when no line was finished. Call from a worker thread. */
    fun save(ctx: Context, who: String, number: String, start: Long, lines: List<Caption>) {
        val done = lines.filter { it.id >= 0 && it.heard.isNotBlank() }
        if (done.isEmpty()) return
        val o = JSONObject().put("who", who).put("number", number).put("start", start)
            .put("seconds", ((System.currentTimeMillis() - start) / 1000).coerceAtLeast(0))
            .put("lines", JSONArray(done.map { c ->
                JSONObject().put("caller", c.fromCaller).put("heard", c.heard).put("translated", c.translated ?: "")
            }))
        runCatching { File(dir(ctx), "$start.json").writeText(o.toString()) }
            .onSuccess { Log.i("transcript: saved ${done.size} lines") }
            .onFailure { Log.w("transcript: not saved", it) }
    }

    /** All transcripts, newest first. */
    fun all(ctx: Context): List<Transcript> =
        dir(ctx).listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { load(it) }.sortedByDescending { it.start }

    fun load(f: File): Transcript? = runCatching {
        val o = JSONObject(f.readText())
        val a = o.getJSONArray("lines")
        Transcript(f, o.optString("who"), o.optString("number"), o.getLong("start"), o.optLong("seconds"),
            (0 until a.length()).map { i ->
                val l = a.getJSONObject(i)
                Caption(i.toLong(), l.optBoolean("caller"), l.optString("heard"), l.optString("translated").ifBlank { null })
            })
    }.getOrNull()

    fun delete(t: Transcript) { t.file.delete() }

    /** Plain text for copying or sharing. */
    fun text(t: Transcript, me: String, them: String): String = buildString {
        appendLine("${t.who} · ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(t.start))}")
        appendLine()
        t.lines.forEach { c ->
            append(if (c.fromCaller) them else me).append(": ").appendLine(c.heard)
            c.translated?.let { append("   → ").appendLine(it) }
        }
    }
}
