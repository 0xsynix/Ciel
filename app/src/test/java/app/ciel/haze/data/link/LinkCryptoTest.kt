// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.data.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LinkCryptoTest {
    @Test fun bothSidesDeriveTheSameKeyOnlyWithTheSameCode() {
        val (phone, phonePublic) = LinkCrypto.newKeyPair()
        val (tv, tvPublic) = LinkCrypto.newKeyPair()
        val onPhone = LinkCrypto.sharedKey(phone, tvPublic, "123456", listOf("phone", "tv"))
        val onTv = LinkCrypto.sharedKey(tv, phonePublic, "123456", listOf("tv", "phone"))
        assertNotNull(onPhone)
        assertEquals(onPhone, onTv)
        assertNotEquals(onPhone, LinkCrypto.sharedKey(tv, phonePublic, "654321", listOf("tv", "phone")))
    }
}
