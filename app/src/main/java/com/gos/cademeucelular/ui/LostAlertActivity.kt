package com.gos.cademeucelular.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gos.cademeucelular.service.AlarmController

/**
 * Tela de emergencia exibida inclusive sobre a tela de bloqueio quando o proprietario
 * aciona o Alarme, Modo Perdido ou envia uma Mensagem na Tela pelo painel Web PWA.
 */
class LostAlertActivity : ComponentActivity() {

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

        val message = intent.getStringExtra(EXTRA_MESSAGE).orEmpty().ifBlank {
            "Este celular foi marcado como PERDIDO pelo proprietario. Por favor, entre em contato para devolucao."
        }
        val callbackPhone = intent.getStringExtra(EXTRA_PHONE).orEmpty().trim()

        setContent {
            val isRinging by AlarmController.isRinging.collectAsState()

            MaterialTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF450A0A), Color(0xFF0A0F1C)),
                            ),
                        )
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFEF4444).copy(alpha = 0.22f),
                            modifier = Modifier.size(92.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Alerta de celular perdido",
                                    tint = Color(0xFFFCA5A5),
                                    modifier = Modifier.size(50.dp),
                                )
                            }
                        }

                        Text(
                            text = "CELULAR PERDIDO",
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.5.sp,
                            textAlign = TextAlign.Center,
                        )

                        Surface(
                            color = Color(0xFF111827).copy(alpha = 0.9f),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "Mensagem do proprietario",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = message,
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    lineHeight = 25.sp,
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
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        if (isRinging) {
                            OutlinedButton(
                                onClick = { AlarmController.stopAlarm(this@LostAlertActivity) },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                            ) {
                                Icon(
                                    Icons.Default.NotificationsOff,
                                    contentDescription = null,
                                    tint = Color(0xFFFCA5A5),
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = "Silenciar Alarme",
                                    color = Color(0xFFFCA5A5),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = { finish() },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Text(text = "Fechar aviso", color = Color(0xFFCBD5E1))
                            }
                        }

                        Text(
                            text = "Protegido por CadeMeuCelular",
                            color = Color(0xFF64748B),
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

        fun createIntent(
            context: Context,
            message: String,
            callbackPhone: String,
            alarmActive: Boolean,
        ): Intent = Intent(context, LostAlertActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_MESSAGE, message)
            putExtra(EXTRA_PHONE, callbackPhone)
            putExtra(EXTRA_ALARM_ACTIVE, alarmActive)
        }
    }
}
