package com.samqibla.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val PREFS = "samqibla"

class MainActivity : ComponentActivity() {
    private val model: QiblaViewModel by viewModels()

    override fun attachBaseContext(base: Context) {
        val language = base.getSharedPreferences(PREFS, MODE_PRIVATE)
            .getString("lang", "tr")!!
        val locale = Locale(language)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        setContent {
            var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
                )
                enableEdgeToEdge(style, style)
            }
            val colors = if (dark) darkColorScheme(
                primary = Gold, onPrimary = Navy, background = Navy, onBackground = Color.White,
                surfaceVariant = Color(0xFF16244A), onSurfaceVariant = Color.White
            ) else lightColorScheme(
                primary = Color(0xFF8A6D1D), onPrimary = Color.White,
                background = Color(0xFFF7F4EA), onBackground = Navy,
                surfaceVariant = Color(0xFFECE5CF), onSurfaceVariant = Navy
            )
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    var splash by rememberSaveable { mutableStateOf(true) }
                    if (splash) Splash { splash = false }
                    else MainScreen(
                        model,
                        onTheme = {
                            dark = !dark
                            prefs.edit().putBoolean("dark", dark).apply()
                        },
                        onLanguage = {
                            val next = if (prefs.getString("lang", "tr") == "tr") "en" else "tr"
                            prefs.edit().putString("lang", next).apply()
                            recreate()
                        }
                    )
                }
            }
        }
    }

    // Sensors and GPS run only while the app is in the foreground.
    override fun onResume() {
        super.onResume()
        model.start()
    }

    override fun onPause() {
        model.stop()
        super.onPause()
    }
}

@Composable
private fun Splash(onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(1000))
        delay(500)
        onDone()
    }
    Column(
        Modifier.fillMaxSize(),
        Arrangement.Center,
        Alignment.CenterHorizontally
    ) {
        Image(
            painterResource(R.drawable.ic_logo), null,
            Modifier.size(200.dp)
                .scale(0.6f + 0.4f * progress.value)
                .rotate(360f * (1 - progress.value))
        )
        Text(
            "SAMQIBLA 2027", Modifier.alpha(progress.value),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 30.sp, fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun MainScreen(model: QiblaViewModel, onTheme: () -> Unit, onLanguage: () -> Unit) {
    val reading by model.compass.collectAsStateWithLifecycle()
    val location by model.location.collectAsStateWithLifecycle()
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val view = LocalView.current

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        denied = result.isNotEmpty() && result.values.none { it }
        model.refreshLocation()
    }
    fun askPermission() = launcher.launch(
        arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    )
    LaunchedEffect(Unit) {
        if (!asked && !model.location.value.permission) {
            asked = true
            askPermission()
        }
    }

    val place = location.place
    val heading = reading?.let { trueHeading(it, place) }
    val atKaaba = place != null && place.distanceKm < 0.3
    val turn = if (heading != null && place != null && !atKaaba)
        QiblaMath.delta(heading, place.qibla) else null

    // Hysteresis: enter within 3°, leave beyond 6°. Never confirm on a bad sensor.
    var aligned by remember { mutableStateOf(false) }
    val reliable = reading?.let { !needsCalibration(it) && !hasInterference(it, place) } == true
    val nowAligned = turn != null && reliable && abs(turn) <= if (aligned) 6 else 3
    SideEffect { aligned = nowAligned }
    LaunchedEffect(aligned) {
        if (aligned) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    val compass: @Composable (Modifier) -> Unit = { modifier ->
        CompassView(
            heading?.toFloat() ?: 0f,
            // Without a sensor the arrow shows the bearing on a north-up dial.
            if (atKaaba) null else place?.qibla?.toFloat(),
            aligned, modifier
        )
    }
    val status: @Composable () -> Unit = {
        val text = when {
            atKaaba -> stringResource(R.string.at_kaaba)
            aligned -> stringResource(R.string.aligned)
            turn != null && turn > 0 -> stringResource(R.string.turn_right, turn.roundToInt())
            turn != null -> stringResource(R.string.turn_left, (-turn).roundToInt())
            else -> ""
        }
        Text(
            text,
            color = if (aligned) Emerald else MaterialTheme.colorScheme.primary,
            fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
        )
    }
    val warnings: @Composable () -> Unit = {
        if (!model.hasSensor) Warning(stringResource(R.string.no_sensor))
        reading?.let {
            if (needsCalibration(it)) Warning(stringResource(R.string.calibrate))
            if (hasInterference(it, place)) Warning(stringResource(R.string.interference))
            if (it.tilted) Warning(stringResource(R.string.hold_flat))
        }
    }

    if (fullscreen) {
        BackHandler { fullscreen = false }
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
            Arrangement.SpaceBetween, Alignment.CenterHorizontally
        ) {
            TextButton({ fullscreen = false }) { Text(stringResource(R.string.close)) }
            compass(Modifier.weight(1f, fill = false))
            status()
            warnings()
        }
        return
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "SAMQIBLA 2027", Modifier.weight(1f),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 22.sp, fontWeight = FontWeight.Bold
            )
            TextButton(onTheme) { Text(stringResource(R.string.theme)) }
            TextButton(onLanguage) { Text(stringResource(R.string.language)) }
        }

        if (!location.permission) {
            Warning(stringResource(R.string.permission_needed))
            Button({ askPermission() }) { Text(stringResource(R.string.grant_permission)) }
            if (denied) TextButton({
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                )
            }) { Text(stringResource(R.string.open_settings)) }
        } else {
            if (!location.enabled) {
                Warning(stringResource(R.string.location_off))
                Button({
                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }) { Text(stringResource(R.string.enable_location)) }
            }
            if (place == null) Warning(stringResource(R.string.waiting_location))
            else if (place.stale) Warning(stringResource(R.string.stale_location))
        }

        compass(Modifier.fillMaxWidth())
        status()
        warnings()

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                if (location.permission) {
                    model.refreshLocation()
                    fullscreen = true
                } else askPermission()
            }) { Text(stringResource(R.string.find_qibla)) }
            OutlinedButton({ fullscreen = true }) { Text(stringResource(R.string.fullscreen)) }
        }

        val unknown = stringResource(R.string.unknown)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                Info(R.string.qibla_angle, place?.let { "%.1f°".format(it.qibla) } ?: unknown)
                Info(
                    R.string.heading,
                    heading?.takeIf { place != null }
                        ?.let { "${QiblaMath.normalize(it).roundToInt() % 360}°" } ?: unknown
                )
                Info(R.string.distance, place?.let { "%,.0f km".format(it.distanceKm) } ?: unknown)
                Info(R.string.city, place?.city ?: unknown)
                Info(
                    R.string.coordinates,
                    place?.let { "%.4f / %.4f".format(Locale.US, it.lat, it.lon) } ?: unknown
                )
                Info(R.string.declination, place?.let { "%+.1f°".format(it.declination) } ?: unknown)
                Info(
                    R.string.accuracy,
                    stringResource(
                        when (reading?.accuracy) {
                            3 -> R.string.acc_high
                            2 -> R.string.acc_medium
                            1 -> R.string.acc_low
                            null -> R.string.unknown
                            else -> R.string.acc_unreliable
                        }
                    )
                )
            }
        }
    }
}

@Composable
private fun Info(label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(stringResource(label))
        Text(value, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Warning(text: String) {
    Card(Modifier.fillMaxWidth()) {
        Text(text, Modifier.fillMaxWidth().padding(12.dp), textAlign = TextAlign.Center)
    }
}
