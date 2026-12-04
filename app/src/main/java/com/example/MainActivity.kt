package com.example

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.AiConfig
import com.example.ai.AiFormat
import com.example.ui.theme.BorderGold
import com.example.ui.theme.CranberryRed
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.MidnightBg
import com.example.ui.theme.MutedSand
import com.example.ui.theme.PineGreen
import com.example.ui.theme.SoftCream
import com.example.ui.theme.TimsahRuletiTheme
import com.example.ui.theme.WarmGold
import java.io.ByteArrayInputStream

class MainActivity : ComponentActivity() {
  private val viewModel: GameViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      TimsahRuletiTheme {
        TimsahRuletiApp(viewModel = viewModel)
      }
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.musicPlayer.start()
  }

  override fun onPause() {
    super.onPause()
    viewModel.musicPlayer.pause()
  }
}

private class AndroidGameBridge(
  private val viewModel: GameViewModel
) {
  @JavascriptInterface
  fun onStateChanged(json: String) {
    viewModel.onStateFromWeb(json)
  }

  @JavascriptInterface
  fun requestAiMove(reqId: Int, contextJson: String, availableJson: String) {
    viewModel.onAiMoveRequested(reqId, contextJson, availableJson)
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TimsahRuletiApp(viewModel: GameViewModel) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  BackHandler(enabled = !state.showCoverScreen && !state.showSettingsSheet && !state.showHelpDialog) {
    viewModel.setCoverVisible(true)
  }

  LaunchedEffect(webViewRef) {
    val wv = webViewRef ?: return@LaunchedEffect
    viewModel.commands.collect { cmd ->
      when (cmd) {
        is WebCommand.EvalJs -> wv.evaluateJavascript(cmd.script, null)
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MidnightBg)
  ) {
    // Full-screen 3D Three.js Stage
    AndroidView(
      modifier = Modifier.fillMaxSize(),
      factory = { context ->
        WebView(context).apply {
          setBackgroundColor(AndroidColor.parseColor("#070B14"))
          settings.javaScriptEnabled = true
          settings.domStorageEnabled = true
          settings.mediaPlaybackRequiresUserGesture = false
          settings.cacheMode = WebSettings.LOAD_DEFAULT
          addJavascriptInterface(AndroidGameBridge(viewModel), "AndroidBridge")
          webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
              view: WebView?,
              request: WebResourceRequest?
            ): WebResourceResponse? {
              val url = request?.url ?: return null
              if (url.host == "timsah.local") {
                val path = url.path?.trimStart('/') ?: "timsah_ruleti.html"
                return runCatching {
                  val bytes = context.assets.open(path).readBytes()
                  val mime = when {
                    path.endsWith(".html") -> "text/html"
                    path.endsWith(".js") -> "application/javascript"
                    else -> "application/octet-stream"
                  }
                  WebResourceResponse(
                    mime,
                    "utf-8",
                    200,
                    "OK",
                    mapOf("Access-Control-Allow-Origin" to "*"),
                    ByteArrayInputStream(bytes)
                  )
                }.getOrNull()
              }
              return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
              super.onPageFinished(view, url)
              viewModel.onWebReady()
            }
          }
          loadUrl("https://timsah.local/timsah_ruleti.html")
          webViewRef = this
        }
      }
    )

    // Festive Christmas Light Garland Strip at very top
    ChristmasGarlandStrip(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
    )

    // Top HUD Bar
    TopHudBar(
      state = state,
      onOpenAiSheet = { viewModel.setSettingsVisible(true) },
      onToggleMusic = { viewModel.toggleMusic() },
      onToggleSfx = { viewModel.toggleSfx() },
      onRestart = { viewModel.restartGame() },
      onOpenHelp = { viewModel.setHelpVisible(true) },
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 12.dp, vertical = 14.dp)
    )

    // Floating Toast Feedback
    AnimatedVisibility(
      visible = state.toastMessage != null,
      enter = fadeIn() + slideInVertically { -it / 2 },
      exit = fadeOut() + slideOutVertically { -it / 2 },
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = 74.dp, start = 16.dp, end = 16.dp)
    ) {
      val borderCol = when (state.toastKind) {
        "bad" -> CranberryRed.copy(alpha = 0.85f)
        "good" -> PineGreen.copy(alpha = 0.85f)
        else -> BorderGold
      }
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = GlassSurfaceElevated,
        border = BorderStroke(1.2.dp, borderCol),
        shadowElevation = 10.dp
      ) {
        Text(
          text = state.toastMessage.orEmpty(),
          style = MaterialTheme.typography.labelLarge,
          color = SoftCream,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
      }
    }

    // Bottom Interaction Hint & Quick AI Status Pill
    Row(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(bottom = 12.dp, start = 14.dp, end = 14.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = GlassSurface,
        border = BorderStroke(1.dp, BorderGold)
      ) {
        Text(
          text = when {
            state.aiThinking -> "🤖 ${state.turnName} gerçek zamanlı düşünüyor..."
            state.turnIsAi -> "🤖 ${state.turnName} sırada..."
            else -> "🦷 Dişe dokun  •  ✋ Sürükleyip çevir"
          },
          style = MaterialTheme.typography.labelSmall,
          color = if (state.aiThinking) WarmGold else SoftCream.copy(alpha = 0.9f),
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
      }

      if (!state.aiConfig.isComplete) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = CranberryRed.copy(alpha = 0.92f),
          border = BorderStroke(1.dp, WarmGold.copy(alpha = 0.8f)),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable { viewModel.setSettingsVisible(true) }
            .testTag("bottom_add_ai_api_button")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Icon(
              imageVector = Icons.Default.SmartToy,
              contentDescription = "Yapay Zekâ API Ekle",
              tint = SoftCream,
              modifier = Modifier.size(16.dp)
            )
            Text(
              text = "YZ API Ekle",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = SoftCream
            )
          }
        }
      }
    }

    // Winner Banner Overlay
    AnimatedVisibility(
      visible = state.isGameOver,
      enter = fadeIn(),
      exit = fadeOut()
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = 0.72f))
          .padding(24.dp),
        contentAlignment = Alignment.Center
      ) {
        Card(
          shape = RoundedCornerShape(24.dp),
          colors = CardDefaults.cardColors(containerColor = GlassSurfaceElevated),
          border = BorderStroke(1.5.dp, WarmGold),
          modifier = Modifier.widthIn(max = 420.dp)
        ) {
          Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Text(
              text = "🎄 KAZANAN 🎁",
              style = MaterialTheme.typography.displaySmall,
              color = WarmGold,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "${state.winnerName ?: "Timsah"} son ayakta kalan!",
              style = MaterialTheme.typography.titleMedium,
              color = SoftCream,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(22.dp))
            Button(
              onClick = { viewModel.restartGame() },
              colors = ButtonDefaults.buttonColors(containerColor = CranberryRed),
              modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("play_again_button")
            ) {
              Text("Tekrar Oyna", color = SoftCream, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    // App Cover / Splash Screen
    AnimatedVisibility(
      visible = state.showCoverScreen,
      enter = fadeIn(tween(300)),
      exit = fadeOut(tween(400))
    ) {
      AppCoverScreen(
        aiConfigured = state.aiConfig.isComplete,
        musicEnabled = state.musicEnabled,
        onPlayClick = { viewModel.setCoverVisible(false) },
        onOpenAiSheet = { viewModel.setSettingsVisible(true) },
        onOpenHelp = { viewModel.setHelpVisible(true) },
        onToggleMusic = { viewModel.toggleMusic() }
      )
    }

    // AI API & Seat Settings Bottom Sheet
    if (state.showSettingsSheet) {
      AiAndSeatsBottomSheet(
        state = state,
        onDismiss = { viewModel.setSettingsVisible(false) },
        onSeatCountChange = { viewModel.updateSeatCount(it) },
        onSeatNameChange = { idx, name -> viewModel.updateSeat(idx, name = name) },
        onSeatAiChange = { idx, isAi -> viewModel.updateSeat(idx, isAi = isAi) },
        onToggleAllAi = { viewModel.toggleAllSeatsAi() },
        onSaveAiConfig = { viewModel.saveAiConfig(it) },
        onTestAiConfig = { viewModel.testAiConfig(it) },
        onRestartGame = {
          viewModel.setSettingsVisible(false)
          viewModel.setCoverVisible(false)
          viewModel.restartGame()
        }
      )
    }

    // How to Play Dialog
    if (state.showHelpDialog) {
      HelpDialog(onDismiss = { viewModel.setHelpVisible(false) })
    }
  }
}

@Composable
private fun AppCoverScreen(
  aiConfigured: Boolean,
  musicEnabled: Boolean,
  onPlayClick: () -> Unit,
  onOpenAiSheet: () -> Unit,
  onOpenHelp: () -> Unit,
  onToggleMusic: () -> Unit
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MidnightBg)
  ) {
    Image(
      painter = painterResource(id = R.drawable.img_app_cover_1796096206376),
      contentDescription = "Timsah Ruleti Noel Gecesi Kapak Görseli",
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )

    // Atmospheric top & bottom scrims preserving center illustration
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            0.0f to MidnightBg.copy(alpha = 0.88f),
            0.24f to MidnightBg.copy(alpha = 0.25f),
            0.62f to Color.Transparent,
            0.84f to MidnightBg.copy(alpha = 0.82f),
            1.0f to MidnightBg.copy(alpha = 0.96f)
          )
        )
    )

    // Twinkling Garland + Music toggle at top
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 16.dp, vertical = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      ChristmasGarlandStrip(modifier = Modifier.fillMaxWidth())

      Spacer(modifier = Modifier.height(6.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
      ) {
        HudIconButton(
          onClick = onToggleMusic,
          active = musicEnabled,
          tag = "cover_music_button",
          contentDescription = "Jingle Bells Müziği Aç/Kapat"
        ) {
          Icon(
            imageVector = if (musicEnabled) Icons.Default.MusicNote else Icons.Default.MusicOff,
            contentDescription = null,
            tint = if (musicEnabled) WarmGold else MutedSand,
            modifier = Modifier.size(20.dp)
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(999.dp),
        color = CranberryRed.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, WarmGold.copy(alpha = 0.75f))
      ) {
        Text(
          text = "🎄 NOEL GECESİ ÖZEL",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = SoftCream,
          letterSpacing = 1.6.sp,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      Text(
        text = "TİMSAH RULETİ",
        style = MaterialTheme.typography.displaySmall,
        fontSize = 32.sp,
        color = WarmGold,
        textAlign = TextAlign.Center
      )

      Spacer(modifier = Modifier.height(4.dp))

      Text(
        text = "12 Diş • Gerçek Zamanlı Yapay Zekâ • 3B Masa",
        style = MaterialTheme.typography.bodyMedium,
        color = SoftCream.copy(alpha = 0.9f),
        textAlign = TextAlign.Center
      )
    }

    // Bottom CTA Dock
    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .widthIn(max = 460.dp)
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Button(
        onClick = onPlayClick,
        colors = ButtonDefaults.buttonColors(containerColor = CranberryRed),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, WarmGold),
        modifier = Modifier
          .fillMaxWidth()
          .height(56.dp)
          .testTag("cover_play_button")
      ) {
        Text(
          text = "MASAYA OTUR & OYNA",
          style = MaterialTheme.typography.titleMedium,
          color = SoftCream,
          letterSpacing = 1.2.sp
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        OutlinedButton(
          onClick = onOpenAiSheet,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.2.dp, if (aiConfigured) PineGreen else BorderGold),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = GlassSurface.copy(alpha = 0.85f)
          ),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("cover_ai_button")
        ) {
          Icon(
            imageVector = Icons.Default.SmartToy,
            contentDescription = null,
            tint = if (aiConfigured) PineGreen else WarmGold,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (aiConfigured) "YZ API Hazır" else "YZ API Ekle",
            color = SoftCream,
            style = MaterialTheme.typography.labelLarge
          )
        }

        OutlinedButton(
          onClick = onOpenHelp,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = GlassSurface.copy(alpha = 0.85f)
          ),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("cover_help_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
            contentDescription = null,
            tint = SoftCream,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Nasıl Oynanır",
            color = SoftCream,
            style = MaterialTheme.typography.labelLarge
          )
        }
      }
    }
  }
}

