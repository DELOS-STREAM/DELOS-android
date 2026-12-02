package com.limelight.shell.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.limelight.R
import com.limelight.shell.data.LocalArtwork
import com.limelight.shell.data.PhoneKeyPage
import com.limelight.shell.data.PhoneKeyReceiver
import com.limelight.shell.data.SteamGridDbClient
import com.limelight.shell.data.phoneKeyQr
import com.limelight.shell.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException
import java.net.Inet4Address
import java.util.concurrent.TimeUnit
import kotlin.math.floor

@Composable
internal fun PhoneKeyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val res = textResources()
    val artwork = LocalArtwork.current
    val colors = LocalDelosColors.current
    var round by remember { mutableIntStateOf(0) }
    val status = remember(round) { MutableStateFlow<PhoneKeyReceiver.State?>(null) }
    val state by status.collectAsState()
    var receiver by remember(round) { mutableStateOf<PhoneKeyReceiver?>(null) }
    var seconds by remember(round) { mutableIntStateOf(300) }
    DisposableEffect(round, artwork, res) {
        val address = localAddress(context)
        val deviceName = Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
            ?.takeIf { it.isNotBlank() } ?: Build.MODEL
        val phone = PhoneKeyPage(res, deviceName, colors.baseHue, colors.accentHue, colors.accent2Hue,
            if (colors.dark) colors.bg.phoneCss() else "#0b0f17", colors.accent.phoneCss(), colors.onAccent.phoneCss()) {
            phoneFont(res, R.font.unbounded, "Unbounded") + phoneFont(res, R.font.figtree, "Figtree") // l10n-ignore
        }
        val session = address?.let {
            try {
                PhoneKeyReceiver.open(it, phone::render,
                    { key -> SteamGridDbClient(key, artwork.http).acceptsKey() },
                    { key -> artwork.apiKey = key }, { status.value = it })
            } catch (_: IOException) { null }
        }
        receiver = session
        onDispose { session?.close() }
    }
    LaunchedEffect(receiver, state) {
        val session = receiver ?: return@LaunchedEffect
        if (state == PhoneKeyReceiver.State.SAVED || state == PhoneKeyReceiver.State.EXPIRED) return@LaunchedEffect
        while (true) {
            val remaining = session.endsAt - TimeUnit.NANOSECONDS.toMillis(System.nanoTime())
            seconds = ((remaining + 999).coerceAtLeast(0) / 1000).toInt()
            if (remaining <= 0) break
            delay(((remaining - 1) % 1000) + 1)
        }
    }
    val liveCode = receiver != null && (state == null || state == PhoneKeyReceiver.State.REJECTED)
    val (message, glyph, tint) = when {
        receiver == null -> Triple(R.string.phone_key_no_network, Symbols.WARNING, StatusColors.warn)
        state == PhoneKeyReceiver.State.CHECKING -> Triple(R.string.phone_key_checking, null, colors.text2)
        state == PhoneKeyReceiver.State.SAVED -> Triple(R.string.phone_key_saved, Symbols.CHECK_CIRCLE, StatusColors.ok)
        state == PhoneKeyReceiver.State.REJECTED -> Triple(R.string.phone_key_rejected, Symbols.WARNING, StatusColors.warn)
        state == PhoneKeyReceiver.State.EXPIRED -> Triple(R.string.phone_key_expired, Symbols.TIMER, StatusColors.warn)
        else -> Triple(R.string.phone_key_waiting, null, colors.text2)
    }
    val action = remember { FocusRequester() }
    InitialFocus(action)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val stacked = maxWidth < 1412.px
        CenterColumn(gap = 36f) {
            // A smaller title than the shared Heading: the QR code and the steps are the point of this screen, and the title stays clear of the status bar
            Column(Modifier.padding(top = 56.px).staggerEntrance(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.px)) {
                BasicText(res.getString(R.string.phone_key_title), style = TextStyle(color = colors.text, fontFamily = Unbounded, fontWeight = FontWeight.SemiBold, fontSize = 42.tpx, textAlign = TextAlign.Center))
                BasicText(res.getString(R.string.phone_key_note), Modifier.widthIn(max = 1100.px), style = TextStyle(color = colors.text2, fontFamily = Figtree, fontSize = 24.tpx, textAlign = TextAlign.Center))
            }
            val body: @Composable () -> Unit = {
                val url = receiver?.url
                QrCard(url, liveCode)
                val card = RoundedCornerShape(32.px)
                Column(
                    // As tall as the QR card beside it
                    Modifier.width(900.px).height(360.px).clip(card).glass(colors.surface).border(1.px, colors.line, card)
                        .padding(horizontal = 52.px, vertical = 44.px),
                    verticalArrangement = Arrangement.spacedBy(26.px, Alignment.CenterVertically),
                ) {
                    PhoneStep(1, res.getString(R.string.phone_key_step_open), url)
                    PhoneStep(2, res.getString(R.string.phone_key_step_paste))
                    PhoneStep(3, res.getString(R.string.phone_key_step_save))
                }
            }
            if (stacked) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(32.px)) { body() }
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(56.px)) { body() }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.px)) {
                Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.px)) {
                    if (glyph == null) Spinner(30f) else Symbol(glyph, 34.tpx, tint)
                    BasicText(res.getString(message), style = TextStyle(color = tint, fontFamily = Figtree, fontSize = 26.tpx, textAlign = TextAlign.Center))
                }
                if (receiver != null && state != PhoneKeyReceiver.State.SAVED && state != PhoneKeyReceiver.State.EXPIRED) {
                    val remaining = res.getString(R.string.phone_key_countdown, seconds / 60, seconds % 60)
                    BasicText(remaining, style = TextStyle(color = colors.text3, fontFamily = Figtree, fontSize = 22.tpx))
                }
            }
            val expired = state == PhoneKeyReceiver.State.EXPIRED
            val saved = state == PhoneKeyReceiver.State.SAVED
            PillButton(res.getString(when {
                expired -> R.string.phone_key_renew
                saved -> R.string.phone_key_page_saved_action
                receiver == null -> R.string.shell_hint_back
                else -> R.string.pairing_cancel
            }), if (expired) Symbols.KEY else if (saved) Symbols.CHECK_CIRCLE else Symbols.CLOSE,
                { if (expired) round++ else { receiver?.close(); onBack() } }, Modifier.focusRequester(action))
        }
    }
}

