package com.oxsdk.schulte
import androidx.compose.animation.core.*

import android.app.Application
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import com.google.gson.JsonObject
import java.util.UUID
import java.util.concurrent.Executors
import android.util.Log
import android.os.SystemClock.elapsedRealtime
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oxsdk.local.OxSDK
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val game by viewModels<Game>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val host = BuildConfig.SERVER.trimEnd('/')
        val mode = BuildConfig.CONFIG_MODE
        val path = when (mode) {
            "private" -> "/v1/config"
            "functions" -> "/functions/config"
            else -> error("Use private or functions for this local demo")
        }
        OxSDK.init(this, mode, host + path, "$host/v1/events", true)
        enableEdgeToEdge()
        setContent { MaterialTheme(colorScheme = lightColorScheme(primary = Blue)) { Screen(game) } }
    }

    override fun onResume() { super.onResume(); game.resume() }
    override fun onPause() { game.pause(); super.onPause() }
}

enum class Symbols(val title: String) {
    NUMBER("数字"), LETTER("英文"), CHINESE("中文数字");

    fun label(n: Int): String {
        val digits = "零一二三四五六七八九"
        return when (this) {
            NUMBER -> n.toString()
            LETTER -> if (n <= 26) ('A' + n - 1).toString() else "A" + ('A' + n - 27)
            CHINESE -> when {
                n < 10 -> digits[n].toString()
                else -> (if (n < 20) "" else digits[n / 10].toString()) +
                    "十" + (if (n % 10 == 0) "" else digits[n % 10].toString())
            }
        }
    }
}

class Game(app: Application) : AndroidViewModel(app) {
    var size by mutableIntStateOf(4)
    var symbols by mutableStateOf(Symbols.NUMBER)
    var colorful by mutableStateOf(false)
    val display get() = if (colorful) "随机彩色" else "黑白"
    val grid get() = "${size}×$size"
    var playing by mutableStateOf(false)
    var hint by mutableStateOf(false)
    var hintCount by mutableIntStateOf(0)
    var round by mutableStateOf("")
    var colors = emptyList<Color>()
    private val writer = Executors.newSingleThreadExecutor()
    private val history = app.filesDir.resolve("hint_usage.jsonl")

    fun useHint() {
        if (!running || hint || !playing || won) return
        hint = true
        hintCount++
        val data = JsonObject().apply {
            addProperty("level", level)
            addProperty("gridSize", grid)
            addProperty("characterType", symbols.title)
            addProperty("displayMode", display)
            addProperty("targetCharacter", symbols.label(target))
            addProperty("targetIndex", target)
            addProperty("roundId", round)
            addProperty("hintNumber", hintCount)
            addProperty("usedAtMs", System.currentTimeMillis())
        }
        val record = data.toString()
        writer.execute {
            try { history.appendText(record + "\n") }
            catch (e: java.io.IOException) { Log.e("Schulte", "Cannot append hint record", e) }
        }
        OxSDK.trackHint(data)
    }

    fun home() {
        pause()
        playing = false
        hint = false
        level = 1
        target = 1
    }

    var level by mutableIntStateOf(1)
    var board by mutableStateOf(emptyList<Int>())
    var target by mutableIntStateOf(1)
    var mistakes by mutableIntStateOf(0)
    var wrong by mutableIntStateOf(0)
    var decision by mutableStateOf("等待触发")
    var placement by mutableStateOf("—")
    var preview by mutableStateOf(false)
    var confirmed by mutableStateOf(false)
    val won get() = target > size * size
    private var elapsed = 0L
    private var since = elapsedRealtime()
    private var running = false


    fun seconds() = (elapsed + if (running) elapsedRealtime() - since else 0L) / 1000

    fun pause() {
        if (!running) return
        elapsed += elapsedRealtime() - since
        running = false
        OxSDK.pause(true)
    }

