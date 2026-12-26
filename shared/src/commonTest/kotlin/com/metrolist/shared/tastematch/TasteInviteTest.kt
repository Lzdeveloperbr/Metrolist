package com.metrolist.shared.tastematch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Different versions of the app exchange these codes, so the format must stay readable. */
class TasteInviteTest {
    private val invite = TasteInvite("Alan", listOf("dQw4w9WgXcQ", "_-aZ09_-bYk", "kJQP7kiw5Fk"))
    private val code = "LANFYAECEC3DBNYBXKDBYYPK2AXOE77TJTU677ZWYTEEUB7XERMHELEGSA"

    @Test
    fun readsTheInviteInsideAMessage() {
        assertEquals(code, invite.encode())
        assertEquals(invite, TasteInvite.find("Abra o Lanfy e cole:\n\n$code\n\nAinda não tem o LANFY?"))
    }

    @Test
    fun rejectsACutInvite() {
        assertNull(TasteInvite.find(code.dropLast(4)))
        assertNull(TasteInvite.find(code.replaceFirst("LANFYA", "LANFYB")))
        assertNull(TasteInvite.find("Abra o LANFY"))
    }

    @Test
    fun leavesOutSongsWithoutAYouTubeId() {
        assertEquals(code, TasteInvite("Alan", listOf("local_123") + invite.songIds + "MPLYt_x").encode())
    }
}
