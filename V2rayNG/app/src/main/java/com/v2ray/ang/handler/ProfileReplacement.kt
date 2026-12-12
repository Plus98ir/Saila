package com.v2ray.ang.handler

import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.extension.isGroupType

internal object ProfileReplacement {

    /**
     * Finds the profile that should become selected after publishing a replacement batch.
     * The first profile becomes selected when the store has no current selection.
     */
    fun findSelectedReplacement(
        profiles: Map<String, ProfileItem>,
        currentSelection: String?,
        selectedProfile: ProfileItem?,
    ): String? {
        if (profiles.isEmpty()) return null
        if (currentSelection.isNullOrBlank()) return profiles.keys.first()
        if (selectedProfile == null) return null

        if (selectedProfile.remarks.isNotBlank()) {
            profiles.entries.firstOrNull { (_, candidate) ->
                isSameText(candidate.remarks, selectedProfile.remarks) &&
                        isSameText(candidate.server, selectedProfile.server) &&
                        isSameText(candidate.serverPort, selectedProfile.serverPort) &&
                        isSameText(candidate.password, selectedProfile.password)
            }?.key?.let { return it }

            profiles.entries.firstOrNull { (_, candidate) ->
                isSameText(candidate.remarks, selectedProfile.remarks)
            }?.key?.let { return it }
        }

        profiles.entries.firstOrNull { (_, candidate) ->
            isSameText(candidate.server, selectedProfile.server) &&
                    isSameText(candidate.serverPort, selectedProfile.serverPort) &&
                    isSameText(candidate.password, selectedProfile.password)
        }?.key?.let { return it }

        profiles.entries.firstOrNull { (_, candidate) ->
            isSameText(candidate.server, selectedProfile.server) &&
                    isSameText(candidate.serverPort, selectedProfile.serverPort)
        }?.key?.let { return it }

        profiles.entries.firstOrNull { (_, candidate) ->
            isSameText(candidate.server, selectedProfile.server)
        }?.key?.let { return it }

        return profiles.keys.firstOrNull()
    }

    /**
     * Finds replaced payloads that are safe to remove.
     *
     * A null cross-group reference set means that at least one raw group index could not
     * be read. In that case deletion fails closed.
     */
    fun findRemovablePayloads(
        replacedServers: Collection<String>,
        replacementServers: Set<String>,
        protectedServer: String?,
        serversReferencedByOtherGroups: Set<String>?,
    ): Set<String> {
        if (serversReferencedByOtherGroups == null) return emptySet()

        return replacedServers.filterTo(linkedSetOf()) { guid ->
            guid != protectedServer &&
                    guid !in replacementServers &&
                    guid !in serversReferencedByOtherGroups
        }
    }

    /**
     * Saila: hand-added servers a subscription update keeps that are only copies of a server the
     * update brings again. Builds up to 0.1.9-b4 could flag subscription servers as hand-added,
     * so every later update kept them and the group kept growing (Sadeq, 2026-12-12: 45 configs
     * became 70); dropping the copies cleans such a group on its next update.
     *
     * The name (panels put the remaining traffic in it) and the Reality shortId (3X-UI picks one
     * per request) are ignored. A custom config keeps its name in the comparison: its profile only
     * holds the address, and two different custom configs often share it.
     *
     * @return GUIDs of [kept] that copy one of [incoming].
     */
    fun findCopiesOfIncoming(
        kept: Map<String, ProfileItem>,
        incoming: Collection<ProfileItem>,
    ): Set<String> {
        val incomingKeys = incoming.mapTo(HashSet(), ::sameServerKey)
        return kept.filter { (_, profile) ->
            !profile.configType.isGroupType() && sameServerKey(profile) in incomingKeys
        }.keys.toCollection(linkedSetOf())
    }

    private fun sameServerKey(profile: ProfileItem): ProfileItem =
        profile.copy(
            subscriptionId = "",
            addedTime = 0L,
            remarks = if (profile.configType == EConfigType.CUSTOM) profile.remarks.trim() else "",
            description = null,
            sailaManual = false,
            shortId = null,
        )

    private fun isSameText(left: String?, right: String?): Boolean {
        if (left.isNullOrBlank() || right.isNullOrBlank()) return false
        return left.trim().equals(right.trim(), ignoreCase = true)
    }
}
