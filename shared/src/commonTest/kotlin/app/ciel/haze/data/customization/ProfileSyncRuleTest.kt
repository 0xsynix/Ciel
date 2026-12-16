package app.ciel.haze.data.customization

import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileSyncRuleTest {
    @Test
    fun nothingStoredPushes() = assertEquals(SyncAction.Push, ProfileSyncRule.decide(dirty = false, lastSyncedAt = 0, remoteUpdatedAt = null))

    @Test
    fun newerRemotePulls() = assertEquals(SyncAction.Pull, ProfileSyncRule.decide(dirty = false, lastSyncedAt = 10, remoteUpdatedAt = 20))

    @Test
    fun firstSignInTakesTheAccountProfile() = assertEquals(SyncAction.Pull, ProfileSyncRule.decide(dirty = false, lastSyncedAt = 0, remoteUpdatedAt = 5))

    @Test
    fun pullSkipsWhenLocalIsNewer() = assertEquals(SyncAction.Push, ProfileSyncRule.decide(dirty = true, lastSyncedAt = 10, remoteUpdatedAt = 20))

    @Test
    fun inStepDoesNothing() = assertEquals(SyncAction.Nothing, ProfileSyncRule.decide(dirty = false, lastSyncedAt = 20, remoteUpdatedAt = 20))

    @Test
    fun pushKeepsOtherDevicesKeys() {
        val remote = CustomizationProfile(1, mapOf("tv_ui_scale" to JsonPrimitive(1.2f), "theme_mode" to JsonPrimitive("DARK")))
        val local = CustomizationProfile(1, mapOf("theme_mode" to JsonPrimitive("LIGHT")))
        assertEquals(
            mapOf("tv_ui_scale" to JsonPrimitive(1.2f), "theme_mode" to JsonPrimitive("LIGHT")),
            ProfileSyncRule.forPush(remote, local).values,
        )
        assertEquals(local, ProfileSyncRule.forPush(null, local))
    }
}
