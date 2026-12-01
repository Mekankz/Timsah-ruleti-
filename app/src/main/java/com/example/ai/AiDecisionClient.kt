package com.example.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class AiFormat(val label: String) {
  OPENAI("OpenAI Uyumlu (OpenAI, Groq, OpenRouter, Ollama)"),
  ANTHROPIC("Anthropic (Claude)"),
  GEMINI("Google Gemini (API Anahtarı)")
}

data class AiConfig(
  val format: AiFormat = AiFormat.OPENAI,
  val baseUrl: String = "https://api.openai.com/v1",
  val model: String = "gpt-4o-mini",
  val apiKey: String = ""
) {
  val isComplete: Boolean
    get() = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()
}

data class AiMoveResult(val tooth: Int, val say: String)

class AiDecisionClient {
  private val client = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .build()

  private val jsonMedia = "application/json; charset=utf-8".toMediaType()

  suspend fun decideMove(
    config: AiConfig,
    playerName: String,
    contextJson: String,
    availableTeeth: List<Int>
  ): AiMoveResult = withContext(Dispatchers.IO) {
    val sys = "Sen Timsah Ruleti oynayan eğlenceli bir oyuncusun (adın: $playerName). " +
      "Kurallar: Timsahın 12 dişi var; her turda rastgele TEK diş ısırık dişidir. " +
      "Güvenli dişe basarsan sıra diğerine geçer, ısırık dişe basarsan 1 can kaybedersin. " +
      "Canı biten elenir, son kalan kazanır. Kendi kararını ver, esprili ol. " +
      "SADECE şu JSON formatında cevap ver: {\"tooth\": <secilebilir_dis_numarasi>, \"say\": \"<en fazla 10 kelimelik kısa Türkçe replik>\"}. " +
      "Başka hiçbir metin yazma."
    val user = "Oyunun canlı durumu:\n$contextJson\nSeçilebilir dişler: ${availableTeeth.joinToString(", ")}\nHangi dişe basıyorsun?"

    val rawReply = when (config.format) {
      AiFormat.OPENAI -> callOpenAi(config, sys, user)
      AiFormat.ANTHROPIC -> callAnthropic(config, sys, user)
      AiFormat.GEMINI -> callGemini(config, sys, user)
    }
    parseReply(rawReply, availableTeeth)
  }

  suspend fun testConnection(config: AiConfig): AiMoveResult {
    val sampleContext = """{"tur":1,"sendeki_oyuncu":"Test Oyuncu","senin_canin":3,"secilebilir_disler":[1,2,3,4,5,6,7,8,9,10,11,12]}"""
    return decideMove(config, "Test Oyuncu", sampleContext, (1..12).toList())
  }

  private fun callOpenAi(config: AiConfig, sys: String, user: String): String {
    val base = config.baseUrl.trim().trimEnd('/')
    val endpoint = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

    val messages = JSONArray()
      .put(JSONObject().put("role", "system").put("content", sys))
      .put(JSONObject().put("role", "user").put("content", user))

    var useMaxCompletionTokens = false
    var includeTemp = true
    var lastError = "Yanıt alınamadı"

    repeat(3) {
      val payload = JSONObject()
        .put("model", config.model.trim())
        .put("messages", messages)
      if (includeTemp) payload.put("temperature", 0.9)
      if (useMaxCompletionTokens) payload.put("max_completion_tokens", 250) else payload.put("max_tokens", 140)

      val req = Request.Builder()
        .url(endpoint)
        .addHeader("Content-Type", "application/json")
        .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
        .post(payload.toString().toRequestBody(jsonMedia))
        .build()

      client.newCall(req).execute().use { res ->
        val bodyStr = res.body?.string().orEmpty()
        if (res.isSuccessful) {
          val obj = JSONObject(bodyStr)
          val choices = obj.optJSONArray("choices")
          val first = choices?.optJSONObject(0)
          val msg = first?.optJSONObject("message")
          return msg?.optString("content").orEmpty().ifBlank { first?.optString("text").orEmpty() }
        }
        lastError = "HTTP ${res.code}: ${bodyStr.take(160)}"
        if (res.code == 400 && bodyStr.contains("max_completion_tokens") && !useMaxCompletionTokens) {
          useMaxCompletionTokens = true
          return@repeat
        }
        if (res.code == 400 && bodyStr.contains("temperature") && includeTemp) {
          includeTemp = false
          return@repeat
        }
        throw IllegalStateException(lastError)
      }
    }
    throw IllegalStateException(lastError)
  }

