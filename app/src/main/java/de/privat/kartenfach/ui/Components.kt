package de.privat.kartenfach.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.privat.kartenfach.barcode.BarcodeRenderer
import de.privat.kartenfach.barcode.CodeFormat
import de.privat.kartenfach.data.Logos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Schwarz oder Weiß – je nachdem, was auf der Kartenfarbe besser lesbar ist. */
fun contentColorFor(argb: Int): Color =
    if (Color(argb).luminance() > 0.5f) Color(0xFF151515) else Color.White

/**
 * Logo einer Karte: eigenes Bild → Symbol der verknüpften App → Anfangsbuchstabe.
 */
@Composable
fun LogoBox(
    packageName: String?,
    logoPath: String?,
    name: String,
    color: Int,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, packageName, logoPath) {
        value = Logos.load(context, packageName, logoPath)
    }
    val shape = RoundedCornerShape(size * 0.27f)
    val bmp = bitmap
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(if (bmp != null) Color.White else Color.Black.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            val image = remember(bmp) { bmp.asImageBitmap() }
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                text = name.trim().take(1).uppercase(),
                color = contentColorFor(color),
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp,
            )
        }
    }
}

/** Kompakte Kartenzeile: Logo, Name, zweite Zeile, rechts optionale Aktionen. */
@Composable
fun CardRow(
    storeName: String,
    subtitle: String,
    color: Int,
    packageName: String?,
    logoPath: String?,
    favorite: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.(Color) -> Unit = {},
) {
    val onColor = contentColorFor(color)
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(color))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoBox(packageName, logoPath, storeName, color, 46.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    storeName.ifBlank { "Neue Karte" },
                    color = onColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (favorite) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.Star, contentDescription = "Favorit", tint = onColor, modifier = Modifier.size(15.dp))
                }
            }
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    color = onColor.copy(alpha = 0.8f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing(onColor)
    }
}

/** Zeichnet den Barcode (im Hintergrund berechnet). */
@Composable
fun BarcodeImage(content: String, format: CodeFormat, modifier: Modifier = Modifier) {
    val bitmap by produceState<Bitmap?>(initialValue = null, content, format) {
        value = withContext(Dispatchers.Default) { BarcodeRenderer.render(content, format) }
    }
    val bmp = bitmap
    if (bmp != null) {
        val image = remember(bmp) { bmp.asImageBitmap() }
        Image(
            bitmap = image,
            contentDescription = "Barcode ${format.displayName}",
            contentScale = ContentScale.Fit,
            // Keine Weichzeichnung, damit die Striche scharf bleiben
            filterQuality = FilterQuality.None,
            modifier = modifier.aspectRatio(bmp.width.toFloat() / bmp.height),
        )
    }
}

/** Display auf volle Helligkeit und nicht ausgehen lassen, solange der Code gezeigt wird. */
@Composable
fun FullBrightness(enabled: Boolean = true) {
    if (!enabled) return
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = context.findActivity()?.window
        val previous = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window?.let { w ->
            w.attributes = w.attributes.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
            }
            w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.let { w ->
                w.attributes = w.attributes.apply { screenBrightness = previous }
                w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Öffnet eine installierte App. Gibt false zurück, wenn sie nicht (mehr) installiert ist. */
fun openApp(context: Context, packageName: String): Boolean {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
    return true
}

/** Anzeigename einer installierten App, oder null. */
fun appLabel(context: Context, packageName: String): String? = try {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
} catch (e: Exception) {
    null
}
