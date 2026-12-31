// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderModelFetcherTest {
    @Test
    fun models_endpoint_matches_each_vendor_base_url() {
        assertEquals(
            "https://api.anthropic.com/v1/models",
            ProviderModelFetcher.modelsEndpoint(ProviderFormat.ANTHROPIC, "https://api.anthropic.com"),
        )
        assertEquals(
            "https://api.anthropic.com/v1/models",
            ProviderModelFetcher.modelsEndpoint(ProviderFormat.ANTHROPIC, "https://api.anthropic.com/v1"),
        )
        assertEquals(
            "https://api.anthropic.com/v1/models",
            ProviderModelFetcher.modelsEndpoint(ProviderFormat.ANTHROPIC, "https://api.anthropic.com/v1/messages"),
        )
        assertEquals(
            "https://api.deepseek.com/models",
            ProviderModelFetcher.modelsEndpoint(ProviderFormat.RESPONSES, "https://api.deepseek.com/"),
        )
        assertEquals(
            "https://api.moonshot.cn/v1/models",
            ProviderModelFetcher.modelsEndpoint(ProviderFormat.RESPONSES, "https://api.moonshot.cn/v1"),
        )
        assertEquals(
            "https://open.bigmodel.cn/api/v1/models",
            ProviderModelFetcher.modelsEndpoint(ProviderFormat.RESPONSES, "https://open.bigmodel.cn/api/v1"),
        )
        assertEquals(
            "https://dashscope.aliyuncs.com/compatible-mode/v1/models",
            ProviderModelFetcher.modelsEndpoint(ProviderFormat.OPENAI_CHAT, "https://dashscope.aliyuncs.com/compatible-mode/v1"),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/openai/models",
            ProviderModelFetcher.modelsEndpoint(ProviderFormat.OPENAI_CHAT, "https://generativelanguage.googleapis.com/v1beta/openai"),
        )
        assertEquals(
            "https://api.example.test/v1/models",
            ProviderModelFetcher.modelsEndpoint(ProviderFormat.OPENAI_CHAT, "https://api.example.test/v1/chat/completions"),
        )
        assertEquals(
            "https://api.example.test/v1/models",
            ProviderModelFetcher.modelsEndpoint(ProviderFormat.RESPONSES, "https://api.example.test/v1/responses"),
        )
    }

    @Test
    fun headers_use_vendor_auth_conventions() {
        val anthropic = ProviderModelFetcher.headers(ProviderFormat.ANTHROPIC, "sk-ant")
        assertEquals("sk-ant", anthropic["x-api-key"])
        assertEquals("2023-06-01", anthropic["anthropic-version"])
        assertFalse(anthropic.containsKey("Authorization"))
        val openai = ProviderModelFetcher.headers(ProviderFormat.OPENAI_CHAT, "sk-openai")
        assertEquals("Bearer sk-openai", openai["Authorization"])
        assertFalse(openai.containsKey("x-api-key"))
        val responses = ProviderModelFetcher.headers(ProviderFormat.RESPONSES, "sk-ds")
        assertEquals("Bearer sk-ds", responses["Authorization"])
    }

    @Test
    fun parses_openai_anthropic_zhipu_and_dashscope_model_shapes() {
        val openai = ProviderModelFetcher.parseModels(
            ProviderFormat.RESPONSES,
            """{"object":"list","data":[{"id":"deepseek-flash","name":"DeepSeek-V4.1-Flash","context_window":1048576,"effort":{"supported_levels":["low","high","max"],"default_level":"high"}},{"id":"deepseek-v4-pro"}]}""",
        )
        assertEquals(listOf("deepseek-flash", "deepseek-v4-pro"), openai.map { it.id })
        assertEquals("DeepSeek-V4.1-Flash", openai[0].displayName)
        assertEquals(listOf("low", "high", "max"), openai[0].efforts)
        assertEquals("high", openai[0].defaultEffort)
        assertEquals(1048576, openai[0].contextWindow)

        val anthropic = ProviderModelFetcher.parseModels(
            ProviderFormat.ANTHROPIC,
            """{"data":[{"type":"model","id":"claude-opus-5-6","display_name":"Claude Opus 5.6"}],"has_more":false}""",
        )
        assertEquals("claude-opus-5-6", anthropic.single().id)
        assertEquals("Claude Opus 5.6", anthropic.single().displayName)

        val zhipu = ProviderModelFetcher.parseModels(
            ProviderFormat.RESPONSES,
            """{"models":[{"slug":"glm-5.4","context_window":200000},{"slug":"glm-5.3-flash"}]}""",
        )
        assertEquals(listOf("glm-5.4", "glm-5.3-flash"), zhipu.map { it.id })
        assertEquals(200000, zhipu[0].contextWindow)

        val dashscope = ProviderModelFetcher.parseModels(
            ProviderFormat.RESPONSES,
            """{"success":true,"output":{"total":2,"models":[{"model":"qwen3.8-max"},{"model":"text-embedding-v4"}]}}""",
        )
        assertEquals(listOf("qwen3.8-max", "text-embedding-v4"), dashscope.map { it.id })

        val gemini = ProviderModelFetcher.parseModels(
            ProviderFormat.OPENAI_CHAT,
            """{"data":[{"id":"models/gemini-3.5-flash"},{"id":"models/gemini-embedding-001"}]}""",
        )
        assertEquals(listOf("gemini-3.5-flash", "gemini-embedding-001"), gemini.map { it.id })
    }

    @Test
    fun parses_openrouter_modalities_and_keeps_only_text_outputs() {
        val models = ProviderModelFetcher.parseModels(
            ProviderFormat.OPENAI_CHAT,
            """{"data":[
                {"id":"anthropic/claude-opus-5-6","architecture":{"output_modalities":["text"]}},
                {"id":"google/gemini-3.5-flash","architecture":{"output_modalities":["text"]}},
                {"id":"black-forest-labs/flux","architecture":{"output_modalities":["image"]}},
                {"id":"openai/gpt-audio","architecture":{"output_modalities":["audio","text"]}},
                {"id":"qwen/qwen3-embedding-8b","architecture":{"output_modalities":["embeddings"]}}
            ]}""",
        )
        assertEquals(5, models.size)
        assertEquals(listOf("text"), models[0].outputModalities)
        assertEquals(listOf("image"), models[2].outputModalities)
        val selected = ProviderModelFetcher.selectForFill(models, emptyList(), emptyList()).map { it.id }
        assertEquals(listOf("anthropic/claude-opus-5-6", "google/gemini-3.5-flash"), selected)
    }

    @Test
    fun select_for_fill_filters_non_chat_and_prioritizes_template_then_existing() {
        val remote = listOf(
            "text-embedding-4",
            "gpt-image-2",
            "tts-2",
            "gpt-6.3-astra",
            "gpt-6-luna",
            "gpt-6.2-sol",
            "whisper-3",
            "o4-mini",
        ).map { RemoteModelInfo(it) }
        val selected = ProviderModelFetcher.selectForFill(
            remote = remote,
            existingIds = listOf("o4-mini", "gpt-6-luna"),
            templateIds = listOf("gpt-6.2-sol", "missing-model", "gpt-6-luna"),
            max = 4,
        ).map { it.id }
        assertEquals(listOf("gpt-6.2-sol", "gpt-6-luna", "o4-mini", "gpt-6.3-astra"), selected)
        assertTrue(ProviderModelFetcher.isChatModel(RemoteModelInfo("deepseek-flash")))
        assertFalse(ProviderModelFetcher.isChatModel(RemoteModelInfo("qwen3.8-embedding")))
        assertFalse(ProviderModelFetcher.isChatModel(RemoteModelInfo("qwen-image-edit")))
        assertFalse(ProviderModelFetcher.isChatModel(RemoteModelInfo("MiniMax-H3-Image")))
        assertFalse(ProviderModelFetcher.isChatModel(RemoteModelInfo("some/rerank-model")))
    }

    @Test
    fun anthropic_fetch_paginates_with_after_id_and_uses_limit() {
        val calls = mutableListOf<Pair<String, Map<String, String>>>()
        val responses = ArrayDeque(
            listOf(
                """{"data":[{"id":"claude-opus-5-6"},{"id":"claude-sonnet-5-6"}],"has_more":true,"last_id":"claude-sonnet-5-6"}""",
                """{"data":[{"id":"claude-haiku-5-5"}],"has_more":false,"last_id":"claude-haiku-5-5"}""",
            ),
        )
        val models = ProviderModelFetcher.fetchWith(
            format = ProviderFormat.ANTHROPIC,
            baseUrl = "https://api.anthropic.com",
            apiKey = "sk-ant",
        ) { url, headers ->
            calls += url to headers
            ModelFetchHttpResult(200, responses.removeFirst())
        }
        assertEquals(listOf("claude-opus-5-6", "claude-sonnet-5-6", "claude-haiku-5-5"), models.map { it.id })
        assertEquals(2, calls.size)
        assertEquals("https://api.anthropic.com/v1/models?limit=1000", calls[0].first)
        assertEquals("https://api.anthropic.com/v1/models?limit=1000&after_id=claude-sonnet-5-6", calls[1].first)
        assertEquals("sk-ant", calls[0].second["x-api-key"])
        assertEquals("2023-06-01", calls[0].second["anthropic-version"])
    }

    @Test
    fun merge_for_sync_keeps_existing_first_then_new_then_manual_only() {
        val remote = listOf(
            RemoteModelInfo("b"),
            RemoteModelInfo("a"),
            RemoteModelInfo("c"),
            RemoteModelInfo("text-embedding-3-large"),
        )
        assertEquals(
            listOf("a", "b", "c", "manual-only"),
            ProviderModelFetcher.mergeForSync(listOf("a", "manual-only"), remote),
        )
        assertEquals(
            listOf("x"),
            ProviderModelFetcher.mergeForSync(listOf("x"), emptyList(), max = 1),
        )
    }

    @Test
    fun invalid_json_and_error_redaction_are_safe() {
        val exception = runCatching {
            ProviderModelFetcher.fetchWith(ProviderFormat.RESPONSES, "https://api.deepseek.com", "k") { _, _ ->
                ModelFetchHttpResult(200, "<html>not json</html>")
            }
        }.exceptionOrNull()
        assertTrue(exception is ProviderModelFetchException)
        assertTrue(exception!!.message!!.contains("Invalid JSON"))
        assertEquals("request failed for ***", ProviderModelFetcher.redact("request failed for sk-secret-1234", "sk-secret-1234"))
        assertEquals("request failed", ProviderModelFetcher.redact("request failed", ""))
    }
}
