package dev.i360remote.mobile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class OnboardingBullet(
    val icon: ImageVector,
    val title: String,
    val detail: String,
)

private data class OnboardingPage(
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val heroIcon: ImageVector,
    val accent: Color,
    val bullets: List<OnboardingBullet>,
)

private val PAGES = listOf(
    OnboardingPage(
        eyebrow = "01 · BIENVENIDO A INSTAREMOTE",
        title = "Tu móvil y reloj, convertidos en mando GPS",
        subtitle = "Controla tu Insta360 X3 sin mandos extra, añade telemetría GPS y graba audio externo sincronizado.",
        heroIcon = Icons.Rounded.PhotoCamera,
        accent = RecRed,
        bullets = listOf(
            OnboardingBullet(
                Icons.Rounded.Watch,
                "Cualquier reloj Wear OS 3+",
                "Funciona con pantalla táctil y también con bisel giratorio o corona.",
            ),
            OnboardingBullet(
                Icons.Rounded.GpsFixed,
                "GPS en vivo + GPX / CSV",
                "Transmite tu velocidad y ruta a la cámara y guarda el track local.",
            ),
            OnboardingBullet(
                Icons.Rounded.Mic,
                "Audio sincronizado (.m4a)",
                "Usa el micro del móvil, un lavalier USB-C o intercomunicador Bluetooth.",
            ),
        ),
    ),
    OnboardingPage(
        eyebrow = "02 · PREPARA TU CÁMARA",
        title = "Cómo conectar tu Insta360 a la primera",
        subtitle = "Sigue estos 3 pasos rápidos antes de buscar la cámara por Bluetooth:",
        heroIcon = Icons.Rounded.PowerSettingsNew,
        accent = SimAmber,
        bullets = listOf(
            OnboardingBullet(
                Icons.Rounded.PowerSettingsNew,
                "1. Enciende la Insta360",
                "Comprueba que está encendida y cerca de tu teléfono (1–2 metros).",
            ),
            OnboardingBullet(
                Icons.Rounded.Close,
                "2. Cierra la app oficial de Insta360",
                "La cámara solo admite un dispositivo Bluetooth conectado a la vez.",
            ),
            OnboardingBullet(
                Icons.Rounded.Bluetooth,
                "3. Acepta en pantalla si lo pide",
                "En la primera conexión la cámara puede pedir confirmar el enlace.",
            ),
        ),
    ),
    OnboardingPage(
        eyebrow = "03 · PERMISOS EN PRIMER PLANO",
        title = "Privacidad total, 100 % local",
        subtitle = "Tus datos y rutas nunca salen de tu teléfono. Solo pedimos permisos en primer plano:",
        heroIcon = Icons.Rounded.Bluetooth,
        accent = PhotoCyan,
        bullets = listOf(
            OnboardingBullet(
                Icons.Rounded.Bluetooth,
                "Bluetooth cercano",
                "Para detectar, despertar (Wake-on-BLE) y controlar tu cámara.",
            ),
            OnboardingBullet(
                Icons.Rounded.GpsFixed,
                "Ubicación precisa (solo en uso)",
                "Para enviar telemetría GNSS a la cámara. Nunca en segundo plano.",
            ),
            OnboardingBullet(
                Icons.Rounded.NotificationsActive,
                "Notificaciones",
                "Mantiene la grabación y el GPS activos con la pantalla apagada.",
            ),
        ),
    ),
    OnboardingPage(
        eyebrow = "04 · TODO LISTO",
        title = "Empareja tu Insta360 ahora",
        subtitle = "En la pestaña Equipos pulsa «Buscar cámaras cercanas», toca tu X3 XXXXXX y pulsa «Conectar».",
        heroIcon = Icons.AutoMirrored.Rounded.BluetoothSearching,
        accent = SignalGreen,
        bullets = listOf(
            OnboardingBullet(
                Icons.AutoMirrored.Rounded.BluetoothSearching,
                "Emparejamiento en 1 toque",
                "Una vez guardada, podrás conectarte o encenderla (Wake-on-BLE) desde Cámara.",
            ),
            OnboardingBullet(
                Icons.Rounded.Watch,
                "¿Sin cámara cerca ahora?",
                "Puedes activar el Modo Simulación en Equipos para probar toda la app.",
            ),
        ),
    ),
)

@Composable
fun OnboardingScreen(
    onRequestPermissions: () -> Unit,
    onFinishToDevices: () -> Unit,
    onFinishToCamera: () -> Unit,
) {
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    var permsRequested by rememberSaveable { mutableStateOf(false) }
    val page = PAGES[stepIndex]
    val isPermissionsStep = stepIndex == 2
    val isLast = stepIndex == PAGES.lastIndex

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top bar: Brand + Skip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(RecRed),
                )
                Text(
                    text = "InstaRemote",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            if (!isLast) {
                TextButton(onClick = onFinishToCamera) {
                    Text("Saltar", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Center content
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                color = page.accent.copy(alpha = 0.12f),
                shape = CircleShape,
                border = BorderStroke(2.dp, page.accent.copy(alpha = 0.55f)),
                modifier = Modifier.size(78.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = page.heroIcon,
                        contentDescription = null,
                        tint = page.accent,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }

            Text(
                text = page.eyebrow,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                color = SimAmber,
            )

            Text(
                text = page.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
            )

            Text(
                text = page.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(2.dp))

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    page.bullets.forEach { b ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                color = page.accent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(34.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(b.icon, contentDescription = null, tint = page.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = b.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = b.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom indicators + actions
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PAGES.indices.forEach { i ->
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (i == stepIndex) 24.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (i == stepIndex) page.accent else MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            }

            if (isLast) {
                Button(
                    onClick = {
                        if (!permsRequested) onRequestPermissions()
                        onFinishToDevices()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalGreen,
                        contentColor = Color(0xFF052E16),
                    ),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Buscar mi Insta360 ahora", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                OutlinedButton(
                    onClick = onFinishToCamera,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Ir a la pantalla de cámara")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (stepIndex > 0) {
                        OutlinedButton(
                            onClick = { stepIndex -= 1 },
                            modifier = Modifier.height(52.dp),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text("Atrás")
                        }
                    }
                    Button(
                        onClick = {
                            if (isPermissionsStep) {
                                permsRequested = true
                                onRequestPermissions()
                            }
                            stepIndex += 1
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF08090B),
                        ),
                    ) {
                        Text(
                            text = if (isPermissionsStep) "Conceder permisos y seguir" else "Siguiente",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                    }
                }
            }
        }
    }
}