  private fun callAnthropic(config: AiConfig, sys: String, user: String): String {
    val base = config.baseUrl.trim().trimEnd('/')
    val endpoint = when {
      base.endsWith("/v1/messages") -> base
      base.endsWith("/v1") -> "$base/messages"
      else -> "$base/v1/messages"
    }
    val payload = JSONObject()
      .put("model", config.model.trim())
      .put("max_tokens", 140)
      .put("temperature", 0.9)
      .put("system", sys)
      .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", user)))

    val req = Request.Builder()
      .url(endpoint)
      .addHeader("Content-Type", "application/json")
      .addHeader("x-api-key", config.apiKey.trim())
      .addHeader("anthropic-version", "2023-06-01")
      .post(payload.toString().toRequestBody(jsonMedia))
      .build()

    client.newCall(req).execute().use { res ->
      val bodyStr = res.body?.string().orEmpty()
      if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}: ${bodyStr.take(160)}")
      val obj = JSONObject(bodyStr)
      val arr = obj.optJSONArray("content") ?: return ""
      val sb = StringBuilder()
      for (i in 0 until arr.length()) {
        sb.append(arr.optJSONObject(i)?.optString("text").orEmpty())
      }
      return sb.toString()
    }
  }

  private fun callGemini(config: AiConfig, sys: String, user: String): String {
    val base = config.baseUrl.trim().trimEnd('/').ifBlank { "https://generativelanguage.googleapis.com/v1beta" }
    val model = config.model.trim().removePrefix("models/")
    val endpoint = if (base.contains(":generateContent")) {
      "$base?key=${config.apiKey.trim()}"
    } else {
      "$base/models/$model:generateContent?key=${config.apiKey.trim()}"
    }

    val payload = JSONObject()
      .put(
        "systemInstruction",
        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys)))
      )
      .put(
        "contents",
        JSONArray().put(
          JSONObject().put("parts", JSONArray().put(JSONObject().put("text", user)))
        )
      )
      .put(
        "generationConfig",
        JSONObject()
          .put("temperature", 0.9)
          .put("maxOutputTokens", 180)
          .put("responseMimeType", "application/json")
      )

    val req = Request.Builder()
      .url(endpoint)
      .addHeader("Content-Type", "application/json")
      .post(payload.toString().toRequestBody(jsonMedia))
      .build()

    client.newCall(req).execute().use { res ->
      val bodyStr = res.body?.string().orEmpty()
      if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}: ${bodyStr.take(160)}")
      val obj = JSONObject(bodyStr)
      val cands = obj.optJSONArray("candidates")
      val parts = cands?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
      return parts?.optJSONObject(0)?.optString("text").orEmpty()
    }
  }

  private fun parseReply(raw: String, availableTeeth: List<Int>): AiMoveResult {
    var chosen: Int? = null
    var say = ""
    val jsonMatch = Regex("\\{[\\s\\S]*\\}").find(raw)
    if (jsonMatch != null) {
      runCatching {
        val obj = JSONObject(jsonMatch.value)
        val t = obj.optInt("tooth", obj.optInt("diş", obj.optInt("dis", -1)))
        if (t in availableTeeth) chosen = t
        say = obj.optString("say", obj.optString("replik", "")).take(88)
      }
    }
    if (chosen == null) {
      val fallbackNum = Regex("\\b(1[0-2]|[1-9])\\b")
        .findAll(raw)
        .mapNotNull { it.groupValues[1].toIntOrNull() }
        .firstOrNull { it in availableTeeth }
      chosen = fallbackNum ?: throw IllegalStateException("Yapay zekâ cevabı anlaşılamadı")
    }
    return AiMoveResult(tooth = chosen!!, say = say)
  }
}
