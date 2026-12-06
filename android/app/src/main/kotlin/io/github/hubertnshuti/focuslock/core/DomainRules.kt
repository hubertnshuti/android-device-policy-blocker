package io.github.hubertnshuti.focuslock.core

/**
 * Domain rule syntax:
 *  - `example.com`   blocks example.com and every subdomain (www.example.com, m.example.com, ...).
 *  - `*.example.com` blocks subdomains only; example.com itself stays reachable.
 *
 * Rules are case-insensitive. Schemes, paths, ports and a trailing dot are stripped, so pasting
 * `https://www.YouTube.com/watch?v=1` gives `www.youtube.com`.
 */
object DomainRules {

    private const val MAX_DOMAIN_LENGTH = 253
    private val labelPattern = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$")

    /** Returns the canonical form of [input], or null if it is not a valid rule. */
    fun normalize(input: String): String? {
        var value = input.trim().lowercase()
        if (value.isEmpty()) return null
        value = value.substringAfter("://")
        value = value.substringBefore('/').substringBefore('?').substringBefore('#')
        value = value.substringAfterLast('@')
        if (value.count { it == ':' } == 1) value = value.substringBefore(':')
        value = value.trimEnd('.')
        val wildcard = value.startsWith("*.")
        val host = if (wildcard) value.removePrefix("*.") else value
        if (host.length > MAX_DOMAIN_LENGTH || !host.contains('.')) return null
        if (!host.split('.').all { labelPattern.matches(it) }) return null
        return if (wildcard) "*.$host" else host
    }
}

/** Fast matcher for DNS names against a set of normalized rules. Thread-safe once built. */
class DomainMatcher(rules: Collection<String>) {

    private val withSubdomains: Set<String>
    private val subdomainsOnly: Set<String>

    init {
        val normalized = rules.mapNotNull { DomainRules.normalize(it) }
        subdomainsOnly = normalized.filter { it.startsWith("*.") }.map { it.removePrefix("*.") }.toSet()
        withSubdomains = normalized.filterNot { it.startsWith("*.") }.toSet()
    }

    val isEmpty: Boolean get() = withSubdomains.isEmpty() && subdomainsOnly.isEmpty()

    fun isBlocked(name: String): Boolean {
        val host = name.trim().trimEnd('.').lowercase()
        if (host.isEmpty()) return false
        var suffix = host
        var isSelf = true
        while (true) {
            if (suffix in withSubdomains) return true
            if (!isSelf && suffix in subdomainsOnly) return true
            val dot = suffix.indexOf('.')
            if (dot < 0) return false
            suffix = suffix.substring(dot + 1)
            isSelf = false
        }
    }
}
