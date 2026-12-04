package com.example

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiConfig
import com.example.ai.AiDecisionClient
import com.example.ai.AiFormat
import com.example.audio.JingleBellsPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class SeatConfig(
  val name: String,
  val isAi: Boolean
)

data class PlayerSnapshot(
  val index: Int,
  val name: String,
  val lives: Int,
  val alive: Boolean,
  val ai: Boolean
)

sealed interface AiTestState {
  data object Idle : AiTestState
  data object Testing : AiTestState
  data class Success(val message: String) : AiTestState
  data class Error(val message: String) : AiTestState
}

data class GameUiState(
  val turnIndex: Int = 0,
  val turnName: String = "Kırmızı Mont",
  val turnLives: Int = 3,
  val turnIsAi: Boolean = false,
  val aiThinking: Boolean = false,
  val round: Int = 1,
  val isGameOver: Boolean = false,
  val winnerName: String? = null,
  val toastMessage: String? = null,
  val toastKind: String = "",
  val musicEnabled: Boolean = true,
  val sfxEnabled: Boolean = true,
  val seats: List<SeatConfig> = DEFAULT_SEATS,
  val players: List<PlayerSnapshot> = emptyList(),
  val aiConfig: AiConfig = AiConfig(),
  val aiTestState: AiTestState = AiTestState.Idle,
  val showCoverScreen: Boolean = true,
  val showSettingsSheet: Boolean = false,
  val showHelpDialog: Boolean = false
)

sealed interface WebCommand {
  data class EvalJs(val script: String) : WebCommand
}

private val DEFAULT_NAMES = listOf(
  "Kırmızı Mont", "Mavi Mont", "Yeşil Mont", "Mor Mont", "Sarı Mont", "Gri Mont"
)

private val DEFAULT_SEATS = DEFAULT_NAMES.mapIndexed { idx, name ->
  SeatConfig(name = name, isAi = idx > 0)
}

class GameViewModel(app: Application) : AndroidViewModel(app) {
  private val prefs = app.getSharedPreferences("timsah_ruleti_prefs", Context.MODE_PRIVATE)
  private val aiClient = AiDecisionClient()
  val musicPlayer = JingleBellsPlayer()

  private val _uiState = MutableStateFlow(loadInitialState())
  val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

  private val _commands = MutableSharedFlow<WebCommand>(extraBufferCapacity = 16)
  val commands: SharedFlow<WebCommand> = _commands.asSharedFlow()

  private fun loadInitialState(): GameUiState {
    val fmtName = prefs.getString("ai_format", AiFormat.OPENAI.name) ?: AiFormat.OPENAI.name
    val format = runCatching { AiFormat.valueOf(fmtName) }.getOrDefault(AiFormat.OPENAI)
    val baseUrl = prefs.getString("ai_url", "https://api.openai.com/v1") ?: "https://api.openai.com/v1"
    val model = prefs.getString("ai_model", "gpt-4o-mini") ?: "gpt-4o-mini"
    val apiKey = prefs.getString("ai_key", "") ?: ""
    val music = prefs.getBoolean("music_enabled", true)
    val sfx = prefs.getBoolean("sfx_enabled", true)

    val seatsJson = prefs.getString("seats_json", null)
    val seats = if (seatsJson != null) {
      runCatching {
        val arr = JSONArray(seatsJson)
        (0 until arr.length()).map { i ->
          val o = arr.getJSONObject(i)
          SeatConfig(
            name = o.optString("name", DEFAULT_NAMES.getOrElse(i) { "Oyuncu ${i + 1}" }),
            isAi = o.optBoolean("ai", i > 0)
          )
        }.takeIf { it.size in 2..6 } ?: DEFAULT_SEATS
      }.getOrDefault(DEFAULT_SEATS)
    } else {
      DEFAULT_SEATS
    }

    musicPlayer.setEnabled(music)
    return GameUiState(
      musicEnabled = music,
      sfxEnabled = sfx,
      seats = seats,
      aiConfig = AiConfig(format = format, baseUrl = baseUrl, model = model, apiKey = apiKey)
    )
  }

