// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.chatgpt

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChatGptAuthTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun readsTokensFromCodexAuthJson() {
        val file = File(tmp.root, "auth.json")
        file.writeText(
            """{"auth_mode":"chatgpt","OPENAI_API_KEY":null,"last_refresh":"2026-12-26T02:54:55Z",
               "tokens":{"id_token":"id","access_token":"access-123","refresh_token":"r","account_id":"acct-9"}}""",
        )
        val creds = ChatGptAuth(file).read()
        assertEquals("access-123", creds?.accessToken)
        assertEquals("acct-9", creds?.accountId)
    }

    @Test
    fun missingOrBrokenFileYieldsNull() {
        assertNull(ChatGptAuth(File(tmp.root, "nope.json")).read())
        val broken = File(tmp.root, "broken.json")
        broken.writeText("{not json")
        assertNull(ChatGptAuth(broken).read())
        val empty = File(tmp.root, "empty.json")
        empty.writeText("""{"tokens":{"access_token":""}}""")
        assertNull(ChatGptAuth(empty).read())
    }
}
