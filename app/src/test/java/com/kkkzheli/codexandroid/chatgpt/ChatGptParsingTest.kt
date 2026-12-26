// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.chatgpt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatGptParsingTest {
    @Test
    fun parsesConversationListAndDropsArchived() {
        val raw = """
            {"items":[
              {"id":"c1","title":"示例对话标题","update_time":"2026-12-25T02:59:31.108270Z","pinned_time":"2026-12-25T03:00:00Z","is_archived":false,"is_starred":true},
              {"id":"c2","title":"旧对话","update_time":"2026-12-20T01:00:00Z","is_archived":true,"is_starred":false},
              {"id":"c3","title":"New chat","update_time":"2026-12-26T04:38:47.704509Z","is_archived":false,"is_starred":false}
            ],"total":3,"limit":28,"offset":0}
        """.trimIndent()
        val items = ChatGptParsing.parseConversations(raw)
        assertEquals(listOf("c1", "c3"), items.map { it.id })
        assertEquals("示例对话标题", items[0].title)
        assertEquals("2026-12-25T02:59:31.108270Z", items[0].updateTime)
        assertTrue(items[0].isStarred)
        assertEquals("2026-12-25T03:00:00Z", items[0].pinnedTime)
        assertEquals(null, items[1].pinnedTime)
    }

    @Test
    fun malformedConversationListYieldsEmpty() {
        assertTrue(ChatGptParsing.parseConversations("not json").isEmpty())
        assertTrue(ChatGptParsing.parseConversations("{}").isEmpty())
    }

    @Test
    fun detailWalksCurrentBranchAndSkipsToolNodes() {
        val raw = """
            {"title":"示例对话标题","conversation_id":"conv-1","current_node":"n-assistant",
             "mapping":{
               "root":{"id":"root","message":null,"parent":null,"children":["n-user"]},
               "n-user":{"id":"n-user","message":{"id":"n-user","author":{"role":"user"},"content":{"content_type":"text","parts":["帮我写个乐评"]},"status":"finished_successfully","recipient":"all"},"parent":"root","children":["n-tool","n-alt"]},
               "n-tool":{"id":"n-tool","message":{"id":"n-tool","author":{"role":"assistant"},"content":{"content_type":"code","text":"print(1)","parts":["print(1)"]},"status":"finished_successfully","recipient":"python"},"parent":"n-user","children":["n-assistant"]},
               "n-assistant":{"id":"n-assistant","message":{"id":"n-assistant","author":{"role":"assistant"},"content":{"content_type":"text","parts":["好的一版乐评"]},"status":"finished_successfully","recipient":"all"},"parent":"n-tool","children":[]},
               "n-alt":{"id":"n-alt","message":{"id":"n-alt","author":{"role":"assistant"},"content":{"content_type":"text","parts":["另一条分支"]},"status":"finished_successfully","recipient":"all"},"parent":"n-user","children":[]},
               "n-tool2":{"id":"n-tool2","message":{"id":"n-tool2","author":{"role":"tool"},"content":{"content_type":"execution_output","text":"1"},"status":"finished_successfully"},"parent":"n-assistant","children":[]}
             }}
        """.trimIndent()
        val detail = ChatGptParsing.parseConversationDetail(raw)
        assertEquals("conv-1", detail.id)
        assertEquals("示例对话标题", detail.title)
        assertEquals(listOf("user" to "帮我写个乐评", "assistant" to "好的一版乐评"), detail.messages.map { it.role to it.text })
    }

    @Test
    fun detailJoinsMultimodalStringPartsAndFencesCode() {
        val raw = """
            {"title":"t","conversation_id":"c","current_node":"n3",
             "mapping":{
               "n1":{"id":"n1","message":{"id":"n1","author":{"role":"user"},"content":{"content_type":"multimodal_text","parts":["看图","和文字",{"content_type":"image_asset_pointer"}]},"recipient":"all"},"parent":null,"children":["n2"]},
               "n2":{"id":"n2","message":{"id":"n2","author":{"role":"assistant"},"content":{"content_type":"code","text":"print(1)","parts":["print(1)"]},"recipient":"all"},"parent":"n1","children":["n3"]},
               "n3":{"id":"n3","message":{"id":"n3","author":{"role":"assistant"},"content":{"content_type":"text","parts":["完成"]},"recipient":"all"},"parent":"n2","children":[]}
             }}
        """.trimIndent()
        val detail = ChatGptParsing.parseConversationDetail(raw)
        assertEquals(listOf("看图和文字", "```\nprint(1)\n```", "完成"), detail.messages.map { it.text })
    }

    @Test
    fun modelsPickerShowsEveryServerCategoryWithServerNames() {
        val raw = """
            {"default_model_slug":"auto",
             "categories":[
               {"category":"auto","human_category_name":"Auto","human_category_short_name":"","default_model":"auto","subscription_level":"free"},
               {"category":"gpt_6_reasoning_mini","human_category_name":"Thinking mini","human_category_short_name":"6 Thinking","default_model":"gpt-6-t-mini","subscription_level":"plus"},
               {"category":"gpt_5_auto","human_category_name":"Instant","human_category_short_name":"6 Instant","default_model":"gpt-6","subscription_level":"free"},
               {"category":"o3","human_category_name":"o3","human_category_short_name":"o3","default_model":"o3","subscription_level":"pro"},
               {"category":"dup","human_category_name":"Dup","human_category_short_name":"6 Instant","default_model":"gpt-6","subscription_level":"free"}
             ]}
        """.trimIndent()
        val models = ChatGptParsing.parseModels(raw)
        assertEquals(
            listOf(
                "auto" to "Auto",
                "gpt-6" to "6 Instant",
                "gpt-6-t-mini" to "6 Thinking",
                "o3" to "o3",
            ),
            models.map { it.slug to it.label },
        )
    }

    @Test
    fun modelsWithUnknownCategoryFallBackToSlugLabel() {
        val raw = """
            {"categories":[
              {"category":"auto","default_model":"auto"},
              {"category":"mystery","human_category_short_name":"","default_model":"gpt-7-preview"}
            ]}
        """.trimIndent()
        val models = ChatGptParsing.parseModels(raw)
        assertEquals(listOf("auto" to "Auto", "gpt-7-preview" to "7"), models.map { it.slug to it.label })
    }

    @Test
    fun modelsFallsBackWhenCatalogIsUnreadable() {
        val models = ChatGptParsing.parseModels("garbage")
        assertEquals(listOf("auto" to "Auto", "gpt-6" to "6"), models.map { it.slug to it.label })
    }

    @Test
    fun detailAttachesThoughtsAndRecapToAssistantAnswer() {
        val raw = """
            {"title":"t","conversation_id":"c","current_node":"n-answer",
             "mapping":{
               "n1":{"id":"n1","message":{"id":"n1","author":{"role":"user"},"content":{"content_type":"text","parts":["算一下"]},"recipient":"all"},"parent":null,"children":["n-thought"]},
               "n-thought":{"id":"n-thought","message":{"id":"n-thought","author":{"role":"assistant"},"content":{"content_type":"thoughts","thoughts":[{"summary":"已搜索 17 个网站","content":"先查资料","chunks":[],"finished":true}]},"recipient":"all","status":"finished_successfully"},"parent":"n1","children":["n-recap"]},
               "n-recap":{"id":"n-recap","message":{"id":"n-recap","author":{"role":"assistant"},"content":{"content_type":"reasoning_recap","content":"思考了 7s"},"recipient":"all","status":"finished_successfully"},"parent":"n-thought","children":["n-answer"]},
               "n-answer":{"id":"n-answer","message":{"id":"n-answer","author":{"role":"assistant"},"content":{"content_type":"text","parts":["答案是 391"]},"recipient":"all","status":"finished_successfully"},"parent":"n-recap","children":[]}
             }}
        """.trimIndent()
        val detail = ChatGptParsing.parseConversationDetail(raw)
        assertEquals(2, detail.messages.size)
        val answer = detail.messages[1]
        assertEquals("assistant", answer.role)
        assertEquals("答案是 391", answer.text)
        assertEquals("思考了 7s", answer.thinkingSummary)
        assertEquals("先查资料", answer.thinkingContent)
    }

    @Test
    fun detailUsesThoughtSummaryWhenThereIsNoRecap() {
        val raw = """
            {"title":"t","conversation_id":"c","current_node":"n2",
             "mapping":{
               "n1":{"id":"n1","message":{"id":"n1","author":{"role":"user"},"content":{"content_type":"text","parts":["查"]},"recipient":"all"},"parent":null,"children":["nt"]},
               "nt":{"id":"nt","message":{"id":"nt","author":{"role":"assistant"},"content":{"content_type":"thoughts","thoughts":[{"summary":"已搜索 3 个网站","content":""}]},"recipient":"all"},"parent":"n1","children":["n2"]},
               "n2":{"id":"n2","message":{"id":"n2","author":{"role":"assistant"},"content":{"content_type":"text","parts":["结果"]},"recipient":"all"},"parent":"nt","children":[]}
             }}
        """.trimIndent()
        val answer = ChatGptParsing.parseConversationDetail(raw).messages.last()
        assertEquals("已搜索 3 个网站", answer.thinkingSummary)
        assertEquals(null, answer.thinkingContent)
    }

    @Test
    fun sseEmitsThinkingDeltaAndRecapBeforeAnswer() {
        val lines = listOf(
            """data: {"conversation_id":"c","message":{"id":"m1","author":{"role":"assistant"},"recipient":"all","status":"in_progress","content":{"content_type":"thoughts","thoughts":[{"summary":"正在分析","content":"分步推理"}]}}}""",
            "",
            """data: {"conversation_id":"c","message":{"id":"m1","author":{"role":"assistant"},"recipient":"all","status":"finished_successfully","content":{"content_type":"thoughts","thoughts":[{"summary":"已搜索 2 个网站","content":"分步推理完毕"}]}}}""",
            "",
            """data: {"conversation_id":"c","message":{"id":"m1","author":{"role":"assistant"},"recipient":"all","status":"finished_successfully","content":{"content_type":"reasoning_recap","content":"思考了 7s"}}}""",
            "",
            """data: {"conversation_id":"c","message":{"id":"m1","author":{"role":"assistant"},"recipient":"all","status":"finished_successfully","content":{"content_type":"text","parts":["答案"]}}}""",
            "",
            "data: [DONE]",
            "",
        )
        val events = ChatGptParsing.parseSseLines(lines.asSequence())
        assertEquals(5, events.size)
        val first = events[0] as ChatGptStreamEvent.ThinkingDelta
        assertEquals("正在分析", first.summary)
        assertEquals("分步推理", first.text)
        assertEquals(false, first.done)
        val second = events[1] as ChatGptStreamEvent.ThinkingDelta
        assertEquals("已搜索 2 个网站", second.summary)
        assertEquals(true, second.done)
        assertEquals(ChatGptStreamEvent.ThinkingRecap("思考了 7s"), events[2])
        assertEquals("答案", (events[3] as ChatGptStreamEvent.MessageDelta).text)
        assertEquals(ChatGptStreamEvent.Done, events[4])
    }
}
