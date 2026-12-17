package app.ciel.haze.data.customization

enum class SyncAction { Pull, Push, Nothing }

object ProfileSyncRule {
    fun decide(dirty: Boolean, lastSyncedAt: Long, remoteUpdatedAt: Long?): SyncAction = when {
        remoteUpdatedAt == null || dirty -> SyncAction.Push
        remoteUpdatedAt > lastSyncedAt -> SyncAction.Pull
        else -> SyncAction.Nothing
    }

    fun forPush(remote: CustomizationProfile?, local: CustomizationProfile): CustomizationProfile =
        if (remote == null) local else local.copy(values = remote.values + local.values)
}
