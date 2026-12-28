package com.gos.cademeucelular.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gos.cademeucelular.CadeUiState
import com.gos.cademeucelular.data.ImeiHelper
import com.gos.cademeucelular.ui.theme.AmberWarn
import com.gos.cademeucelular.ui.theme.BgCard
import com.gos.cademeucelular.ui.theme.BgCardElevated
import com.gos.cademeucelular.ui.theme.BorderSubtle
import com.gos.cademeucelular.ui.theme.CyanAccent
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
import com.gos.cademeucelular.ui.theme.TextPrimary
import com.gos.cademeucelular.ui.theme.TextSecondary
import com.gos.cademeucelular.ui.theme.WhatsAppGreen

@Composable
fun VaultScreen(
    state: CadeUiState,
    onSaveVault: (alias: String, imei: String, invoice: String, trustedName: String, trustedPhone: String) -> Unit,
    onSaveDirectTriggers: (
        smsEnabled: Boolean,
        whatsappLocalEnabled: Boolean,
        pin: String,
        emailOnSave: Boolean,
        backupPhone: String,
    ) -> Unit,
    onSendTriggersWhatsApp: (phone: String, pin: String, smsEnabled: Boolean, whatsappEnabled: Boolean) -> Unit,
    onSendTriggersSms: (phone: String, pin: String, smsEnabled: Boolean, whatsappEnabled: Boolean) -> Unit,
    onRequestSmsPermission: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onRebindWhatsAppListener: () -> Unit,
    onOpenAppDetailsSettings: () -> Unit,
    onPickInvoicePhoto: () -> Unit,
    onShareInvoicePhoto: () -> Unit,
    onDialPhone: (String) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onShareEmergencyKit: (String) -> Unit,
    onOpenImeiDialer: () -> Unit,
    onOpenAboutPhone: () -> Unit,
    onRequestAutoReadImei: () -> Unit,
    onNotify: (String) -> Unit,
    autoDetectedImei: String = "",
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var alias by remember { mutableStateOf("") }
    var imei by remember { mutableStateOf("") }
    var invoice by remember { mutableStateOf("") }
    var trustedName by remember { mutableStateOf("") }
    var trustedPhone by remember { mutableStateOf("") }

    var smsEnabled by remember { mutableStateOf(state.directTriggers.smsTriggerEnabled) }
    var waLocalEnabled by remember { mutableStateOf(state.directTriggers.whatsappLocalTriggerEnabled) }
    var localPin by remember { mutableStateOf(state.directTriggers.savedLocalPin) }
    var emailTriggersOnSave by remember { mutableStateOf(state.directTriggers.emailDirectTriggersOnSave) }
    var backupPhone by remember {
        mutableStateOf(
            state.directTriggers.triggerBackupRecipientPhone.ifBlank {
                state.profile?.trustedContactPhone.orEmpty()
            },
        )
    }

    LaunchedEffect(state.device?.deviceId, state.profile?.uid) {
        alias = state.device?.alias.orEmpty().ifBlank { state.snapshot?.alias.orEmpty() }
        imei = state.device?.imeiManual.orEmpty()
        invoice = state.device?.invoiceNote.orEmpty()
        trustedName = state.profile?.trustedContactName.orEmpty()
        trustedPhone = state.profile?.trustedContactPhone.orEmpty()
        if (backupPhone.isBlank() && !state.profile?.trustedContactPhone.isNullOrBlank()) {
            backupPhone = state.profile?.trustedContactPhone.orEmpty()
        }
    }

    LaunchedEffect(autoDetectedImei) {
        if (autoDetectedImei.isNotBlank()) {
            imei = autoDetectedImei
        }
    }

    LaunchedEffect(
        state.directTriggers.smsTriggerEnabled,
        state.directTriggers.whatsappLocalTriggerEnabled,
        state.directTriggers.savedLocalPin,
        state.directTriggers.emailDirectTriggersOnSave,
        state.directTriggers.triggerBackupRecipientPhone,
    ) {
        smsEnabled = state.directTriggers.smsTriggerEnabled
        waLocalEnabled = state.directTriggers.whatsappLocalTriggerEnabled
        emailTriggersOnSave = state.directTriggers.emailDirectTriggersOnSave
        if (localPin.isBlank() && state.directTriggers.savedLocalPin.isNotBlank()) {
            localPin = state.directTriggers.savedLocalPin
        }
        if (backupPhone.isBlank() && state.directTriggers.triggerBackupRecipientPhone.isNotBlank()) {
            backupPhone = state.directTriggers.triggerBackupRecipientPhone
        }
    }

    val snap = state.snapshot
    val dev = state.device

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Gatilhos Diretos: SMS Offline + WhatsApp Pessoal (sem Meta Cloud API)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.Sms, contentDescription = null, tint = EmeraldPrimary)
                    Text("Gatilhos Diretos (SMS & WhatsApp)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                Text(
                    text = "Sem bot nem servidor intermediário: peça a qualquer amigo ou familiar para enviar um SMS (funciona até sem internet!) ou mensagem no seu WhatsApp pessoal com o comando + PIN. Funciona mesmo no modo silencioso.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )

                // SMS Offline toggle + permissao
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BgCardElevated,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("SMS Offline (sem internet)", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Executa comandos por SMS e responde com link do Google Maps + bateria.",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                )
                            }
                            Switch(
                                checked = smsEnabled,
                                onCheckedChange = { smsEnabled = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF042F2E),
                                    checkedTrackColor = EmeraldPrimary,
                                ),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (state.permissions.hasSms) Icons.Default.CheckCircle else Icons.Default.Sms,
                                    contentDescription = null,
                                    tint = if (state.permissions.hasSms) EmeraldPrimary else AmberWarn,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (state.permissions.hasSms) "Permissão de SMS liberada" else "Permissão de SMS pendente",
                                    color = if (state.permissions.hasSms) EmeraldPrimary else AmberWarn,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            if (!state.permissions.hasSms) {
                                TextButton(onClick = onRequestSmsPermission) {
                                    Text("Liberar SMS", color = CyanAccent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // WhatsApp Pessoal toggle + NotificationListenerService
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BgCardElevated,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("WhatsApp Pessoal (notificações)", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Lê apenas notificações com prefixo CadeMeuCelular_ ou CMC_ no WhatsApp.",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                )
                            }
                            Switch(
                                checked = waLocalEnabled,
                                onCheckedChange = { waLocalEnabled = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF042F2E),
                                    checkedTrackColor = EmeraldPrimary,
                                ),
                            )
                        }
                        val waReady = state.permissions.hasNotificationAccess && state.directTriggers.isWhatsAppListenerConnected
                        val waNeedsRebind = state.permissions.hasNotificationAccess && !state.directTriggers.isWhatsAppListenerConnected
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = if (waReady) Icons.Default.CheckCircle else Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (waReady) EmeraldPrimary else AmberWarn,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = when {
                                        waReady -> "Ouvinte WhatsApp conectado e ativo"
                                        waNeedsRebind -> "Permissão ativa, mas ouvinte desconectado"
                                        else -> "Acesso a notificações pendente"
                                    },
                                    color = if (waReady) EmeraldPrimary else AmberWarn,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            if (!state.permissions.hasNotificationAccess) {
                                TextButton(onClick = onOpenNotificationAccessSettings) {
                                    Text("Ativar", color = CyanAccent, fontWeight = FontWeight.Bold)
                                }
                            } else if (waNeedsRebind) {
                                TextButton(onClick = onRebindWhatsAppListener) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Reconectar", color = CyanAccent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (waNeedsRebind) {
                            Text(
                                text = "Após instalar/atualizar o APK, o Android pode pausar o ouvinte. Toque em 'Reconectar' ou desative e reative o CadêMeuCelular em Acesso a Notificações.",
                                color = AmberWarn,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            )
                            TextButton(onClick = onOpenNotificationAccessSettings) {
                                Text("Abrir Acesso a Notificações", color = CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (state.directTriggers.lastWhatsAppDebugEvent.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = BgCard,
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Último evento WhatsApp: ${state.directTriggers.lastWhatsAppDebugEvent}",
                                    color = CyanAccent,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                        }

                        if (!state.permissions.hasNotificationAccess) {
                            Text(
                                text = "Dica Android 13+: se a chave aparecer bloqueada em cinza ao instalar via APK, abra Info do App → menu ⋮ (canto superior direito) → Permitir configurações restritas.",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            )
                            OutlinedButton(
                                onClick = onOpenAppDetailsSettings,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Abrir Info do App (Configurações Restritas)", fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Estado claro do PIN: salvo e ativo vs editado (nao salvo) vs pendente
                val savedPin = state.directTriggers.savedLocalPin
                val typedPin = localPin.trim()
                val hasSavedPin = state.directTriggers.hasLocalTriggerPin
                val isPinEdited = typedPin.isNotEmpty() && typedPin != savedPin
                val isPinSavedAndActive = hasSavedPin && !isPinEdited
                val hasPendingTriggerChanges = isPinEdited ||
                    smsEnabled != state.directTriggers.smsTriggerEnabled ||
                    waLocalEnabled != state.directTriggers.whatsappLocalTriggerEnabled ||
                    emailTriggersOnSave != state.directTriggers.emailDirectTriggersOnSave ||
                    backupPhone.trim() != state.directTriggers.triggerBackupRecipientPhone.trim()

                val pinAccent = if (isPinSavedAndActive) EmeraldPrimary else AmberWarn

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BgCardElevated,
                    border = BorderStroke(1.dp, pinAccent.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "PIN de Comando",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = pinAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, pinAccent.copy(alpha = 0.65f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isPinSavedAndActive) Icons.Default.CheckCircle else Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = pinAccent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = when {
                                            isPinSavedAndActive -> "PIN SALVO"
                                            isPinEdited -> "NÃO SALVO"
                                            else -> "PENDENTE"
                                        },
                                        color = pinAccent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                        }

                        // PIN visivel (sem mascara) para facilitar conferir e enviar a frase real
                        OutlinedTextField(
                            value = localPin,
                            onValueChange = { input -> localPin = input.filter { it.isDigit() }.take(8) },
                            label = {
                                Text(
                                    if (isPinSavedAndActive) {
                                        "Seu PIN salvo (4 a 8 dígitos)"
                                    } else {
                                        "Defina um PIN (4 a 8 dígitos)"
                                    },
                                )
                            },
                            placeholder = { Text("Ex: 2203") },
                            singleLine = true,
                            trailingIcon = {
                                Icon(
                                    imageVector = if (isPinSavedAndActive) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = if (isPinSavedAndActive) "PIN salvo" else "PIN pendente",
                                    tint = pinAccent,
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = pinAccent,
                                unfocusedBorderColor = pinAccent.copy(alpha = 0.65f),
                                focusedLabelColor = pinAccent,
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (isPinSavedAndActive) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = pinAccent,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = when {
                                    isPinSavedAndActive && savedPin.isNotBlank() ->
                                        "PIN $savedPin já está salvo e ativo neste aparelho. Para trocar, digite outro número e salve abaixo."
                                    isPinSavedAndActive ->
                                        "PIN já está salvo e ativo neste aparelho. Para trocar, digite outro número e salve abaixo."
                                    isPinEdited && typedPin.length < 4 ->
                                        "Digite entre 4 e 8 números e toque em Salvar abaixo para ativar."
                                    isPinEdited ->
                                        "Alteração pendente: toque em 'Salvar Novo PIN e Gatilhos' abaixo para ativar o PIN $typedPin."
                                    else ->
                                        "Nenhum PIN salvo ainda. Digite de 4 a 8 números e toque em Salvar abaixo."
                                },
                                color = pinAccent,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }

                val displayPin = typedPin.ifBlank { savedPin }.ifBlank { "SEUPIN" }
                val hasVisibleRealPin = displayPin != "SEUPIN"
                val bipPhrase = "CadeMeuCelular_bip_$displayPin"
                val gpsPhrase = "CadeMeuCelular_gps_$displayPin"
                val lostPhrase = "CadeMeuCelular_perdido_$displayPin"
                val stopPhrase = "CadeMeuCelular_parar_$displayPin"
                val lockPhrase = "CadeMeuCelular_bloquear_$displayPin"
                val foundPhrase = "CadeMeuCelular_achei_$displayPin"
                val msgPhrase = "CadeMeuCelular_msg_$displayPin"

                // Card em destaque com a frase REAL de disparo do bip
                val phraseCardAccent = if (isPinSavedAndActive) EmeraldPrimary else AmberWarn
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = phraseCardAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, phraseCardAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = when {
                                    isPinSavedAndActive -> "Frase ativa para tocar este celular:"
                                    hasVisibleRealPin -> "Prévia da frase (falta salvar abaixo):"
                                    else -> "Digite seu PIN acima para ver a frase:"
                                },
                                color = phraseCardAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = phraseCardAccent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, phraseCardAccent.copy(alpha = 0.65f)),
                            ) {
                                Text(
                                    text = when {
                                        isPinSavedAndActive -> "ATIVO"
                                        isPinEdited -> "NÃO SALVO"
                                        else -> "PENDENTE"
                                    },
                                    color = phraseCardAccent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BgCard,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = bipPhrase,
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(bipPhrase))
                                    onNotify("Frase '$bipPhrase' copiada!")
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = "Copiar frase",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val guideText = buildString {
                                        appendLine("Comandos do meu CadêMeuCelular (envie por WhatsApp ou SMS para este número se eu perder o aparelho):")
                                        appendLine("• Tocar sirene: $bipPhrase")
                                        appendLine("• Ver localização GPS: $gpsPhrase")
                                        appendLine("• Modo Perdido: $lostPhrase")
                                        appendLine("• Parar sirene: $stopPhrase")
                                    }
                                    onShareEmergencyKit(guideText)
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    text = "Compartilhar",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(
                            text = if (isPinSavedAndActive && !hasPendingTriggerChanges) {
                                "Pronto para testar! Saia do WhatsApp (ou bloqueie a tela) e peça para OUTRO número enviar '$bipPhrase'. Mensagens para você mesmo ou com o chat aberto não geram notificação."
                            } else {
                                "Salve abaixo para ativar! Depois, saia do WhatsApp (ou bloqueie a tela) e peça para OUTRO número enviar '$bipPhrase'. Mensagens para você mesmo ou com o chat aberto não geram notificação."
                            },
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BgCardElevated,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Todos os comandos prontos (SMS ou WhatsApp):", color = CyanAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "• $bipPhrase — Sirene máxima + lanterna\n" +
                                "• $gpsPhrase — Responde Google Maps + bateria\n" +
                                "• $lostPhrase — Modo Perdido + tela de alerta\n" +
                                "• $stopPhrase — Silencia a sirene\n" +
                                "• $lockPhrase — Trava a tela na hora\n" +
                                "• $foundPhrase — Encerra Modo Perdido\n" +
                                "• $msgPhrase texto — Exibe mensagem na tela\n" +
                                "(Também aceita o prefixo curto CMC_bip_$displayPin)",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                        )
                    }
                }

                // Opcao de envio automatico por e-mail ao salvar/modificar gatilhos
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BgCardElevated,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Enviar comandos para meu e-mail ao salvar",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = state.profile?.email?.let { "Envia automaticamente para $it sempre que você alterar." }
                                    ?: "Envia automaticamente uma cópia para o e-mail da sua conta.",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            )
                        }
                        Switch(
                            checked = emailTriggersOnSave,
                            onCheckedChange = { emailTriggersOnSave = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF042F2E),
                                checkedTrackColor = EmeraldPrimary,
                            ),
                        )
                    }
                }

                // Enviar gatilhos diretamente para um numero indicado via WhatsApp ou SMS
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BgCardElevated,
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Enviar gatilhos para um número (SMS ou WhatsApp)",
                            color = CyanAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Indique o celular de um familiar ou seu outro número para já deixar os comandos salvos lá.",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                        OutlinedTextField(
                            value = backupPhone,
                            onValueChange = { backupPhone = it },
                            label = { Text("Telefone com DDD") },
                            placeholder = { Text("Ex: 35 99999-8888") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    onSendTriggersWhatsApp(backupPhone, localPin, smsEnabled, waLocalEnabled)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = WhatsAppGreen,
                                    contentColor = Color(0xFF042F1A),
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("WhatsApp", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    onSendTriggersSms(backupPhone, localPin, smsEnabled, waLocalEnabled)
                                },
                                border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Sms, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Enviar SMS", color = CyanAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                val needsSave = hasPendingTriggerChanges || !hasSavedPin
                Button(
                    onClick = {
                        onSaveDirectTriggers(
                            smsEnabled,
                            waLocalEnabled,
                            localPin,
                            emailTriggersOnSave,
                            backupPhone,
                        )
                    },
                    enabled = !state.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (needsSave) EmeraldPrimary else EmeraldPrimary.copy(alpha = 0.16f),
                        contentColor = if (needsSave) Color(0xFF042F2E) else EmeraldPrimary,
                    ),
                    border = if (needsSave) null else BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(
                        imageVector = if (needsSave) Icons.Default.Save else Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = when {
                            isPinEdited -> "Salvar Novo PIN e Gatilhos"
                            needsSave -> "Salvar Gatilhos Diretos"
                            else -> "PIN e Gatilhos Salvos"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Identificacao automatica do hardware
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            border = BorderStroke(1.dp, BorderSubtle),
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
                    Text("Identidade Automática do Aparelho", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                InfoLine("Fabricante / Modelo", "${dev?.manufacturer ?: snap?.manufacturer ?: "-"} ${dev?.model ?: snap?.model ?: ""}".trim())
                InfoLine("Sistema", "${dev?.androidVersion ?: snap?.androidVersion ?: "-"} (API ${dev?.sdkInt ?: snap?.sdkInt ?: 0})")
                InfoLine("Operadora / Chip", dev?.carrierName ?: snap?.carrierName ?: "-")
                InfoLine("ID Único CadêMeuCelular", dev?.deviceId ?: snap?.deviceId ?: "-")
                InfoLine("Assinatura SIM (anti-troca)", (dev?.simHash ?: snap?.simHash).orEmpty().ifBlank { "Sem chip detectado" })
                InfoLine("Conta vinculada", state.profile?.email.orEmpty())
            }
        }

        // Cofre B.O. / Celular Seguro
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Cofre B.O. & Celular Seguro (Gov.br)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    text = "Salve seu IMEI e Nota Fiscal aqui para ter tudo pronto no painel Web em caso de roubo.",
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
                    label = { Text("IMEI 1 / IMEI 2 (15 dígitos)") },
                    placeholder = { Text("Ex: 354812091234567") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                val imeiValidation = remember(imei) { ImeiHelper.validateFieldText(imei) }
                if (imeiValidation.second.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (imeiValidation.first) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (imeiValidation.first) EmeraldPrimary else AmberWarn,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = imeiValidation.second,
                            color = if (imeiValidation.first) EmeraldPrimary else AmberWarn,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                // Captura rapida do IMEI (Android 8/9 automatico + atalhos *#06# / Sobre / Colar Luhn)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenImeiDialer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Dialpad, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("*#06#", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenAboutPhone,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Sobre", fontSize = 11.sp)
                    }
                    Button(
                        onClick = {
                            val pasted = ImeiHelper.readValidImeisFromClipboard(context)
                            if (pasted != null) {
                                imei = pasted
                                onNotify("IMEI válido capturado da área de transferência! Toque em Salvar no Cofre.")
                            } else {
                                onNotify("Nenhum IMEI válido (15 dígitos) copiado. Abra 'Sobre' ou disque *#06# para copiar.")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color(0xFF042F2E)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1.1f),
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Colar IMEI", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (ImeiHelper.supportsAutoRead()) {
                    OutlinedButton(
                        onClick = onRequestAutoReadImei,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Ler IMEI automaticamente (Android 8/9)", color = EmeraldPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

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

                // Foto da Nota Fiscal salva localmente
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BgCardElevated,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoCamera,
                                contentDescription = null,
                                tint = if (state.hasInvoicePhoto) EmeraldPrimary else CyanAccent,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Foto da Nota Fiscal", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (state.hasInvoicePhoto) {
                                        "Foto da Nota Fiscal guardada no cofre do aparelho."
                                    } else {
                                        "Anexe uma foto ou print da NF para provar propriedade no B.O."
                                    },
                                    color = if (state.hasInvoicePhoto) EmeraldPrimary else TextSecondary,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onPickInvoicePhoto,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(if (state.hasInvoicePhoto) "Trocar Foto" else "Anexar Foto NF", fontSize = 12.sp)
                            }
                            if (state.hasInvoicePhoto) {
                                OutlinedButton(
                                    onClick = onShareInvoicePhoto,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Enviar Foto NF", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Kit Emergencia Pos-Roubo: Gov.br + Bloqueio Rapido de Bancos (Pix)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = BgCard,
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.GppGood, contentDescription = null, tint = EmeraldPrimary)
                    Text("Kit Emergência Pós-Roubo (Ação Rápida)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Text(
                    text = "Atalhos oficiais para bloquear o aparelho, impedir golpes do Pix nos bancos e registrar Boletim de Ocorrência em minutos:",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )

                val govLinks = listOf(
                    "Celular Seguro (Gov.br)" to "https://celularseguro.mj.gov.br",
                    "Delegacia Virtual (B.O. Online)" to "https://www.gov.br/mj/pt-br/assuntos/sua-seguranca/seguranca-publica/delegacia-virtual",
                    "Anatel — Consultar IMEI" to "https://www.gov.br/anatel/pt-br/assuntos/celular-legal/consulte-sua-situacao",
                )
                govLinks.forEach { item ->
                    OutlinedButton(
                        onClick = { onOpenExternalUrl(item.second) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(item.first, fontSize = 13.sp)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Icon(Icons.Default.AccountBalance, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(18.dp))
                    Text("Bloqueio Rapido de Bancos (Contra Golpe do Pix)", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }

                val banks = listOf(
                    "Nubank" to "08005912117",
                    "Itau" to "40044828",
                    "Bradesco" to "40020022",
                    "Banco do Brasil" to "40040001",
                    "Caixa" to "40040104",
                    "Santander" to "40043535",
                    "Banco Inter" to "30034070",
                    "Mercado Pago" to "08006377246",
                    "PicPay" to "08000258000",
                )
                banks.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { bank ->
                            OutlinedButton(
                                onClick = { onDialPhone(bank.second) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(bank.first, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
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
