package io.github.hubertnshuti.focuslock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainRulesTest {

    @Test
    fun `plain domains are lowercased and trimmed`() {
        assertEquals("youtube.com", DomainRules.normalize("  YouTube.COM. "))
    }

    @Test
    fun `urls are reduced to their host`() {
        assertEquals("www.youtube.com", DomainRules.normalize("https://www.youtube.com/watch?v=abc"))
        assertEquals("reddit.com", DomainRules.normalize("http://user@reddit.com:443/r/all"))
    }

    @Test
    fun `wildcard prefix is kept`() {
        assertEquals("*.example.com", DomainRules.normalize("*.Example.com"))
    }

    @Test
    fun `invalid input is rejected`() {
        assertNull(DomainRules.normalize(""))
        assertNull(DomainRules.normalize("localhost"))
        assertNull(DomainRules.normalize("bad_domain.com"))
        assertNull(DomainRules.normalize("-start.com"))
        assertNull(DomainRules.normalize("a..b.com"))
        assertNull(DomainRules.normalize("*.com"))
    }

    @Test
    fun `plain rule blocks the domain and all subdomains`() {
        val matcher = DomainMatcher(listOf("youtube.com"))
        assertTrue(matcher.isBlocked("youtube.com"))
        assertTrue(matcher.isBlocked("www.youtube.com"))
        assertTrue(matcher.isBlocked("m.music.YOUTUBE.com."))
    }

    @Test
    fun `look-alike domains are not blocked`() {
        val matcher = DomainMatcher(listOf("youtube.com"))
        assertFalse(matcher.isBlocked("notyoutube.com"))
        assertFalse(matcher.isBlocked("youtube.com.evil.net"))
        assertFalse(matcher.isBlocked("com"))
    }

    @Test
    fun `wildcard rule blocks subdomains only`() {
        val matcher = DomainMatcher(listOf("*.example.com"))
        assertTrue(matcher.isBlocked("www.example.com"))
        assertTrue(matcher.isBlocked("a.b.example.com"))
        assertFalse(matcher.isBlocked("example.com"))
    }

    @Test
    fun `several rules work together`() {
        val matcher = DomainMatcher(listOf("x.com", "instagram.com", "tiktok.com", "not a domain"))
        assertTrue(matcher.isBlocked("api.x.com"))
        assertTrue(matcher.isBlocked("instagram.com"))
        assertFalse(matcher.isBlocked("wikipedia.org"))
        assertFalse(matcher.isEmpty)
    }

    @Test
    fun `empty matcher blocks nothing`() {
        val matcher = DomainMatcher(emptyList())
        assertTrue(matcher.isEmpty)
        assertFalse(matcher.isBlocked("youtube.com"))
        assertFalse(matcher.isBlocked(""))
    }
}
