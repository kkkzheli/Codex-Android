package com.kkkzheli.codexandroid.chatgpt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatGptParsingTest {
    @Test
    fun parsesConversationListAndDropsArchived() {
        val raw = """
            {"items":[
              {"id":"c1","title":"写网易云乐评","update_time":"2026-12-25T02:59:31.108270Z","pinned_time":"2026-12-25T03:00:00Z","is_archived":false,"is_starred":true},
              {"id":"c2","title":"旧对话","update_time":"2026-12-20T01:00:00Z","is_archived":true,"is_starred":false},
              {"id":"c3","title":"New chat","update_time":"2026-12-26T04:38:47.704509Z","is_archived":false,"is_starred":false}
            ],"total":3,"limit":28,"offset":0}
        """.trimIndent()
        val items = ChatGptParsing.parseConversations(raw)
        assertEquals(listOf("c1", "c3"), items.map { it.id })
        assertEquals("写网易云乐评", items[0].title)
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
            {"title":"写网易云乐评","conversation_id":"conv-1","current_node":"n-assistant",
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
        assertEquals("写网易云乐评", detail.title)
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
    fun modelsPickerShowsSixAndAuto() {
        val raw = """
            {"default_model_slug":"auto",
             "categories":[
               {"category":"auto","human_category_name":"Auto","human_category_short_name":"","default_model":"auto","subscription_level":"free"},
               {"category":"gpt_6_reasoning_mini","human_category_name":"Thinking mini","human_category_short_name":"6 Thinking","default_model":"gpt-6-t-mini","subscription_level":"free"},
               {"category":"gpt_5_auto","human_category_name":"Instant","human_category_short_name":"6 Instant","default_model":"gpt-6","subscription_level":"free"}
             ]}
        """.trimIndent()
        val models = ChatGptParsing.parseModels(raw)
        assertEquals(listOf("auto" to "Auto", "gpt-6" to "6"), models.map { it.slug to it.label })
    }

    @Test
    fun modelsFallsBackWhenCatalogIsUnreadable() {
        val models = ChatGptParsing.parseModels("garbage")
        assertEquals(listOf("auto" to "Auto", "gpt-6" to "6"), models.map { it.slug to it.label })
    }
}