@Composable
private fun ChristmasGarlandStrip(modifier: Modifier = Modifier) {
  val inf = rememberInfiniteTransition(label = "lights")
  val phase by inf.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
    label = "twinkle"
  )
  val colors = listOf(
    Color(0xFFFF5252),
    Color(0xFFFFD166),
    Color(0xFF5EE89C),
    Color(0xFF7EB2FF),
    Color(0xFFFF94D2)
  )
  Row(
    modifier = modifier
      .padding(horizontal = 8.dp, vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceEvenly,
    verticalAlignment = Alignment.CenterVertically
  ) {
    repeat(14) { i ->
      val alpha = if (i % 2 == 0) 0.45f + 0.55f * phase else 1f - 0.55f * phase
      Box(
        modifier = Modifier
          .size(7.dp)
          .clip(CircleShape)
          .background(colors[i % colors.size].copy(alpha = alpha))
      )
    }
  }
}

@Composable
private fun TopHudBar(
  state: GameUiState,
  onOpenAiSheet: () -> Unit,
  onToggleMusic: () -> Unit,
  onToggleSfx: () -> Unit,
  onRestart: () -> Unit,
  onOpenHelp: () -> Unit,
  modifier: Modifier = Modifier
) {
  val pulseTransition = rememberInfiniteTransition(label = "pulse")
  val pulseScale by pulseTransition.animateFloat(
    initialValue = 0.85f,
    targetValue = 1.25f,
    animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
    label = "dot"
  )

  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    // Turn Status Pill
    Surface(
      shape = RoundedCornerShape(999.dp),
      color = GlassSurface,
      border = BorderStroke(1.dp, BorderGold),
      modifier = Modifier.weight(1f, fill = false)
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Box(
          modifier = Modifier
            .size(9.dp)
            .scale(pulseScale)
            .clip(CircleShape)
            .background(if (state.turnIsAi) PineGreen else WarmGold)
        )
        Column(modifier = Modifier.widthIn(max = 140.dp)) {
          Text(
            text = state.turnName,
            style = MaterialTheme.typography.titleMedium,
            fontSize = 13.sp,
            color = SoftCream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Text(
              text = if (state.turnIsAi) "YZ" else "Sıra",
              style = MaterialTheme.typography.labelSmall,
              color = MutedSand
            )
            repeat(state.turnLives.coerceIn(0, 3)) {
              Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = null,
                tint = CranberryRed,
                modifier = Modifier.size(11.dp)
              )
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.width(8.dp))

    // Action Buttons
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      // Prominent AI API Add / Configure Button
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (state.aiConfig.isComplete) PineGreen.copy(alpha = 0.2f) else GlassSurface,
        border = BorderStroke(
          1.2.dp,
          if (state.aiConfig.isComplete) PineGreen.copy(alpha = 0.75f) else WarmGold
        ),
        modifier = Modifier
          .height(44.dp)
          .minimumInteractiveComponentSize()
          .clickable(onClick = onOpenAiSheet)
          .testTag("ai_api_button")
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 11.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(if (state.aiConfig.isComplete) PineGreen else CranberryRed)
          )
          Icon(
            imageVector = Icons.Default.SmartToy,
            contentDescription = "Yapay Zekâ API Ekle",
            tint = SoftCream,
            modifier = Modifier.size(18.dp)
          )
          Text(
            text = "YZ API",
            style = MaterialTheme.typography.labelLarge,
            fontSize = 12.sp,
            color = SoftCream
          )
        }
      }

      HudIconButton(
        onClick = onToggleMusic,
        active = state.musicEnabled,
        tag = "music_button",
        contentDescription = if (state.musicEnabled) "Jingle Bells Müziğini Kapat" else "Jingle Bells Müziğini Aç"
      ) {
        Icon(
          imageVector = if (state.musicEnabled) Icons.Default.MusicNote else Icons.Default.MusicOff,
          contentDescription = null,
          tint = if (state.musicEnabled) WarmGold else MutedSand,
          modifier = Modifier.size(19.dp)
        )
      }

      HudIconButton(
        onClick = onToggleSfx,
        active = state.sfxEnabled,
        tag = "sound_button",
        contentDescription = if (state.sfxEnabled) "Efekt Sesini Kapat" else "Efekt Sesini Aç"
      ) {
        Icon(
          imageVector = if (state.sfxEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
          contentDescription = null,
          tint = if (state.sfxEnabled) SoftCream else MutedSand,
          modifier = Modifier.size(19.dp)
        )
      }

      HudIconButton(
        onClick = onRestart,
        active = false,
        tag = "restart_button",
        contentDescription = "Oyunu Yeniden Başlat"
      ) {
        Icon(
          imageVector = Icons.Default.Refresh,
          contentDescription = null,
          tint = SoftCream,
          modifier = Modifier.size(19.dp)
        )
      }

      HudIconButton(
        onClick = onOpenHelp,
        active = false,
        tag = "help_button",
        contentDescription = "Nasıl Oynanır"
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.HelpOutline,
          contentDescription = null,
          tint = SoftCream,
          modifier = Modifier.size(19.dp)
        )
      }
    }
  }
}