    fun resume() {
        if (!playing || running || preview || won) return
        since = elapsedRealtime()
        running = true
        OxSDK.pause(false)
    }

    fun tap(n: Int) {
        if (!running || n < target) return
        if (n != target) {
            mistakes++
            wrong = n
            OxSDK.mistake()
            return
        }
        wrong = 0
        hint = false
        target++
        if (won) { pause(); OxSDK.finish(true) }
    }

    fun advance() {
        if (preview) return
        if (!won) { pause(); OxSDK.finish(false) }
        placement = if (won) "inter_level_win" else "inter_level_restart"
        decision = OxSDK.requestDemo(placement)
        if (decision.startsWith("allow/")) preview = true else start()
    }

    fun shown() {
        if (!preview || confirmed) return
        OxSDK.displayed(true)
        confirmed = true
    }

    fun start() {
        if (preview && !confirmed) return
        if (won) level++
        round = UUID.randomUUID().toString()
        playing = true
        hint = false
        hintCount = 0
        val count = size * size
        board = (1..count).shuffled()
        colors = List(count) { palette[it % palette.size] }.shuffled()
        target = 1
        mistakes = 0
        wrong = 0
        preview = false
        confirmed = false
        elapsed = 0L
        since = elapsedRealtime()
        running = true
        OxSDK.setGameLevel(level)
    }

    override fun onCleared() {
        writer.shutdown()
        if (preview && !confirmed) OxSDK.displayed(false)
    }
}

private val Blue = Color(0xFF3153D6)
private val Ink = Color(0xFF142341)
private val Mint = Color(0xFFC5F3E0)

@Composable
private fun Screen(game: Game) {
    var debug by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(OxSDK.status()) }
    LaunchedEffect(Unit) {
        while (true) { status = OxSDK.status(); delay(500) }
    }
    BackHandler(enabled = game.playing && !game.preview && !debug) { game.home() }
    Box(Modifier.fillMaxSize().background(Color(0xFFF1F4FC)).safeDrawingPadding(),
        contentAlignment = Alignment.Center) {
        key(game.playing, game.round) {
            Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    if (game.playing) TextButton(onClick = game::home) { Text("‹  主界面") }
                    else Text("舒尔特方格", fontWeight = FontWeight.Bold, color = Ink, fontSize = 24.sp)
                    if (BuildConfig.DEBUG) TextButton(onClick = { debug = true }) { Text("SDK 调试") }
                }
                if (game.playing) Board(game) else Home(game)
            }
        }
    }
    if (game.preview) {
        BackHandler { game.start() }
        AlertDialog(onDismissRequest = { game.start() }, title = { Text("模拟插屏") },
            text = { Text("OxSDK 测试展示，不产生广告收入。\n${game.decision}")
                LaunchedEffect(Unit) {
                    withFrameNanos { }
                    withFrameNanos { }
                    game.shown()
                }
            }, confirmButton = { TextButton(enabled = game.confirmed, onClick = game::start) { Text("继续游戏") } })
    }
    if (debug) {
        AlertDialog(onDismissRequest = { debug = false }, title = { Text("OxSDK 调试") },
            text = { Text("配置源  ${BuildConfig.CONFIG_MODE}\n${BuildConfig.SERVER}\n状态  $status\n\n上次场景  ${game.placement}\n判定  ${game.decision}\n\n当前使用模拟广告") },
            dismissButton = { TextButton(onClick = { OxSDK.refresh(); status = OxSDK.status() }) { Text("同步配置") } },
            confirmButton = { TextButton(onClick = { debug = false }) { Text("关闭") } })
    }
}

@Composable
private fun Timer(game: Game) {
    var seconds by remember { mutableLongStateOf(game.seconds()) }
    LaunchedEffect(game.round, game.won) {
        do { seconds = game.seconds(); delay(200) } while (!game.won)
    }
    Text("用时  ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}       失误  ${game.mistakes}",
        color = Color.White)
}

