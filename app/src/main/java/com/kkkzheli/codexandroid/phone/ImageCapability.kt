// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.providers.ModelProviders
import org.json.JSONObject

/**
 * Image generation through the ChatGPT-hosted GPT Image 2.6 pipeline is only offered when the
 * currently selected text model/provider can drive it (OpenAI GPT models). Custom text-only
 * providers such as DeepSeek cannot, so the bridge refuses early with a clear hint instead of
 * silently answering with plain text.
 */
data class ImageCapability(
    val supported: Boolean,
    val provider: String,
    val model: String,
    val reason: String?,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("ok", true)
        .put("supported", supported)
        .put("provider", provider)
        .put("model", model)
        .put("reason", reason ?: JSONObject.NULL)

    companion object {
        fun evaluate(provider: String, model: String?): ImageCapability {
            val normalizedProvider = provider.trim().lowercase()
            val modelId = model?.trim().orEmpty()
            val normalizedModel = modelId.lowercase()
            val isOpenAi = normalizedProvider.isEmpty() || normalizedProvider == ModelProviders.OPENAI
            val looksLikeGpt = normalizedModel.isEmpty() || normalizedModel.startsWith("gpt-") || normalizedModel.startsWith("o1") || normalizedModel.startsWith("o3") || normalizedModel.startsWith("o4")
            return when {
                !isOpenAi -> ImageCapability(
                    supported = false,
                    provider = normalizedProvider,
                    model = modelId,
                    reason = L10n.t(
                        "当前模型来源「$provider」不支持 GPT 生图，请在模型菜单把模型来源切换为 OpenAI 并选择 GPT 模型后再试。",
                        "目前模型來源「$provider」不支援 GPT 生圖，請在模型選單把模型來源切換為 OpenAI 並選擇 GPT 模型後再試。",
                        "The current model source \"$provider\" does not support GPT image generation. Switch the model source to OpenAI and pick a GPT model, then try again.",
                    ),
                )
                !looksLikeGpt -> ImageCapability(
                    supported = false,
                    provider = normalizedProvider.ifEmpty { ModelProviders.OPENAI },
                    model = modelId,
                    reason = L10n.t(
                        "当前模型「$modelId」不具备生图能力，请切换到 GPT 模型（例如 gpt-6-luna）后再试。",
                        "目前模型「$modelId」不具備生圖能力，請切換到 GPT 模型（例如 gpt-6-luna）後再試。",
                        "The current model \"$modelId\" cannot generate images. Switch to a GPT model (for example gpt-6-luna) and try again.",
                    ),
                )
                else -> ImageCapability(
                    supported = true,
                    provider = normalizedProvider.ifEmpty { ModelProviders.OPENAI },
                    model = modelId,
                    reason = null,
                )
            }
        }
    }
}
