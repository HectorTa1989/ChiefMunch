package com.hectorta.chiefmunch.models

import androidx.annotation.StringRes
import com.hectorta.chiefmunch.R
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Enumeration of all AI providers supported by ChiefMunch.
 * Each provider exposes a base URL and a list of vision-capable models.
 * The actual HTTP calls are made by the appropriate client in services/ai/.
 */
@Serializable
enum class AIProvider {
    @SerialName("Google Gemini")   GEMINI,
    @SerialName("OpenAI")          OPENAI,
    @SerialName("Anthropic Claude") ANTHROPIC,
    @SerialName("xAI Grok")        XAI,
    @SerialName("OpenRouter")      OPENROUTER,
    @SerialName("Together AI")     TOGETHER_AI,
    @SerialName("Groq")            GROQ,
    @SerialName("Hugging Face")    HUGGING_FACE,
    @SerialName("Fireworks AI")    FIREWORKS,
    @SerialName("DeepInfra")       DEEP_INFRA,
    @SerialName("Mistral")         MISTRAL,
    @SerialName("Ollama (Local)")  OLLAMA,
    @SerialName("Custom (OpenAI-compatible)") CUSTOM_OPENAI;

    val apiKeyName: String get() = when (this) {
        GEMINI        -> "Google Gemini"
        OPENAI        -> "OpenAI"
        ANTHROPIC     -> "Anthropic Claude"
        XAI           -> "xAI Grok"
        OPENROUTER    -> "OpenRouter"
        TOGETHER_AI   -> "Together AI"
        GROQ          -> "Groq"
        HUGGING_FACE  -> "Hugging Face"
        FIREWORKS     -> "Fireworks AI"
        DEEP_INFRA    -> "DeepInfra"
        MISTRAL       -> "Mistral"
        OLLAMA        -> "Ollama (Local)"
        CUSTOM_OPENAI -> "Custom (OpenAI-compatible)"
    }

    @get:StringRes
    val displayNameRes: Int get() = when (this) {
        GEMINI       -> R.string.ai_provider_gemini
        OPENAI       -> R.string.ai_provider_openai
        ANTHROPIC    -> R.string.ai_provider_anthropic
        XAI          -> R.string.ai_provider_xai
        OPENROUTER   -> R.string.ai_provider_openrouter
        TOGETHER_AI  -> R.string.ai_provider_together
        GROQ         -> R.string.ai_provider_groq
        HUGGING_FACE -> R.string.ai_provider_huggingface
        FIREWORKS    -> R.string.ai_provider_fireworks
        DEEP_INFRA   -> R.string.ai_provider_deepinfra
        MISTRAL      -> R.string.ai_provider_mistral
        OLLAMA       -> R.string.ai_provider_ollama
        CUSTOM_OPENAI -> R.string.ai_provider_custom
    }

    val baseUrl: String get() = when (this) {
        GEMINI        -> "https://generativelanguage.googleapis.com/v1beta"
        OPENAI        -> "https://api.openai.com/v1"
        ANTHROPIC     -> "https://api.anthropic.com/v1"
        XAI           -> "https://api.x.ai/v1"
        OPENROUTER    -> "https://openrouter.ai/api/v1"
        TOGETHER_AI   -> "https://api.together.xyz/v1"
        GROQ          -> "https://api.groq.com/openai/v1"
        HUGGING_FACE  -> "https://router.huggingface.co/v1"
        FIREWORKS     -> "https://api.fireworks.ai/inference/v1"
        DEEP_INFRA    -> "https://api.deepinfra.com/v1/openai"
        MISTRAL       -> "https://api.mistral.ai/v1"
        OLLAMA        -> "http://localhost:11434/v1"
        CUSTOM_OPENAI -> ""
    }

    /** Models that accept image input and return structured text (vision-capable). */
    val models: List<String> get() = when (this) {
        GEMINI -> listOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash"
        )
        OPENAI -> listOf(
            "gpt-4o",
            "gpt-4o-mini",
            "gpt-4.1",
            "gpt-4.1-mini"
        )
        ANTHROPIC -> listOf(
            "claude-sonnet-4-6",
            "claude-opus-4-7",
            "claude-haiku-4-5"
        )
        XAI -> listOf("grok-2-vision-1212", "grok-vision-beta")
        OPENROUTER -> listOf(
            "google/gemini-2.5-flash",
            "openai/gpt-4o",
            "anthropic/claude-sonnet-4-6",
            "meta-llama/llama-3.2-11b-vision-instruct"
        )
        TOGETHER_AI -> listOf(
            "meta-llama/Llama-3.2-11B-Vision-Instruct-Turbo",
            "meta-llama/Llama-3.2-90B-Vision-Instruct-Turbo"
        )
        GROQ -> listOf(
            "llama-3.2-11b-vision-preview",
            "llama-3.2-90b-vision-preview"
        )
        HUGGING_FACE -> listOf("meta-llama/Llama-3.2-11B-Vision-Instruct")
        FIREWORKS -> listOf("accounts/fireworks/models/llama-v3p2-11b-vision-instruct")
        DEEP_INFRA -> listOf("meta-llama/Llama-3.2-11B-Vision-Instruct")
        MISTRAL -> listOf("pixtral-12b-2409", "mistral-small-latest")
        OLLAMA -> listOf("llava", "llama3.2-vision", "moondream")
        CUSTOM_OPENAI -> emptyList()
    }

    val requiresApiKey: Boolean get() = this != OLLAMA
    val supportsVision: Boolean get() = this != CUSTOM_OPENAI || models.isNotEmpty()
}