  fun onWebReady() {
    val st = _uiState.value
    syncSeatsToWeb(st.seats)
    syncAiFlagToWeb(st.aiConfig.isComplete)
    _commands.tryEmit(WebCommand.EvalJs("window.TimsahGame.setSfxEnabled(${st.sfxEnabled});"))
  }

  fun onStateFromWeb(jsonStr: String) {
    runCatching {
      val obj = JSONObject(jsonStr)
      val playersArr = obj.optJSONArray("players")
      val players = mutableListOf<PlayerSnapshot>()
      if (playersArr != null) {
        for (i in 0 until playersArr.length()) {
          val p = playersArr.getJSONObject(i)
          players.add(
            PlayerSnapshot(
              index = p.optInt("index", i),
              name = p.optString("name", ""),
              lives = p.optInt("lives", 3),
              alive = p.optBoolean("alive", true),
              ai = p.optBoolean("ai", false)
            )
          )
        }
      }
      val toastMsg = if (obj.isNull("toastMsg")) null else obj.optString("toastMsg").takeIf { it.isNotBlank() }
      val toastKind = obj.optString("toastKind", "")
      val winner = if (obj.isNull("winnerName")) null else obj.optString("winnerName").takeIf { it.isNotBlank() }

      _uiState.update { cur ->
        cur.copy(
          turnIndex = obj.optInt("turnIndex", cur.turnIndex),
          turnName = obj.optString("turnName", cur.turnName),
          turnLives = obj.optInt("turnLives", cur.turnLives),
          turnIsAi = obj.optBoolean("turnIsAi", cur.turnIsAi),
          aiThinking = obj.optBoolean("aiThinking", cur.aiThinking),
          round = obj.optInt("round", cur.round),
          isGameOver = obj.optBoolean("over", false),
          winnerName = winner,
          toastMessage = toastMsg ?: cur.toastMessage,
          toastKind = if (toastMsg != null) toastKind else cur.toastKind,
          players = players
        )
      }
      if (toastMsg != null) {
        viewModelScope.launch {
          kotlinx.coroutines.delay(2400)
          _uiState.update { cur ->
            if (cur.toastMessage == toastMsg) cur.copy(toastMessage = null) else cur
          }
        }
      }
    }
  }

  fun onAiMoveRequested(reqId: Int, contextJson: String, availableJson: String) {
    val cfg = _uiState.value.aiConfig
    val playerName = _uiState.value.turnName
    val available = runCatching {
      val arr = JSONArray(availableJson)
      (0 until arr.length()).map { arr.getInt(it) }
    }.getOrDefault((1..12).toList())

    viewModelScope.launch {
      if (!cfg.isComplete) {
        sendAiResultToWeb(reqId, -1, "", "API anahtarı yok")
        return@launch
      }
      try {
        val result = aiClient.decideMove(cfg, playerName, contextJson, available)
        sendAiResultToWeb(reqId, result.tooth, result.say, "")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        val msg = (e.message ?: "Bağlantı hatası").take(64)
        sendAiResultToWeb(reqId, -1, "", msg)
      }
    }
  }

  private fun sendAiResultToWeb(reqId: Int, tooth: Int, say: String, err: String) {
    val safeSay = JSONObject.quote(say)
    val safeErr = JSONObject.quote(err)
    _commands.tryEmit(
      WebCommand.EvalJs("window.TimsahGame.onNativeAiResult($reqId, $tooth, $safeSay, $safeErr);")
    )
  }

  fun toggleMusic() {
    val next = !_uiState.value.musicEnabled
    prefs.edit().putBoolean("music_enabled", next).apply()
    musicPlayer.setEnabled(next)
    _uiState.update { it.copy(musicEnabled = next) }
  }

  fun toggleSfx() {
    val next = !_uiState.value.sfxEnabled
    prefs.edit().putBoolean("sfx_enabled", next).apply()
    _uiState.update { it.copy(sfxEnabled = next) }
    _commands.tryEmit(WebCommand.EvalJs("window.TimsahGame.setSfxEnabled($next);"))
  }

  fun restartGame() {
    _uiState.update { it.copy(isGameOver = false, winnerName = null, toastMessage = null) }
    _commands.tryEmit(WebCommand.EvalJs("window.TimsahGame.startGame();"))
  }

