package de.privat.kartenfach.ui

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.privat.kartenfach.barcode.BarcodeRenderer
import de.privat.kartenfach.barcode.CodeShape
import de.privat.kartenfach.barcode.Totp
import de.privat.kartenfach.data.Card
import de.privat.kartenfach.data.KIND_TEMPORARY
import de.privat.kartenfach.data.codeFormat
import de.privat.kartenfach.data.formatDate
import de.privat.kartenfach.data.isDynamic
import de.privat.kartenfach.data.isExpired
import de.privat.kartenfach.data.isTotp
import de.privat.kartenfach.ui.theme.DeepGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Der Code springt beim Antippen groß aus der Karte heraus:
 * Kartenfarbe als Hintergrund, Code auf leuchtend weißer Fläche, im Kassenfokus mit voller Helligkeit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodeSheet(
    card: Card,
    checkoutFocus: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val onColor = contentColorFor(card.color)
    val format = card.codeFormat()
    val expired = card.isExpired()

    // TOTP: Code live aus dem eigenen Seed berechnen, jede Sekunde aktualisieren
    val totpConfig = remember(card.totpSecret) { if (card.isTotp()) card.totpSecret?.let { Totp.parse(it) } else null }
    var liveCode by remember(card.id) { mutableStateOf("") }
    var remaining by remember(card.id) { mutableIntStateOf(0) }
    LaunchedEffect(totpConfig) {
        val cfg = totpConfig ?: return@LaunchedEffect
        while (true) {
            liveCode = Totp.code(cfg)
            remaining = Totp.secondsRemaining(cfg)
            kotlinx.coroutines.delay(1000)
        }
    }

    val shownValue = if (totpConfig != null) liveCode else card.number
    val renderable = remember(shownValue, card.format) {
        shownValue.isNotBlank() && BarcodeRenderer.isValid(shownValue, format)
    }

    FullBrightness(enabled = checkoutFocus)

    // „Herausspringen“: Code wächst mit leichtem Federeffekt auf volle Größe
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(card.id) {
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }

    val codeImage by produceState<ImageBitmap?>(initialValue = null, card.imagePath, renderable) {
        val path = card.imagePath
        value = if (!renderable && path != null) {
            withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
        } else null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(card.color),
        contentColor = onColor,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                LogoBox(card.packageName, card.logoPath, card.storeName, card.color, 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        card.storeName,
                        color = onColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (card.label.isNotBlank()) {
                        Text(card.label, color = onColor.copy(alpha = 0.8f), fontSize = 14.sp)
                    }
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (card.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Favorit",
                        tint = onColor,
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "Bearbeiten", tint = onColor)
                }
            }

            if (expired) {
                Notice("Dieser Code ist abgelaufen.", Color(0xFFB3261E))
            } else if (totpConfig != null) {
                Notice("Zeitcode – wird live berechnet. Neuer Code in $remaining s.", Color(0xCC4A1D96))
            } else if (card.isDynamic()) {
                Notice(
                    "Dynamischer Code: Der gespeicherte Stand ist evtl. veraltet. " +
                        "Für Zahlungs- und Einlösecodes die Original-App verwenden.",
                    Color(0xCC17112B),
                )
            }

            Surface(
                color = Color.White,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                        alpha = (((pop.value - 0.6f) / 0.4f).coerceIn(0f, 1f)) * (if (expired) 0.45f else 1f)
                    },
            ) {
                Column(
                    Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val img = codeImage
                    when {
                        renderable -> BarcodeImage(
                            shownValue,
                            format,
                            Modifier.fillMaxWidth(if (format.shape == CodeShape.SQUARE) 0.8f else 1f),
                        )
                        img != null -> {
                            Image(img, contentDescription = "Codebild", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth())
                            Text(
                                "Bildausschnitt – evtl. nur eingeschränkt lesbar",
                                color = Color.Gray,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        else -> Text(
                            "Der gespeicherte Code kann nicht angezeigt werden.",
                            color = Color.Black,
                            textAlign = TextAlign.Center,
                        )
                    }
                    if (shownValue.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            shownValue,
                            color = Color.Black,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            fontSize = if (shownValue.length > 24) 14.sp else 22.sp,
                            letterSpacing = 2.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val validity = when {
                        totpConfig != null -> " · neuer Code in ${remaining}s"
                        card.kind == KIND_TEMPORARY && card.expiresAt != null -> " · gültig bis ${formatDate(card.expiresAt)}"
                        else -> ""
                    }
                    Text(format.displayName + validity, color = Color.Gray, fontSize = 12.sp)
                }
            }

            val pkg = card.packageName
            if (pkg != null) {
                Button(
                    onClick = {
                        if (!openApp(context, pkg)) {
                            Toast.makeText(context, "Die App ist nicht installiert.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepGreen, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("App öffnen – Coupons & Punkte", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun Notice(text: String, background: Color) {
    Text(
        text,
        color = Color.White,
        fontSize = 13.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}
