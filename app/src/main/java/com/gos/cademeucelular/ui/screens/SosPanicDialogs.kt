package com.gos.cademeucelular.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.gos.cademeucelular.PermissionChecklist
import com.gos.cademeucelular.data.ActiveSosSession
import com.gos.cademeucelular.data.SosConfig
import com.gos.cademeucelular.data.SosContact
import com.gos.cademeucelular.data.SosEmergencyEngine
import com.gos.cademeucelular.data.SosPresetMessage
import com.gos.cademeucelular.ui.theme.AmberWarn
import com.gos.cademeucelular.ui.theme.BgCard
import com.gos.cademeucelular.ui.theme.BgCardElevated
import com.gos.cademeucelular.ui.theme.BgDeep
import com.gos.cademeucelular.ui.theme.BorderSubtle
import com.gos.cademeucelular.ui.theme.CrimsonAlert
import com.gos.cademeucelular.ui.theme.CyanAccent
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
import com.gos.cademeucelular.ui.theme.TextPrimary
import com.gos.cademeucelular.ui.theme.TextSecondary
import com.gos.cademeucelular.ui.theme.WhatsAppGreen
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Contagem regressiva cancelavel de 3 segundos para evitar disparos acidentais do SOS.
 */
@Composable
fun SosCountdownDialog(
    config: SosConfig,
    onConfirmTrigger: () -> Unit,
    onCancel: () -> Unit,
) {
    var secondsLeft by remember { mutableIntStateOf(3) }
    var triggered by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft -= 1
        }
        if (!triggered) {
            triggered = true
            onConfirmTrigger()
        }
    }

    val primaryName = config.primaryCallContact?.name.orEmpty()

    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
        containerColor = BgCard,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = CrimsonAlert.copy(alpha = 0.22f),
                    border = BorderStroke(2.dp, CrimsonAlert),
                    modifier = Modifier.size(72.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = secondsLeft.coerceAtLeast(1).toString(),
                            color = CrimsonAlert,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                }
                Text(
                    text = "ACIONANDO SOS EM ${secondsLeft.coerceAtLeast(1)}s",
                    color = CrimsonAlert,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Se foi um toque sem querer, toque em CANCELAR agora.",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BgDeep,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (config.autoCallPrimary && primaryName.isNotBlank()) {
                            Text("📞 Ligação para: $primaryName", color = TextPrimary, fontSize = 12.sp)
                        }
                        if (config.autoSendSms) {
                            Text(
                                "💬 SMS + GPS automático para ${config.contacts.size} contato(s)",
                                color = TextPrimary,
                                fontSize = 12.sp,
                            )
                        }
                        Text(
                            "🟢 WhatsApp pronto em 1 toque (individual e grupo)",
                            color = WhatsAppGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onCancel,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BgCardElevated,
                        contentColor = TextPrimary,
                    ),
                    border = BorderStroke(1.dp, BorderSubtle),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    Text("CANCELAR (Foi sem querer)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
                Button(
                    onClick = {
                        if (!triggered) {
                            triggered = true
                            onConfirmTrigger()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonAlert,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text("DISPARAR SOS AGORA", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
            }
        },
    )
}

/**
 * Configuracao completa do Botao do Panico: N contatos, ligacao principal, 3 modelos de mensagem,
 * acoes automaticas (SMS, Ligacao, Modo Perdido, Sirene) e pre-visualizacao segura.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SosConfigDialog(
    config: SosConfig,
    permissions: PermissionChecklist,
    previewMessage: String,
    onAddContact: (name: String, phone: String, isPrimary: Boolean) -> Unit,
    onRemoveContact: (id: String) -> Unit,
    onSetPrimaryContact: (id: String) -> Unit,
    onSaveOptions: (
        presetId: String,
        customMessage: String,
        autoSendSms: Boolean,
        autoCallPrimary: Boolean,
        activateLostMode: Boolean,
        playSiren: Boolean,
    ) -> Unit,
    onRequestSosPermissions: () -> Unit,
    onDismiss: () -> Unit,
) {
    var newName by rememberSaveable { mutableStateOf("") }
    var newPhone by rememberSaveable { mutableStateOf("") }
    var selectedPresetId by rememberSaveable(config.selectedPresetId) { mutableStateOf(config.selectedPresetId) }
    var customMessage by rememberSaveable(config.customMessage) { mutableStateOf(config.customMessage) }
    var autoSendSms by rememberSaveable(config.autoSendSms) { mutableStateOf(config.autoSendSms) }
    var autoCallPrimary by rememberSaveable(config.autoCallPrimary) { mutableStateOf(config.autoCallPrimary) }
    var activateLostMode by rememberSaveable(config.activateLostMode) { mutableStateOf(config.activateLostMode) }
    var playSiren by rememberSaveable(config.playSiren) { mutableStateOf(config.playSiren) }
    var showPreview by rememberSaveable { mutableStateOf(false) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CrimsonAlert,
        unfocusedBorderColor = BorderSubtle,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = CrimsonAlert,
        unfocusedLabelColor = TextSecondary,
    )

    val missingSosPerm = !permissions.hasCallPhone || !permissions.hasSendSms

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgCard,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(22.dp))
                Text(
                    text = "Configurar Botão do Pânico",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Cadastre quantos familiares ou amigos quiser. Ao acionar o SOS, o app liga para o contato principal, envia SMS automático com sua localização e prepara o envio em 1 toque no WhatsApp para todos.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )

                // Aviso de permissoes SOS (CALL_PHONE + SEND_SMS)
                if (missingSosPerm) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberWarn.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Permissões para disparo automático",
                                color = AmberWarn,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = buildString {
                                    if (!permissions.hasCallPhone) append("• Telefone (ligar direto sem apertar discar)\n")
                                    if (!permissions.hasSendSms) append("• SMS (enviar alerta + GPS automático para todos)")
                                }.trim(),
                                color = TextPrimary,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                            Button(
                                onClick = onRequestSosPermissions,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberWarn,
                                    contentColor = Color(0xFF2B1902),
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Liberar Telefone e SMS", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                // 1. Adicionar novo contato SOS
                Text(
                    text = "1. Contatos de Emergência (${config.contacts.size})",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )

                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Nome (ex: Filho João, Maria)") },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = newPhone,
                    onValueChange = { newPhone = it },
                    label = { Text("WhatsApp / Telefone com DDD") },
                    placeholder = { Text("11 99999-9999", color = TextSecondary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        onAddContact(newName, newPhone, config.contacts.isEmpty())
                        if (newName.isNotBlank() && SosEmergencyEngine.digitsOnly(newPhone).length >= 8) {
                            newName = ""
                            newPhone = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color(0xFF042F2E),
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Adicionar Contato SOS", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                if (config.contacts.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BgDeep,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Nenhum contato cadastrado ainda. Adicione pelo menos 1 pessoa de confiança acima.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        config.contacts.forEach { contact ->
                            SosContactRow(
                                contact = contact,
                                onSetPrimary = { onSetPrimaryContact(contact.id) },
                                onRemove = { onRemoveContact(contact.id) },
                            )
                        }
                    }
                }

                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))

                // 2. Modelos prontos de mensagem + edicao livre
                Text(
                    text = "2. Mensagem de Emergência",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SosPresetMessage.entries.forEach { preset ->
                        val selected = selectedPresetId == preset.id
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedPresetId = preset.id
                                customMessage = ""
                            },
                            label = {
                                Text(
                                    text = preset.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonAlert.copy(alpha = 0.22f),
                                selectedLabelColor = CrimsonAlert,
                                labelColor = TextSecondary,
                            ),
                        )
                    }
                }

                val presetTemplate = SosPresetMessage.fromId(selectedPresetId).template
                OutlinedTextField(
                    value = customMessage.ifBlank { presetTemplate },
                    onValueChange = { customMessage = it },
                    label = { Text("Texto enviado (pode personalizar)") },
                    minLines = 3,
                    maxLines = 4,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))

                // 3. Opcoes de disparo
                Text(
                    text = "3. O que fazer ao acionar o SOS",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )

                SosOptionSwitchRow(
                    title = "Ligar para o contato principal",
                    subtitle = config.primaryCallContact?.let { "Ligação automática para ${it.name}" }
                        ?: "Escolha um contato acima",
                    checked = autoCallPrimary,
                    onCheckedChange = { autoCallPrimary = it },
                )
                SosOptionSwitchRow(
                    title = "Enviar SMS automático para todos",
                    subtitle = "Dispara SMS com link do Google Maps mesmo sem internet",
                    checked = autoSendSms,
                    onCheckedChange = { autoSendSms = it },
                )
                SosOptionSwitchRow(
                    title = "Ativar Modo Perdido (GPS 30s)",
                    subtitle = "Atualiza sua localização contínua no Painel Web",
                    checked = activateLostMode,
                    onCheckedChange = { activateLostMode = it },
                )
                SosOptionSwitchRow(
                    title = "Tocar sirene alta no SOS",
                    subtitle = if (playSiren) "Toca alarme alto + lanterna piscando" else "Modo silencioso/discreto (recomendado)",
                    checked = playSiren,
                    onCheckedChange = { playSiren = it },
                )

                // Pre-visualizacao segura da mensagem
                OutlinedButton(
                    onClick = { showPreview = !showPreview },
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (showPreview) "Ocultar pré-visualização" else "Testar: pré-visualizar mensagem",
                        color = CyanAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                    )
                }

                if (showPreview) {
                    val livePreview = SosEmergencyEngine.buildEmergencyMessage(
                        baseMessage = customMessage.trim().ifBlank { presetTemplate },
                        senderName = "",
                        lat = -23.550520,
                        lng = -46.633308,
                        address = "Exemplo de endereço GPS capturado na hora",
                        batteryPercent = 82,
                    ).let {
                        if (previewMessage.contains("https://maps.google.com")) {
                            previewMessage.replace(
                                config.effectiveBaseMessage,
                                customMessage.trim().ifBlank { presetTemplate },
                            )
                        } else {
                            it
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BgDeep,
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = livePreview,
                            color = TextPrimary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalCustom = if (customMessage.trim() == SosPresetMessage.fromId(selectedPresetId).template) {
                        ""
                    } else {
                        customMessage.trim()
                    }
                    onSaveOptions(
                        selectedPresetId,
                        finalCustom,
                        autoSendSms,
                        autoCallPrimary,
                        activateLostMode,
                        playSiren,
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CrimsonAlert,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Salvar Configurações", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = TextSecondary)
            }
        },
    )
}

@Composable
private fun SosContactRow(
    contact: SosContact,
    onSetPrimary: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (contact.isPrimaryCall) CrimsonAlert.copy(alpha = 0.12f) else BgDeep,
        border = BorderStroke(
            1.dp,
            if (contact.isPrimaryCall) CrimsonAlert.copy(alpha = 0.45f) else BorderSubtle,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = contact.name,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = contact.phone,
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
                if (contact.isPrimaryCall) {
                    Text(
                        text = "★ Ligação Principal do SOS",
                        color = CrimsonAlert,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (!contact.isPrimaryCall) {
                TextButton(onClick = onSetPrimary) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Ligar", color = AmberWarn, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Remover contato",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SosOptionSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = CrimsonAlert,
            ),
        )
    }
}

/**
 * Painel de SOS Ativo exibido imediatamente apos o disparo, com status do SMS/GPS/Nuvem
 * e botoes gigantes de 1 toque para enviar a mensagem + localizacao no WhatsApp (grupo e N contatos).
 */
@Composable
fun SosActiveDialog(
    session: ActiveSosSession,
    contacts: List<SosContact>,
    isAlarmRinging: Boolean,
    onSendWhatsAppGroup: (String) -> Unit,
    onSendWhatsAppContact: (SosContact, String) -> Unit,
    onCallContact: (String) -> Unit,
    onStopSiren: () -> Unit,
    onDismiss: () -> Unit,
) {
    val timeText = remember(session.triggeredAtMs) {
        SimpleDateFormat("HH:mm:ss", Locale("pt", "BR")).format(Date(session.triggeredAtMs))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
        containerColor = BgCard,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(24.dp))
                Column {
                    Text(
                        text = "🚨 SOS ACIONADO",
                        color = CrimsonAlert,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        text = "Disparado às $timeText",
                        color = TextSecondary,
                        fontSize = 11.sp,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Status automatico
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BgDeep,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (session.smsAttemptedCount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Sms,
                                    contentDescription = null,
                                    tint = if (session.smsSentCount > 0) EmeraldPrimary else AmberWarn,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = when {
                                        session.smsPermissionMissing -> "SMS automático sem permissão (use o WhatsApp abaixo)."
                                        session.smsSentCount > 0 -> "SMS + GPS enviado para ${session.smsSentCount} de ${session.smsAttemptedCount} contato(s)."
                                        else -> "Não foi possível enviar SMS (sem sinal de operadora)."
                                    },
                                    color = if (session.smsSentCount > 0) EmeraldPrimary else AmberWarn,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (SosEmergencyEngine.hasValidCoordinates(session.lat, session.lng)) {
                                    if (session.address.isNotBlank()) {
                                        "GPS capturado: ${session.address}"
                                    } else {
                                        "GPS capturado (${String.format(Locale.US, "%.4f, %.4f", session.lat, session.lng)})"
                                    }
                                } else {
                                    "GPS indisponível no momento"
                                },
                                color = TextPrimary,
                                fontSize = 12.sp,
                            )
                        }
                        if (session.cloudLogged) {
                            Text(
                                text = "✓ Alerta registrado na Linha do Tempo e Painel Web",
                                color = EmeraldPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (session.lostModeActivated) {
                            Text(
                                text = "✓ Modo Perdido ativo (atualizando GPS a cada 30s)",
                                color = CyanAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                if (isAlarmRinging) {
                    Button(
                        onClick = onStopSiren,
                        colors = ButtonDefaults.buttonColors(containerColor = AmberWarn, contentColor = Color(0xFF2B1902)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.VolumeOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Silenciar Sirene", fontWeight = FontWeight.ExtraBold)
                    }
                }

                // WhatsApp em 1 toque (Grupo + Individual para cada um dos N contatos)
                Text(
                    text = "Enviar no WhatsApp (1 toque)",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                )

                Button(
                    onClick = { onSendWhatsAppGroup(session.message) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WhatsAppGreen,
                        contentColor = Color(0xFF042F1A),
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(
                        imageVector = if (session.groupWhatsAppShared) Icons.Default.CheckCircle else Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = if (session.groupWhatsAppShared) {
                            "✓ Enviado no Grupo / Vários (enviar de novo)"
                        } else {
                            "WhatsApp: Grupo / Vários Contatos"
                        },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    contacts.forEach { contact ->
                        val sent = session.sentWhatsAppContactIds.contains(contact.id)
                        Button(
                            onClick = { onSendWhatsAppContact(contact, session.message) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (sent) EmeraldPrimary.copy(alpha = 0.22f) else BgCardElevated,
                                contentColor = if (sent) EmeraldPrimary else TextPrimary,
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (sent) EmeraldPrimary else WhatsAppGreen.copy(alpha = 0.55f),
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                        ) {
                            Icon(
                                imageVector = if (sent) Icons.Default.CheckCircle else Icons.Default.Share,
                                contentDescription = null,
                                tint = if (sent) EmeraldPrimary else WhatsAppGreen,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = if (sent) "✓ WhatsApp aberto: ${contact.name}" else "WhatsApp para ${contact.name}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (session.calledContactPhone.isNotBlank()) {
                    OutlinedButton(
                        onClick = { onCallContact(session.calledContactPhone) },
                        border = BorderStroke(1.dp, CrimsonAlert),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = "Ligar novamente para ${session.calledContactName}",
                            color = CrimsonAlert,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar painel SOS", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        },
    )
}
