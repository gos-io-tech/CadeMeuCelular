package com.gos.cademeucelular.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gos.cademeucelular.data.CadePreferences
import com.gos.cademeucelular.service.AlarmController
import com.gos.cademeucelular.service.AntiTouchChargerService

/**
 * Tela de emergencia exibida inclusive sobre a tela de bloqueio quando o proprietario
 * aciona o Alarme, Palmas, SMS/WhatsApp, Modo Perdido ou Modo Nao Mexa.
 *
 * - Quando NAO ha exigencia de PIN antifurto: exibe botao gigante de alto contraste ("PARAR ALARME AGORA")
 *   e aceita parada imediata por qualquer tecla fisica (Volume +, Volume -, Ligar, Voltar) ou virando o celular.
 * - Quando disparado pelo Modo Nao Mexa com PIN configurado: exige o PIN secreto para impedir desligamento por terceiros.
 */
class LostAlertActivity : ComponentActivity() {

    private var alertMessageState by mutableStateOf("")
    private var alertPhoneState by mutableStateOf("")
    private var alertRequirePinState by mutableStateOf(false)
    private var startedWithAlarmState by mutableStateOf(false)

    private fun readExtrasFromIntent(src: Intent?) {
        alertMessageState = src?.getStringExtra(EXTRA_MESSAGE).orEmpty().ifBlank {
            "Este celular foi acionado pelo proprietario no CadeMeuCelular."
        }
        alertPhoneState = src?.getStringExtra(EXTRA_PHONE).orEmpty().trim()
        alertRequirePinState = src?.getBooleanExtra(EXTRA_REQUIRE_PIN, false) ?: false
        startedWithAlarmState = src?.getBooleanExtra(EXTRA_ALARM_ACTIVE, false) ?: false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtrasFromIntent(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val prefs = CadePreferences(applicationContext)
        val mustValidatePin = alertRequirePinState && prefs.hasLocalTriggerPin
        if (!mustValidatePin && AlarmController.handlePhysicalKey(this, keyCode)) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        readExtrasFromIntent(intent)
        val prefs = CadePreferences(applicationContext)

        setContent {
            val isRinging by AlarmController.isRinging.collectAsState()
            val message = alertMessageState
            val callbackPhone = alertPhoneState
            val mustValidatePin = alertRequirePinState && prefs.hasLocalTriggerPin
            var pinInput by remember { mutableStateOf("") }
            var pinError by remember { mutableStateOf<String?>(null) }

            val bgBrush = if (isRinging) {
                Brush.verticalGradient(listOf(Color(0xFF7F1D1D), Color(0xFF1E0B10), Color(0xFF0A0F1C)))
            } else {
                Brush.verticalGradient(listOf(Color(0xFF064E3B), Color(0xFF0A0F1C)))
            }

            MaterialTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgBrush)
                        .padding(22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isRinging) {
                                Color(0xFFEF4444).copy(alpha = 0.28f)
                            } else {
                                Color(0xFF10B981).copy(alpha = 0.24f)
                            },
                            modifier = Modifier.size(88.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        !isRinging -> Icons.Default.CheckCircle
                                        mustValidatePin -> Icons.Default.Lock
                                        else -> Icons.Default.Warning
                                    },
                                    contentDescription = "Status do alarme",
                                    tint = if (isRinging) Color(0xFFFEE2E2) else Color(0xFF6EE7B7),
                                    modifier = Modifier.size(48.dp),
                                )
                            }
                        }

                        Text(
                            text = when {
                                !isRinging && startedWithAlarmState -> "ALARME SILENCIADO"
                                mustValidatePin -> "ALARME ANTIFURTO"
                                isRinging -> "ALARME TOCANDO!"
                                else -> "AVISO DO PROPRIETÁRIO"
                            },
                            color = Color.White,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                            textAlign = TextAlign.Center,
                        )

                        // Acao principal no topo para silenciar em 1 toque (impossivel errar)
                        if (isRinging && !mustValidatePin) {
                            Button(
                                onClick = {
                                    AlarmController.stopAlarm(this@LostAlertActivity)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF991B1B),
                                ),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(74.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp),
                                )
                                Spacer(Modifier.size(12.dp))
                                Text(
                                    text = "PARAR ALARME AGORA",
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Black,
                                )
                            }

                            Surface(
                                color = Color(0xFF111827).copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "Outras formas rápidas de silenciar:",
                                        color = Color(0xFFFDE68A),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.VolumeOff,
                                            contentDescription = null,
                                            tint = Color(0xFF93C5FD),
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "Aperte qualquer botão lateral (Volume + / - ou Ligar)",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.ScreenRotation,
                                            contentDescription = null,
                                            tint = Color(0xFF6EE7B7),
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "Vire o celular de tela para baixo",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            color = Color(0xFF111827).copy(alpha = 0.9f),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Mensagem",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = message,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    lineHeight = 23.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        if (callbackPhone.isNotBlank()) {
                            Button(
                                onClick = {
                                    val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$callbackPhone"))
                                    runCatching { startActivity(dial) }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF10B981),
                                    contentColor = Color(0xFF042F2E),
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null)
                                Spacer(Modifier.size(10.dp))
                                Text(
                                    text = "Ligar para o dono ($callbackPhone)",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        if (isRinging && mustValidatePin) {
                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = { raw ->
                                    pinInput = raw.filter { it.isDigit() }.take(8)
                                    pinError = null
                                },
                                label = { Text("Digite seu PIN secreto para desarmar", color = Color(0xFFCBD5E1)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFFFCA5A5),
                                    unfocusedBorderColor = Color(0xFF64748B),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (pinError != null) {
                                Text(
                                    text = pinError.orEmpty(),
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Button(
                                onClick = {
                                    if (prefs.verifyLocalTriggerPinWithRateLimit(pinInput)) {
                                        prefs.antiTouchChargerEnabled = false
                                        prefs.antiTouchMotionEnabled = false
                                        AntiTouchChargerService.stop(applicationContext)
                                        AlarmController.stopAlarm(this@LostAlertActivity)
                                        finish()
                                    } else {
                                        pinInput = ""
                                        pinError = "PIN incorreto! A sirene continua ativa."
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF991B1B),
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(60.dp),
                            ) {
                                Icon(Icons.Default.NotificationsOff, contentDescription = null)
                                Spacer(Modifier.size(8.dp))
                                Text("VALIDAR PIN E SILENCIAR", fontSize = 16.sp, fontWeight = FontWeight.Black)
                            }
                        } else if (!isRinging) {
                            Button(
                                onClick = { finish() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF10B981),
                                    contentColor = Color(0xFF042F2E),
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                            ) {
                                Text(text = "Fechar tela", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }

                        Text(
                            text = "Protegido por CadêMeuCelular",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_MESSAGE = "extra_message"
        private const val EXTRA_PHONE = "extra_phone"
        private const val EXTRA_ALARM_ACTIVE = "extra_alarm_active"
        private const val EXTRA_REQUIRE_PIN = "extra_require_pin"

        fun createIntent(
            context: Context,
            message: String,
            callbackPhone: String,
            alarmActive: Boolean,
            requirePin: Boolean = false,
        ): Intent = Intent(context, LostAlertActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_MESSAGE, message)
            putExtra(EXTRA_PHONE, callbackPhone)
            putExtra(EXTRA_ALARM_ACTIVE, alarmActive)
            putExtra(EXTRA_REQUIRE_PIN, requirePin)
        }
    }
}
