package dev.n88badge.app.badge

import dev.n88badge.app.data.OnBadge
import dev.n88badge.app.data.Playlist

/**
 * What "Badge aktualisieren" changes, worked out from the check marks: a checked playlist is meant to
 * be on the badge, an unchecked one not; the same for clips that another app put there.
 *
 * [send]: checked playlists that are new on the badge or changed since. [remove]: file names to delete,
 * of unchecked playlists that are on the badge and of unchecked other clips. [keptBytes]: the app's clips
 * that are on the badge and stay as they are, also older ones the user wants to keep. [freedBytes] counts only
 * clips whose size the app knows (its own); [freesUnknown] tells that other clips of unknown size go too.
 */
data class SyncPlan(
    val send: List<Playlist>,
    val remove: List<String>,
    val added: Int,
    val updated: Int,
    val removedOthers: Int,
    val keptBytes: Long,
    val needBytes: Long,
    val freedBytes: Long,
    val freesUnknown: Boolean,
) {
    val isEmpty: Boolean get() = send.isEmpty() && remove.isEmpty()

    /** Bytes left after the plan, from the last known free space; negative when it does not fit. */
    fun freeAfter(freeKib: Long): Long = freeKib * 1024 + freedBytes - needBytes - BadgeManager.RESERVE_KIB * 1024

    /**
     * How much of the room for playlists is taken after the plan, 0 to 1: what is free now plus what the
     * app's own clips take. Clips of other apps have no known size and count for neither side.
     */
    fun share(freeKib: Long): Float = shareOf(keptBytes + needBytes, freeAfter(freeKib))

    companion object {
        /** [used] bytes next to [free] ones as a share; 1 when nothing is left. */
        fun shareOf(used: Long, free: Long): Float = if (used <= 0) 0f else if (free <= 0) 1f else used.toFloat() / (used + free)

        /**
         * [wanted]: ids of checked playlists. [badgeFiles]: clips on the badge as last read. [keep]: other
         * clips (not made by this app) that stay checked.
         */
        fun of(playlists: List<Playlist>, wanted: Set<Long>, badgeFiles: List<String>, keep: Set<String>): SyncPlan {
            val own = playlists.mapNotNull { it.entity.badgeFileName }.toSet()
            val send = playlists.filter { it.id in wanted && it.items.isNotEmpty() && it.onBadge != OnBadge.CURRENT && !it.keepsClip }
            val unchecked = playlists.filter { it.id !in wanted && it.entity.badgeFileName != null }
            val others = badgeFiles.filter { it !in own && it !in keep }
            // a changed playlist replaces its older clip, so that space comes back as well
            val replaced = send.filter { it.onBadge == OnBadge.CHANGED }
            return SyncPlan(
                send = send,
                remove = unchecked.mapNotNull { it.entity.badgeFileName } + others,
                added = send.count { it.onBadge == OnBadge.NO },
                updated = replaced.size,
                removedOthers = others.size,
                keptBytes = playlists.filter { it.id in wanted && (it.onBadge == OnBadge.CURRENT || it.keepsClip) }.sumOf { it.entity.clipBytes ?: 0 },
                needBytes = send.sumOf { it.estimatedBytes },
                freedBytes = (unchecked + replaced).sumOf { it.entity.clipBytes ?: 0 },
                freesUnknown = others.isNotEmpty(),
            )
        }

        /** Checked to begin with: what is on the badge now. */
        fun onBadgeNow(playlists: List<Playlist>): Set<Long> = playlists.filter { it.entity.badgeFileName != null }.map { it.id }.toSet()
    }
}
