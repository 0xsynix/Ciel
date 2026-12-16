package app.ciel.haze.data.customization

enum class SyncAction { Pull, Push, Nothing }

/** When a device and the account's stored profile disagree, which way the profile moves. */
object ProfileSyncRule {
    /**
     * [dirty]: this device changed a setting since its last push. [lastSyncedAt]:
     * the server time of the copy this device last pulled or pushed, 0 if none.
     * Local edits are never overwritten by a pull; when two devices both edited,
     * the later push wins.
     */
    fun decide(dirty: Boolean, lastSyncedAt: Long, remoteUpdatedAt: Long?): SyncAction = when {
        remoteUpdatedAt == null || dirty -> SyncAction.Push
        remoteUpdatedAt > lastSyncedAt -> SyncAction.Pull
        else -> SyncAction.Nothing
    }

    /** A device exports only its own keys; keep the rest (another platform's) from the stored copy. */
    fun forPush(remote: CustomizationProfile?, local: CustomizationProfile): CustomizationProfile =
        if (remote == null) local else local.copy(values = remote.values + local.values)
}