@Composable
private fun HudIconButton(
  onClick: () -> Unit,
  active: Boolean,
  tag: String,
  contentDescription: String,
  icon: @Composable () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = GlassSurface,
    border = BorderStroke(1.dp, if (active) BorderGold else Color.White.copy(alpha = 0.1f)),
    modifier = Modifier
      .size(44.dp)
      .minimumInteractiveComponentSize()
      .testTag(tag)
  ) {
    IconButton(onClick = onClick) {
      Box(contentAlignment = Alignment.Center) {
        icon()
      }
    }
  }
}

private data class AiPreset(
  val title: String,
  val format: AiFormat,
  val url: String,
  val model: String
)

private val AI_PRESETS = listOf(
  AiPreset("OpenAI", AiFormat.OPENAI, "https://api.openai.com/v1", "gpt-4o-mini"),
  AiPreset("Gemini", AiFormat.GEMINI, "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash"),
  AiPreset("Groq", AiFormat.OPENAI, "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
  AiPreset("OpenRouter", AiFormat.OPENAI, "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
  AiPreset("Claude", AiFormat.ANTHROPIC, "https://api.anthropic.com", "claude-3-5-haiku-latest"),
  AiPreset("Ollama", AiFormat.OPENAI, "http://10.0.2.2:11434/v1", "llama3.2")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiAndSeatsBottomSheet(
  state: GameUiState,
  onDismiss: () -> Unit,
  onSeatCountChange: (Int) -> Unit,
  onSeatNameChange: (Int, String) -> Unit,
  onSeatAiChange: (Int, Boolean) -> Unit,
  onToggleAllAi: () -> Unit,
  onSaveAiConfig: (AiConfig) -> Unit,
  onTestAiConfig: (AiConfig) -> Unit,
  onRestartGame: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var format by rememberSaveable { mutableStateOf(state.aiConfig.format) }
  var baseUrl by rememberSaveable { mutableStateOf(state.aiConfig.baseUrl) }
  var model by rememberSaveable { mutableStateOf(state.aiConfig.model) }
  var apiKey by rememberSaveable { mutableStateOf(state.aiConfig.apiKey) }
  var showKey by remember { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = GlassSurfaceElevated,
    contentColor = SoftCream
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .imePadding()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "🤖 YAPAY ZEKÂ API & MASA",
          style = MaterialTheme.typography.titleLarge,
          color = WarmGold
        )
        IconButton(onClick = onDismiss) {
          Icon(Icons.Default.Close, contentDescription = "Kapat", tint = MutedSand)
        }
      }

      // Provider Presets
      Text(
        text = "Hızlı Sağlayıcı Seçimi",
        style = MaterialTheme.typography.labelSmall,
        color = MutedSand
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        AI_PRESETS.forEach { preset ->
          val selected = baseUrl.trim().equals(preset.url, ignoreCase = true) && format == preset.format
          FilterChip(
            selected = selected,
            onClick = {
              format = preset.format
              baseUrl = preset.url
              model = preset.model
            },
            label = { Text(preset.title) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = PineGreen.copy(alpha = 0.28f),
              selectedLabelColor = SoftCream
            )
          )
        }
      }

      // Format Selector
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        AiFormat.entries.forEach { fmt ->
          val label = when (fmt) {
            AiFormat.OPENAI -> "OpenAI"
            AiFormat.GEMINI -> "Gemini"
            AiFormat.ANTHROPIC -> "Claude"
          }
          FilterChip(
            selected = format == fmt,
            onClick = { format = fmt },
            label = { Text(label) },
            modifier = Modifier.weight(1f),
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = WarmGold.copy(alpha = 0.25f),
              selectedLabelColor = WarmGold
            )
          )
        }
      }

      val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = WarmGold,
        unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
        focusedTextColor = SoftCream,
        unfocusedTextColor = SoftCream,
        focusedLabelColor = WarmGold,
        unfocusedLabelColor = MutedSand
      )

      OutlinedTextField(
        value = baseUrl,
        onValueChange = { baseUrl = it },
        label = { Text("API Adresi (Base URL)") },
        singleLine = true,
        colors = fieldColors,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("ai_url_input")
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedTextField(
          value = model,
          onValueChange = { model = it },
          label = { Text("Model") },
          singleLine = true,
          colors = fieldColors,
          modifier = Modifier
            .weight(1f)
            .testTag("ai_model_input")
        )
        OutlinedTextField(
          value = apiKey,
          onValueChange = { apiKey = it },
          label = { Text("API Anahtarı") },
          singleLine = true,
          visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(onClick = { showKey = !showKey }) {
              Icon(
                imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                contentDescription = "Anahtarı Göster",
                tint = MutedSand
              )
            }
          },
          colors = fieldColors,
          modifier = Modifier
            .weight(1.2f)
            .testTag("ai_key_input")
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Button(
          onClick = {
            onSaveAiConfig(AiConfig(format, baseUrl.trim(), model.trim(), apiKey.trim()))
          },
          colors = ButtonDefaults.buttonColors(containerColor = CranberryRed),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("save_ai_button")
        ) {
          Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(17.dp))
          Spacer(Modifier.width(6.dp))
          Text("Kaydet", color = SoftCream)
        }

        OutlinedButton(
          onClick = {
            val draft = AiConfig(format, baseUrl.trim(), model.trim(), apiKey.trim())
            onSaveAiConfig(draft)
            onTestAiConfig(draft)
          },
          border = BorderStroke(1.dp, BorderGold),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("test_ai_button")
        ) {
          if (state.aiTestState is AiTestState.Testing) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = WarmGold)
          } else {
            Text("Test Et", color = WarmGold)
          }
        }
      }

      when (val ts = state.aiTestState) {
        is AiTestState.Success -> Text(ts.message, color = PineGreen, style = MaterialTheme.typography.bodyMedium)
        is AiTestState.Error -> Text(ts.message, color = CranberryRed, style = MaterialTheme.typography.bodyMedium)
        is AiTestState.Testing -> Text("API bağlantısı test ediliyor...", color = WarmGold, style = MaterialTheme.typography.bodyMedium)
        AiTestState.Idle -> Text(
          "API kaydedildikten sonra 'AI' anahtarı açık olan koltuklar sırası gelince canlı oyun durumunu API'ye gönderip kendi diş seçimini yapar.",
          color = MutedSand,
          style = MaterialTheme.typography.labelSmall
        )
      }

      HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

      // Seat Count Slider
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text("SANDALYE SAYISI", style = MaterialTheme.typography.labelLarge, color = WarmGold)
        Text("${state.seats.size} Oyuncu", style = MaterialTheme.typography.titleMedium, color = SoftCream)
      }
      Slider(
        value = state.seats.size.toFloat(),
        onValueChange = { onSeatCountChange(it.toInt()) },
        valueRange = 2f..6f,
        steps = 3,
        colors = SliderDefaults.colors(thumbColor = CranberryRed, activeTrackColor = WarmGold)
      )

      // Seats List
      state.seats.forEachIndexed { idx, seat ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(
              1.dp,
              if (idx == state.turnIndex) WarmGold.copy(alpha = 0.6f) else Color.Transparent,
              RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Box(
            modifier = Modifier
              .size(26.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(WarmGold),
            contentAlignment = Alignment.Center
          ) {
            Text("${idx + 1}", color = MidnightBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }

          OutlinedTextField(
            value = seat.name,
            onValueChange = { onSeatNameChange(idx, it) },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.weight(1f)
          )

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Text("AI", style = MaterialTheme.typography.labelSmall, color = if (seat.isAi) PineGreen else MutedSand)
            Switch(
              checked = seat.isAi,
              onCheckedChange = { onSeatAiChange(idx, it) },
              colors = SwitchDefaults.colors(
                checkedThumbColor = SoftCream,
                checkedTrackColor = PineGreen
              )
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedButton(
          onClick = onToggleAllAi,
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
          modifier = Modifier
            .weight(1f)
            .height(48.dp),
          contentPadding = PaddingValues(horizontal = 10.dp)
        ) {
          Text("Hepsini AI Yap/Bırak", color = SoftCream, fontSize = 12.sp)
        }
        Button(
          onClick = onRestartGame,
          colors = ButtonDefaults.buttonColors(containerColor = PineGreen),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
        ) {
          Text("Masayı Başlat", color = MidnightBg, fontWeight = FontWeight.Bold)
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun HelpDialog(onDismiss: () -> Unit) {
  Dialog(onDismissRequest = onDismiss) {
    Card(
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = GlassSurfaceElevated),
      border = BorderStroke(1.2.dp, BorderGold)
    ) {
      Column(
        modifier = Modifier.padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = "🎄 NASIL OYNANIR",
          style = MaterialTheme.typography.titleLarge,
          color = WarmGold
        )
        Text(
          text = "• Kamera her turda sıradaki oyuncunun tam karşısına geçer; oyuncunun el hareketleri ve mimikleri net görünür.",
          style = MaterialTheme.typography.bodyMedium,
          color = SoftCream
        )
        Text(
          text = "• Timsahın alt çenesindeki 12 numaralı dişten birine dokun. Güvenliyse sıra geçer; tuzak dişse üst çene kapanıp ısırır!",
          style = MaterialTheme.typography.bodyMedium,
          color = SoftCream
        )
        Text(
          text = "• Isırılan oyuncu 1 can kaybeder. Canı biten elenir, son ayakta kalan kazanır.",
          style = MaterialTheme.typography.bodyMedium,
          color = SoftCream
        )
        Text(
          text = "• Sağ üstteki 'YZ API' butonundan OpenAI, Gemini, Groq, Claude veya Ollama API anahtarını ekle: AI koltukları canlı durumda gerçek zamanlı kendi dişini seçer!",
          style = MaterialTheme.typography.bodyMedium,
          color = SoftCream
        )
        Spacer(modifier = Modifier.height(4.dp))
        Button(
          onClick = onDismiss,
          colors = ButtonDefaults.buttonColors(containerColor = CranberryRed),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
        ) {
          Text("Anladım", color = SoftCream, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}
