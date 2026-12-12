package com.v2ray.ang.handler

import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ProfileReplacementTest {

    @Test
    fun `prefers a full match over a remarks-only match`() {
        val profiles = linkedMapOf(
            "remarks" to profile(remarks = "selected", server = "other"),
            "full" to profile(remarks = "selected", server = "host", port = "443", password = "secret"),
        )

        val result = ProfileReplacement.findSelectedReplacement(
            profiles = profiles,
            currentSelection = "old",
            selectedProfile = profile(
                remarks = " selected ",
                server = "HOST",
                port = "443",
                password = "secret",
            ),
        )

        assertEquals("full", result)
    }

    @Test
    fun `uses a remarks match when no full match exists`() {
        val profiles = linkedMapOf(
            "other" to profile(remarks = "other", server = "host"),
            "remarks" to profile(remarks = "selected", server = "other"),
        )

        val result = ProfileReplacement.findSelectedReplacement(
            profiles = profiles,
            currentSelection = "old",
            selectedProfile = profile(remarks = "selected", server = "host"),
        )

        assertEquals("remarks", result)
    }

    @Test
    fun `matches endpoint and password when remarks are unavailable`() {
        val profiles = linkedMapOf(
            "endpoint" to profile(server = "host", port = "443", password = "secret"),
            "other" to profile(server = "other", port = "443", password = "secret"),
        )

        val result = ProfileReplacement.findSelectedReplacement(
            profiles = profiles,
            currentSelection = "old",
            selectedProfile = profile(server = "HOST", port = "443", password = "secret"),
        )

        assertEquals("endpoint", result)
    }

    @Test
    fun `falls back to the first replacement profile`() {
        val profiles = linkedMapOf(
            "first" to profile(server = "first"),
            "second" to profile(server = "second"),
        )

        val result = ProfileReplacement.findSelectedReplacement(
            profiles = profiles,
            currentSelection = "old",
            selectedProfile = profile(server = "unmatched"),
        )

        assertEquals("first", result)
    }

    @Test
    fun `selects the first profile when there is no current selection`() {
        val result = ProfileReplacement.findSelectedReplacement(
            profiles = linkedMapOf(
                "first" to profile(server = "first"),
                "second" to profile(server = "second"),
            ),
            currentSelection = null,
            selectedProfile = null,
        )

        assertEquals("first", result)
    }

    @Test
    fun `keeps an existing selection when it is outside the replaced group`() {
        val result = ProfileReplacement.findSelectedReplacement(
            profiles = mapOf("candidate" to profile(server = "host")),
            currentSelection = "other-group",
            selectedProfile = null,
        )

        assertNull(result)
    }

    @Test
    fun `removes only unreferenced superseded payloads`() {
        val result = ProfileReplacement.findRemovablePayloads(
            replacedServers = listOf("orphan", "selected", "replacement", "cross-group"),
            replacementServers = setOf("replacement"),
            protectedServer = "selected",
            serversReferencedByOtherGroups = setOf("cross-group"),
        )

        assertEquals(setOf("orphan"), result)
    }

    @Test
    fun `keeps all payloads when another group index is unreadable`() {
        val result = ProfileReplacement.findRemovablePayloads(
            replacedServers = listOf("candidate"),
            replacementServers = emptySet(),
            protectedServer = null,
            serversReferencedByOtherGroups = null,
        )

        assertEquals(emptySet<String>(), result)
    }

    @Test
    fun `hand-added copies of incoming servers are found, other kept servers are not`() {
        val kept = linkedMapOf(
            // Copy of a sub server; the name (traffic) and Reality shortId changed since.
            "copy" to profile(remarks = "DE-12GB", server = "a.host", port = "443", password = "p")
                .apply { sailaManual = true; shortId = "ab" },
            // Really hand-added: another port.
            "own" to profile(remarks = "DE-12GB", server = "a.host", port = "8443", password = "p")
                .apply { sailaManual = true },
            "group" to ProfileItem.create(EConfigType.POLICYGROUP).apply { sailaManual = true },
        )
        val incoming = listOf(
            profile(remarks = "DE-11GB", server = "a.host", port = "443", password = "p")
                .apply { shortId = "cd"; subscriptionId = "sub"; addedTime = 5L },
            ProfileItem.create(EConfigType.POLICYGROUP),
        )

        assertEquals(setOf("copy"), ProfileReplacement.findCopiesOfIncoming(kept, incoming))
    }

    @Test
    fun `custom configs on one address count as copies only with the same name`() {
        val kept = linkedMapOf(
            "sameName" to custom("XDRIVE TR").apply { sailaManual = true },
            "otherName" to custom("MASQUE TR").apply { sailaManual = true },
        )

        val result = ProfileReplacement.findCopiesOfIncoming(kept, listOf(custom("XDRIVE TR")))

        assertEquals(setOf("sameName"), result)
    }

    @Test
    fun `nothing is found without incoming servers`() {
        val kept = mapOf("own" to profile(server = "h", port = "1").apply { sailaManual = true })

        assertEquals(emptySet<String>(), ProfileReplacement.findCopiesOfIncoming(kept, emptyList()))
    }

    private fun custom(remarks: String) = ProfileItem.create(EConfigType.CUSTOM).apply {
        this.remarks = remarks
        server = "tr.host"
        serverPort = "443"
    }

    private fun profile(
        remarks: String = "",
        server: String = "",
        port: String = "",
        password: String = "",
    ) = ProfileItem.create(EConfigType.VMESS).apply {
        this.remarks = remarks
        this.server = server
        this.serverPort = port
        this.password = password
    }
}
