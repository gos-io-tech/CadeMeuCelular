package com.gos.cademeucelular.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gos.cademeucelular.CadeUiState
import com.gos.cademeucelular.data.WhatsAppConfigHelper
import com.gos.cademeucelular.ui.theme.BgCard
import com.gos.cademeucelular.ui.theme.BgCardElevated
import com.gos.cademeucelular.ui.theme.CyanAccent
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
import com.gos.cademeucelular.ui.theme.TextPrimary
import com.gos.cademeucelular.ui.theme.TextSecondary

@Composable
fun VaultScreen(
    state: CadeUiState,
    onSaveVault: (alias: String, imei: String, invoice: String, trustedName: String, trustedPhone: String) -> Unit,
    onSaveWhatsApp: (enabled: Boolean, primaryPhone: String, secondaryPhone: String, pin: String) -> Unit,
    onOpenWhatsAppBot: (String) -> Unit,
    onShareEmergencyKit: (String) -> Unit,
) {
    var alias by remember { mutableStateOf("") }
    var imei by remember { mutableStateOf("") }
    var invoice by remember { mutableStateOf("") }
    var trustedName by remember { mutableStateOf("") }
    var trustedPhone by remember { mutableStateOf("") }

    var waEnabled by remember { mutableStateOf(false) }
    var waPrimaryPhone by remember { mutableStateOf("") }
    var waSecondaryPhone by remember { mutableStateOf("") }
    var waPin by remember { mutableStateOf("") }

    LaunchedEffect(state.device?.deviceId, state.profile?.uid) {
        alias = state.device?.alias.orEmpty().ifBlank { state.snapshot?.alias.orEmpty() }
        imei = state.device?.imeiManual.orEmpty()
        invoice = state.device?.invoiceNote.orEmpty()
        trustedName = state.profile?.trustedContactName.orEmpty()
        trustedPhone = state.profile?.trustedContactPhone.orEmpty()
    }

    LaunchedEffect(
        state.profile?.uid,
        state.profile?.whatsappEnabled,
        state.profile?.whatsappPhones,
    ) {
        val prof = state.profile ?: return@LaunchedEffect
        waEnabled = prof.whatsappEnabled
        waPrimaryPhone = prof.whatsappPhones.getOrNull(0).orEmpty()
        waSecondaryPhone = prof.whatsappPhones.getOrNull(1).orEmpty()
    }

    val snap = state.snapshot
    val dev = state.device
    val botUrl = remember(state.appConfig.botWhatsApp, state.appConfig.supportWhatsApp) {
        WhatsAppConfigHelper.buildBotChatUrl(
            state.appConfig.botWhatsApp.ifBlank { state.appConfig.supportWhatsApp },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Identificacao automatica do hardware (Android 10..16 Play-safe)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, tint = CyanAccent)
                    Text("Identidade Automatica do Aparelho", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                InfoLine("Fabricante / Modelo", "${dev?.manufacturer ?: snap?.manufacturer ?: "-"} ${dev?.model ?: snap?.model ?: ""}".trim())
                InfoLine("Sistema", "${dev?.androidVersion ?: snap?.androidVersion ?: "-"} (API ${dev?.sdkInt ?: snap?.sdkInt ?: 0})")
                InfoLine("Operadora / Chip", dev?.carrierName ?: snap?.carrierName ?: "-")
                InfoLine("ID Unico CadeMeuCelular", dev?.deviceId ?: snap?.deviceId ?: "-")
                InfoLine("Assinatura SIM (anti-troca)", (dev?.simHash ?: snap?.simHash).orEmpty().ifBlank { "Sem chip detectado" })
                InfoLine("Conta vinculada", state.profile?.email.orEmpty())
            }
        }

        // Comandos Remotos via WhatsApp (Cloud API)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = EmeraldPrimary)
                        Text("Comandos por WhatsApp", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    Switch(
                        checked = waEnabled,
                        onCheckedChange = { waEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF042F2E),
                            checkedTrackColor = EmeraldPrimary,
                        ),
                    )
                }

                Text(
                    text = "Dispare comandos pelo WhatsApp oficial do CadeMeuCelular usando seu numero autorizado (ou o de um familiar) e um PIN secreto — sem precisar abrir o painel web.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )

                OutlinedTextField(
                    value = waPrimaryPhone,
                    onValueChange = { waPrimaryPhone = it },
                    label = { Text("Seu WhatsApp (DDD + numero)") },
                    placeholder = { Text("Ex: 11999998888") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = waSecondaryPhone,
                    onValueChange = { waSecondaryPhone = it },
                    label = { Text("WhatsApp de emergencia / Anjo (opcional)") },
                    placeholder = { Text("Ex: 11988887777") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = waPin,
                    onValueChange = { input -> waPin = input.filter { it.isDigit() }.take(8) },
                    label = {
                        Text(
                            if (state.profile?.whatsappPinConfigured == true) {
                                "PIN secreto (ja configurado — digite para alterar)"
                            } else {
                                "PIN secreto (4 a 8 digitos)"
                            },
                        )
                    },
                    placeholder = { Text("Ex: 4829") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BgCardElevated,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text("Comandos aceitos no WhatsApp:", color = CyanAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "localizar PIN • tocar PIN • parar PIN • bloquear PIN • perdido PIN • achei PIN • status PIN • mensagem PIN texto",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                        )
                    }
                }

                Button(
                    onClick = {
                        onSaveWhatsApp(waEnabled, waPrimaryPhone, waSecondaryPhone, waPin)
                        waPin = ""
                    },
                    enabled = !state.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color(0xFF042F2E),
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Salvar Comandos WhatsApp", fontWeight = FontWeight.Bold)
                }

                if (botUrl != null) {
                    OutlinedButton(
                        onClick = { onOpenWhatsAppBot(botUrl) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Abrir Bot do CadeMeuCelular no WhatsApp")
                    }
                }
            }
        }

        // Cofre B.O. / Celular Seguro
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Cofre B.O. & Celular Seguro (Gov.br)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    text = "O Android bloqueia leitura automatica de IMEI por apps da Play Store. Disque *#06# no discador e salve aqui para ter tudo pronto no painel Web em caso de roubo.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )

                OutlinedTextField(
                    value = alias,
                    onValueChange = { alias = it },
                    label = { Text("Apelido do aparelho") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = imei,
                    onValueChange = { imei = it },
                    label = { Text("IMEI 1 / IMEI 2 (digite *#06#)") },
                    placeholder = { Text("Ex: 354812091234567") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = invoice,
                    onValueChange = { invoice = it },
                    label = { Text("Nota Fiscal / Numero de Serie / Cor") },
                    placeholder = { Text("Ex: NF 981234 - Samsung S23 Preto") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = trustedName,
                    onValueChange = { trustedName = it },
                    label = { Text("Contato Anjo (para devolucao)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = trustedPhone,
                    onValueChange = { trustedPhone = it },
                    label = { Text("Telefone do Contato Anjo") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = { onSaveVault(alias, imei, invoice, trustedName, trustedPhone) },
                    enabled = !state.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color(0xFF042F2E),
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Salvar no Cofre na Nuvem", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        val summary = buildString {
                            appendLine("=== KIT DE EMERGENCIA — CADEMEUCELULAR ===")
                            appendLine("Aparelho: ${alias.ifBlank { snap?.alias.orEmpty() }}")
                            appendLine("Modelo: ${snap?.manufacturer.orEmpty()} ${snap?.model.orEmpty()}")
                            appendLine("IMEI: ${imei.ifBlank { "Nao informado" }}")
                            appendLine("Nota/Serie: ${invoice.ifBlank { "Nao informado" }}")
                            appendLine("Operadora: ${snap?.carrierName.orEmpty()}")
                            appendLine("Contato Anjo: $trustedName ($trustedPhone)")
                            appendLine("Painel Web: ${state.appConfig.webPanelUrl}")
                        }
                        onShareEmergencyKit(summary)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Compartilhar ficha de emergencia")
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = BgCardElevated,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(label, color = TextSecondary, fontSize = 11.sp)
            Text(value, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}
