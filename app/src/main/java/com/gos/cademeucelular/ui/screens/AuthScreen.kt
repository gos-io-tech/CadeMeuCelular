package com.gos.cademeucelular.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gos.cademeucelular.CadeUiState
import com.gos.cademeucelular.ui.components.CadeBrandIcon
import com.gos.cademeucelular.ui.theme.BgCard
import com.gos.cademeucelular.ui.theme.BgDeep
import com.gos.cademeucelular.ui.theme.BorderSubtle
import com.gos.cademeucelular.ui.theme.CyanAccent
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
import com.gos.cademeucelular.ui.theme.TextPrimary
import com.gos.cademeucelular.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun AuthScreen(
    state: CadeUiState,
    onSignIn: (email: String, password: String) -> Unit,
    onSignUp: (email: String, password: String, name: String, trustedName: String, trustedPhone: String) -> Unit,
    onResetPassword: (email: String) -> Unit,
    onOpenHelp: () -> Unit = {},
) {
    var isCreateMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var trustedName by remember { mutableStateOf("") }
    var trustedPhone by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val ptBr = Locale("pt", "BR")
    val pass24hFormatted = String.format(ptBr, "R$ %.0f", state.appConfig.pass24hPriceBrl)
    val annualFormatted = String.format(ptBr, "R$ %.0f/ano", state.appConfig.annualPriceBrl)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0E1B2E), BgDeep)))
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(14.dp))

            CadeBrandIcon(size = 86.dp)

            Text(
                text = "CadêMeuCelular",
                color = TextPrimary,
                fontSize = 27.sp,
                fontWeight = FontWeight.ExtraBold,
            )

            Text(
                text = "Encontre seu celular no silencioso, peça ajuda com o Botão SOS e proteja sua família de qualquer navegador.",
                color = TextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = EmeraldPrimary.copy(alpha = 0.11f),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "${state.appConfig.trialDays} dias grátis (Encontrar Celular + Botão SOS) • Planos Pix a partir de $pass24hFormatted (24h) ou $annualFormatted",
                        color = EmeraldPrimary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = BgCard,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ModeChip(
                            text = "Entrar",
                            selected = !isCreateMode,
                            onClick = { isCreateMode = false },
                            modifier = Modifier.weight(1f),
                        )
                        ModeChip(
                            text = "Criar Conta",
                            selected = isCreateMode,
                            onClick = { isCreateMode = true },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (isCreateMode) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Seu nome") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("E-mail válido") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Senha (mín. 6 caracteres)") },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Alternar visibilidade da senha",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (isCreateMode) {
                        OutlinedTextField(
                            value = trustedName,
                            onValueChange = { trustedName = it },
                            label = { Text("Contato Anjo (opcional)") },
                            placeholder = { Text("Ex: Esposa, Mãe, Irmão") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = trustedPhone,
                            onValueChange = { trustedPhone = it },
                            label = { Text("Telefone do Contato Anjo (opcional)") },
                            placeholder = { Text("Ex: (11) 99999-9999") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Button(
                        onClick = {
                            if (isCreateMode) {
                                onSignUp(email, password, displayName, trustedName, trustedPhone)
                            } else {
                                onSignIn(email, password)
                            }
                        },
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = Color(0xFF042F2E),
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        if (state.isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Text(
                                text = if (isCreateMode) "Ativar Proteção Grátis" else "Entrar e Proteger Aparelho",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                        }
                    }

                    if (!isCreateMode) {
                        TextButton(
                            onClick = { onResetPassword(email) },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) {
                            Text("Esqueci minha senha", color = CyanAccent)
                        }
                    }
                }
            }

            TextButton(onClick = onOpenHelp) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = "Conhecer todas as funcionalidades (Ajuda)",
                    color = CyanAccent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            }

            state.snapshot?.let { snap ->
                Text(
                    text = "Aparelho detectado: ${snap.alias} • ${snap.androidVersion}",
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ModeChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) EmeraldPrimary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
        border = if (selected) BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)) else null,
        modifier = modifier.height(42.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                color = if (selected) EmeraldPrimary else TextSecondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 14.sp,
            )
        }
    }
}
