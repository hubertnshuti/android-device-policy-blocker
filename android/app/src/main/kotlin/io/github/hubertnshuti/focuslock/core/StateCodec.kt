package io.github.hubertnshuti.focuslock.core

import org.json.JSONArray
import org.json.JSONObject

/** Versioned JSON encoding of [EnforcementState]. Unknown or corrupt input decodes to null. */
object StateCodec {

    private const val VERSION = 1

    fun encode(state: EnforcementState): String = JSONObject().apply {
        put("version", VERSION)
        state.session?.let { put("session", encodeSession(it)) }
        put("applied", JSONObject().apply {
            put("packages", JSONArray(state.applied.packages.toList()))
            put("restrictions", JSONArray(state.applied.restrictions.toList()))
            put("filtering", state.applied.filtering)
        })
        put("history", JSONArray(state.history.map { encodeRecord(it) }))
        state.lastReport?.let { report ->
            put("lastReport", JSONObject().apply {
                put("atWallMs", report.atWallMs)
                put("reason", report.reason)
                put("ok", report.ok)
                put("failures", JSONArray(report.failures))
            })
        }
    }.toString()

    fun decode(text: String): EnforcementState? = try {
        val root = JSONObject(text)
        if (root.optInt("version") != VERSION) null else {
            val applied = root.getJSONObject("applied")
            EnforcementState(
                session = root.optJSONObject("session")?.let { decodeSession(it) },
                applied = AppliedPolicy(
                    packages = applied.getJSONArray("packages").strings().toSet(),
                    restrictions = applied.getJSONArray("restrictions").strings().toSet(),
                    filtering = applied.getBoolean("filtering"),
                ),
                history = root.optJSONArray("history")?.let { array ->
                    (0 until array.length()).map { decodeRecord(array.getJSONObject(it)) }
                } ?: emptyList(),
                lastReport = root.optJSONObject("lastReport")?.let {
                    ReconcileReport(
                        atWallMs = it.getLong("atWallMs"),
                        reason = it.getString("reason"),
                        ok = it.getBoolean("ok"),
                        failures = it.getJSONArray("failures").strings(),
                    )
                },
            )
        }
    } catch (e: Exception) {
        null
    }

    private fun encodeSession(s: ActiveSession) = JSONObject().apply {
        put("id", s.id)
        put("startedAtWallMs", s.startedAtWallMs)
        put("plannedDurationMs", s.plannedDurationMs)
        put("packages", JSONArray(s.packages.toList()))
        put("domains", JSONArray(s.domains.toList()))
        put("bootCount", s.timing.bootCount)
        put("anchorElapsedMs", s.timing.anchorElapsedMs)
        put("anchorWallMs", s.timing.anchorWallMs)
        put("remainingAtAnchorMs", s.timing.remainingAtAnchorMs)
    }

    private fun decodeSession(o: JSONObject) = ActiveSession(
        id = o.getString("id"),
        startedAtWallMs = o.getLong("startedAtWallMs"),
        plannedDurationMs = o.getLong("plannedDurationMs"),
        packages = o.getJSONArray("packages").strings().toSet(),
        domains = o.getJSONArray("domains").strings().toSet(),
        timing = SessionTiming(
            bootCount = o.getInt("bootCount"),
            anchorElapsedMs = o.getLong("anchorElapsedMs"),
            anchorWallMs = o.getLong("anchorWallMs"),
            remainingAtAnchorMs = o.getLong("remainingAtAnchorMs"),
        ),
    )

    private fun encodeRecord(r: SessionRecord) = JSONObject().apply {
        put("id", r.id)
        put("startedAtWallMs", r.startedAtWallMs)
        put("endedAtWallMs", r.endedAtWallMs)
        put("plannedDurationMs", r.plannedDurationMs)
        put("packageCount", r.packageCount)
        put("domainCount", r.domainCount)
        put("outcome", r.outcome.name)
    }

    private fun decodeRecord(o: JSONObject) = SessionRecord(
        id = o.getString("id"),
        startedAtWallMs = o.getLong("startedAtWallMs"),
        endedAtWallMs = o.getLong("endedAtWallMs"),
        plannedDurationMs = o.getLong("plannedDurationMs"),
        packageCount = o.getInt("packageCount"),
        domainCount = o.getInt("domainCount"),
        outcome = SessionOutcome.valueOf(o.getString("outcome")),
    )

    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
}