@Composable
private fun PhoneStep(number: Int, text: String, url: String? = null) {
    val colors = LocalDelosColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(20.px)) {
        // The step number: a small accent disc, like the selected badge of a device circle
        Box(Modifier.size(44.px).clip(CircleShape).background(colors.accent), contentAlignment = Alignment.Center) {
            BasicText(number.toString(), style = TextStyle(color = colors.onAccent, fontFamily = Unbounded, fontWeight = FontWeight.SemiBold, fontSize = 20.tpx))
        }
        Column(Modifier.padding(top = 6.px), verticalArrangement = Arrangement.spacedBy(14.px)) {
            BasicText(text, style = TextStyle(color = colors.text2, fontFamily = Figtree, fontSize = 24.tpx))
            if (url != null) {
                val shape = RoundedCornerShape(18.px)
                BasicText(url, Modifier.clip(shape).glass(colors.surface2).border(1.px, colors.line, shape).padding(horizontal = 20.px, vertical = 12.px),
                    style = TextStyle(color = colors.accent2, fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 22.tpx, fontFeatureSettings = "tnum"))
            }
        }
    }
}

@Composable
private fun QrCard(url: String?, active: Boolean) {
    val code = remember(url) { url?.let(::phoneKeyQr) }
    val shape = RoundedCornerShape(32.px)
    Canvas(Modifier.size(360.px).alpha(if (active) 1f else .25f).clip(shape).background(Color(0xFFF4F1EA)).padding(26.px)) {
        if (code != null) {
            val cell = floor(size.minDimension / code.width).coerceAtLeast(1f)
            val inset = floor((size.minDimension - code.width * cell) / 2f)
            for (y in 0 until code.height) for (x in 0 until code.width) if (code[x, y]) {
                drawRect(Color.Black, Offset(inset + x * cell, inset + y * cell), Size(cell, cell))
            }
        }
    }
}

private fun Color.phoneCss() = "#%06x".format(java.util.Locale.ROOT, toArgb() and 0xffffff)

private fun phoneFont(res: android.content.res.Resources, id: Int, name: String): String {
    val data = res.openRawResource(id).use { java.util.Base64.getEncoder().encodeToString(it.readBytes()) }
    return "@font-face{font-family:$name;src:url(data:font/ttf;base64,$data) format('truetype');font-weight:100 900;font-display:swap}"
}

@Suppress("DEPRECATION") // Wi-Fi or Ethernet can coexist with a VPN or cellular default.
private fun localAddress(context: Context): Inet4Address? {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
    return (listOfNotNull(manager.activeNetwork) + manager.allNetworks).firstNotNullOfOrNull { network ->
        val caps = manager.getNetworkCapabilities(network) ?: return@firstNotNullOfOrNull null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
            return@firstNotNullOfOrNull null
        }
        manager.getLinkProperties(network)?.linkAddresses?.map { it.address }
            ?.filterIsInstance<Inet4Address>()?.firstOrNull { it.isSiteLocalAddress }
    }
}
