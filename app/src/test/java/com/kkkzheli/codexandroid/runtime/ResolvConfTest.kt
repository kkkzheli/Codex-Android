// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import org.junit.Assert.assertEquals
import org.junit.Test

class ResolvConfTest {

    @Test
    fun keeps_only_valid_distinct_ipv4_servers() {
        val servers = ResolvConf.servers(
            listOf(" 192.0.2.1\n", "", "not-an-ip", "192.0.2.2", "192.0.2.1", "192.0.2.1 "),
        )

        assertEquals(listOf("192.0.2.1", "192.0.2.2"), servers)
    }

    @Test
    fun falls_back_when_no_valid_server_is_reported() {
        assertEquals(listOf("8.8.8.8", "1.1.1.1"), ResolvConf.servers(listOf("", "dhcp")))
        assertEquals(listOf("8.8.8.8", "1.1.1.1"), ResolvConf.servers(emptyList()))
    }

    @Test
    fun renders_nameserver_lines() {
        assertEquals(
            "nameserver 192.0.2.1\nnameserver 192.0.2.2\n",
            ResolvConf.render(listOf("192.0.2.1", "192.0.2.2")),
        )
    }
}