private val palette = listOf(Color(0xFF334BDB), Color(0xFF007869), Color(0xFFB53755),
    Color(0xFF7633B4), Color(0xFFAA490C), Color(0xFF056897))

@Composable
private fun Choices(title: String, options: List<String>, current: String, choose: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, color = Ink)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { i, label ->
                val selected = label == current
                Surface(selected = selected, onClick = { choose(i) },
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    color = if (selected) Blue else Color.White, shape = RoundedCornerShape(14.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(label, color = if (selected) Color.White else Ink, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Home(game: Game) {
    Surface(color = Ink, shape = RoundedCornerShape(24.dp)) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("选择关卡模式", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("从 ${game.symbols.label(1)} 到 ${game.symbols.label(game.size * game.size)} 依次点击", color = Mint)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(3, 1, 2, 4).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        pair.forEach { n ->
                            Box(Modifier.size(34.dp).background(if (n == 1) Mint else Color.White,
                                RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                                Text(game.symbols.label(n), color = if (game.colorful) palette[n] else Color.Black,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
    Choices("规模", (3..6).map { "${it}×$it" }, game.grid) { game.size = it + 3 }
    Choices("字符", Symbols.entries.map { it.title }, game.symbols.title) { game.symbols = Symbols.entries[it] }
    Choices("显示方式", listOf("黑白", "随机彩色"), game.display) { game.colorful = it == 1 }
    Button(onClick = game::start, modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp)) { Text("开始游戏", fontSize = 18.sp) }
}

@Composable
private fun Board(game: Game) {
    val size = game.size
    val gap = if (size >= 5) 5.dp else 9.dp
    Surface(color = Ink, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("第 ${game.level} 关   ·   ${game.grid}   ·   ${game.symbols.title}   ·   ${game.display}", color = Mint)
            Text(if (game.won) "挑战成功" else "请点击  ${game.symbols.label(game.target)}",
                color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Timer(game)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        game.board.chunked(size).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { n ->
                    val done = n < game.target
                    val text = game.symbols.label(n)
                    Surface(onClick = { game.tap(n) }, enabled = !done && !game.preview,
                        modifier = Modifier.weight(1f).aspectRatio(1f),
                        color = when { done -> Color(0xFFE1E5EE); n == game.wrong -> Color(0xFFFFDFDA); else -> Color.White },
                        shape = RoundedCornerShape(if (size >= 5) 10.dp else 16.dp)) {
                        BoxWithConstraints(contentAlignment = Alignment.Center) {
                            val width = maxWidth
                            val font = with(androidx.compose.ui.platform.LocalDensity.current) {
                                (width * (0.90f / text.length)).toSp()
                            }
                            Text(text, fontSize = if (font < 27.sp) font else 27.sp, maxLines = 1,
                                fontWeight = FontWeight.SemiBold,
                                color = when { done -> Color(0xFF828CA3); game.colorful -> game.colors[n-1]; else -> Color.Black })
                            if (game.hint && n == game.target) HintPulse()
                        }
                    }
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!game.won) OutlinedButton(onClick = game::useHint, enabled = !game.hint,
            modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(16.dp)) {
            Text(if (game.hint) "提示中" else "提示", fontSize = 16.sp)
        }
        Button(onClick = game::advance, modifier = Modifier.weight(1f).height(54.dp),
            shape = RoundedCornerShape(16.dp)) {
            Text(if (game.won) "下一关" else "重新开始", fontSize = 16.sp)
        }
    }
    Text("已完成 ${game.target - 1} / ${size * size}     ·     提示 ${game.hintCount} 次", color = Blue)
}

@Composable
private fun HintPulse() {
    val pulse = rememberInfiniteTransition(label = "提示")
    val opacity by pulse.animateFloat(0.14f, 0.68f,
        infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "涂层透明度")
    Box(Modifier.fillMaxSize().background(Color.Gray.copy(alpha = opacity)))
}
