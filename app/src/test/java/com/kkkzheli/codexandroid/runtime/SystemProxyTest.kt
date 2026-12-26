// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SystemProxyTest {

    @Test
    fun builds_http_proxy_url_from_host_and_port() {
        assertEquals("http://192.0.2.10:8080", SystemProxy.proxyUrl("192.0.2.10", 8080))
        assertEquals("http://127.0.0.1:8081", SystemProxy.proxyUrl(" 127.0.0.1 ", 8081))
    }

    @Test
    fun returns_null_when_host_missing_or_port_invalid() {
        assertNull(SystemProxy.proxyUrl(null, 8080))
        assertNull(SystemProxy.proxyUrl("   ", 8080))
        assertNull(SystemProxy.proxyUrl("192.0.2.10", 0))
        assertNull(SystemProxy.proxyUrl("192.0.2.10", -1))
    }
}