  fun setCoverVisible(visible: Boolean) {
    _uiState.update { it.copy(showCoverScreen = visible) }
  }

  fun setSettingsVisible(visible: Boolean) {
    _uiState.update { it.copy(showSettingsSheet = visible, aiTestState = if (!visible) AiTestState.Idle else it.aiTestState) }
  }

  fun setHelpVisible(visible: Boolean) {
    _uiState.update { it.copy(showHelpDialog = visible) }
  }

  fun updateSeatCount(count: Int) {
    val clamped = count.coerceIn(2, 6)
    val current = _uiState.value.seats
    val updated = (0 until clamped).map { i ->
      current.getOrNull(i) ?: SeatConfig(DEFAULT_NAMES[i], isAi = i > 0)
    }
    saveSeats(updated)
    _uiState.update { it.copy(seats = updated) }
    syncSeatsToWeb(updated)
  }

  fun updateSeat(index: Int, name: String? = null, isAi: Boolean? = null) {
    val updated = _uiState.value.seats.mapIndexed { i, seat ->
      if (i == index) {
        seat.copy(
          name = (name ?: seat.name).ifBlank { DEFAULT_NAMES.getOrElse(i) { "Oyuncu ${i + 1}" } },
          isAi = isAi ?: seat.isAi
        )
      } else {
        seat
      }
    }
    saveSeats(updated)
    _uiState.update { it.copy(seats = updated) }
    syncSeatsToWeb(updated)
  }

  fun toggleAllSeatsAi() {
    val current = _uiState.value.seats
    val allAi = current.all { it.isAi }
    val updated = current.mapIndexed { i, seat ->
      if (allAi) seat.copy(isAi = i == 1 && false) else seat.copy(isAi = true)
    }
    val finalSeats = if (allAi) current.map { it.copy(isAi = false) } else updated
    saveSeats(finalSeats)
    _uiState.update { it.copy(seats = finalSeats) }
    syncSeatsToWeb(finalSeats)
  }

  fun saveAiConfig(config: AiConfig) {
    prefs.edit()
      .putString("ai_format", config.format.name)
      .putString("ai_url", config.baseUrl.trim())
      .putString("ai_model", config.model.trim())
      .putString("ai_key", config.apiKey.trim())
      .apply()
    _uiState.update { it.copy(aiConfig = config) }
    syncAiFlagToWeb(config.isComplete)
  }

  fun testAiConfig(config: AiConfig) {
    if (!config.isComplete) {
      _uiState.update { it.copy(aiTestState = AiTestState.Error("Adres, model ve API anahtarı gerekli.")) }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(aiTestState = AiTestState.Testing) }
      try {
        val res = aiClient.testConnection(config)
        val quote = if (res.say.isNotBlank()) " · “${res.say}”" else ""
        _uiState.update {
          it.copy(aiTestState = AiTestState.Success("Bağlantı başarılı! Seçim: Diş ${res.tooth}$quote"))
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(aiTestState = AiTestState.Error("Hata: ${e.message ?: "Bağlanılamadı"}"))
        }
      }
    }
  }

  private fun saveSeats(seats: List<SeatConfig>) {
    val arr = JSONArray()
    seats.forEach { s ->
      arr.put(JSONObject().put("name", s.name).put("ai", s.isAi))
    }
    prefs.edit().putString("seats_json", arr.toString()).apply()
  }

  private fun syncSeatsToWeb(seats: List<SeatConfig>) {
    val arr = JSONArray()
    seats.forEach { s ->
      arr.put(JSONObject().put("name", s.name).put("ai", s.isAi))
    }
    val quoted = JSONObject.quote(arr.toString())
    _commands.tryEmit(WebCommand.EvalJs("window.TimsahGame.setSeats($quoted);"))
  }

  private fun syncAiFlagToWeb(enabled: Boolean) {
    _commands.tryEmit(WebCommand.EvalJs("window.TimsahGame.setAiConfigured($enabled);"))
  }

  override fun onCleared() {
    super.onCleared()
    musicPlayer.release()
  }
}
