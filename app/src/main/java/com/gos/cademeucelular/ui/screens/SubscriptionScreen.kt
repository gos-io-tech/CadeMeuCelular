package com.gos.cademeucelular.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gos.cademeucelular.CadeUiState
import com.gos.cademeucelular.data.PlanTier
import com.gos.cademeucelular.ui.theme.AmberWarn
import com.gos.cademeucelular.ui.theme.BgCard
import com.gos.cademeucelular.ui.theme.BgCardElevated
import com.gos.cademeucelular.ui.theme.BorderSubtle
import com.gos.cademeucelular.ui.theme.CrimsonAlert
import com.gos.cademeucelular.ui.theme.CyanAccent
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
import com.gos.cademeucelular.ui.theme.ProGold
import com.gos.cademeucelular.ui.theme.TextPrimary
import com.gos.cademeucelular.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun SubscriptionScreen(
    state: CadeUiState,
    onSelectPixPlan: (PlanTier) -> Unit,
    onCheckPixPayment: () -> Unit,
    onDismissPixCharge: () -> Unit,
    onOpenTicketUrl: (String) -> Unit,
    onNotifyCopied: (String) -> Unit,
    onOpenSupport: () -> Unit,
    onSignOut: () -> Unit,
    onRequestUninstallApp: () -> Unit,
) {
    val cfg = state.appConfig
    val access = state.access
    val ptBr = Locale("pt", "BR")
    val clipboard = LocalClipboardManager.current
    var showUninstallConfirm by remember { mutableStateOf(false) }

    if (showUninstallConfirm) {
        AlertDialog(
            onDismissRequest = { showUninstallConfirm = false },
            containerColor = BgCard,
            title = {
                Text(
                    text = "Desinstalar o CadêMeuCelular?",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (state.permissions.hasDeviceAdmin) {
                            "Para remover o app sem bloqueio do Android, ao confirmar nós vamos:"
                        } else {
                            "Ao confirmar, vamos encerrar os alertas ativos e abrir a tela oficial do Android para remover o app."
                        },
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                    if (state.permissions.hasDeviceAdmin) {
                        Text(
                            text = "1. Desativar automaticamente o Administrador do Dispositivo;\n" +
                                "2. Pausar alertas de Palmas, Modo Não Mexa e Sirene;\n" +
                                "3. Abrir a confirmação oficial de desinstalação do Android.",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUninstallConfirm = false
                        onRequestUninstallApp()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonAlert,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Sim, desinstalar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUninstallConfirm = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            },
        )
    }

    val pass24hPrice = String.format(ptBr, "R$ %.2f", cfg.pass24hPriceBrl)
    val individualPrice = String.format(ptBr, "R$ %.2f", cfg.annualPriceBrl)
    val familyPrice = String.format(ptBr, "R$ %.2f", cfg.familyPriceBrl)

    val statusColor = when {
        access.isExpired -> CrimsonAlert
        access.isPass24h -> AmberWarn
        access.isPaidActive -> EmeraldPrimary
        else -> CyanAccent
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Card de status atual + validade explícita
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = statusColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = statusColor, modifier = Modifier.size(28.dp))
                    Text(access.planDisplayName, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text(
                    text = access.formatValidityHeadline(),
                    color = if (access.isPass24h || access.isExpired) statusColor else TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Liberação imediata via Pix / Mercado Pago — sem taxa extra nem renovação automática oculta.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
        }

        // 2. Comparativo claro: Teste Grátis vs Qualquer Plano Pix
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
                Text(
                    text = "O que está liberado em cada fase",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Teste Grátis (${cfg.trialDays} dias) — Encontrar Celular + Botão SOS",
                            color = CyanAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Botão do Pânico SOS (ligação + WhatsApp/SMS + GPS), Painel Web, Sirene máxima, GPS, Modo Perdido, SMS Offline, WhatsApp Local, Palmas, Modo Não Mexa e Cofre B.O./IMEI.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                    }
                }
                HorizontalDivider(color = BorderSubtle)
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = null, tint = ProGold, modifier = Modifier.size(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Qualquer Plano Pix — Encontrar Celular + 6 Ferramentas PRO",
                            color = ProGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Libera na hora: Raio-X da Saúde + Alertas de Bateria, Limpa Galeria Tinder, Desinstalador de Apps, Arquivos Mortos, Limpar SMS Spam e Detector Anti-Golpe.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                    }
                }
            }
        }

        // 3. Cobrança Pix ativa (quando o usuário escolhe um dos 3 planos)
        val charge = state.activePixCharge
        if (charge != null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = EmeraldPrimary.copy(alpha = 0.14f),
                border = BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.55f)),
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
                        Icon(Icons.Default.QrCode2, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(26.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pix pronto — ${charge.planTier.displayTitle}",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                            Text(
                                text = "${String.format(ptBr, "R$ %.2f", charge.amountBrl)} • ${charge.validityLabel}",
                                color = EmeraldPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                            )
                        }
                    }

                    if (charge.message.isNotBlank()) {
                        Text(charge.message, color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                    }

                    if (charge.qrCode.isNotBlank()) {
                        Text(
                            text = "Como pagar em 3 passos simples:\n1. Toque no botão verde abaixo para copiar o código.\n2. Abra o app do seu banco → Pix → Pix Copia e Cola → Pagar.\n3. Volte aqui e toque em \"Já paguei\" para liberar na hora.",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BgCardElevated,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = charge.qrCode,
                                color = TextPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(10.dp),
                            )
                        }

                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(charge.qrCode))
                                onNotifyCopied("Código Pix Copia e Cola copiado! Cole no app do seu banco.")
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = Color(0xFF042F2E),
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("Copiar Pix Copia e Cola", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onCheckPixPayment,
                            enabled = !state.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Já paguei", fontSize = 12.sp)
                        }
                        if (charge.ticketUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onOpenTicketUrl(charge.ticketUrl) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Abrir QR", fontSize = 12.sp)
                            }
                        }
                    }

                    TextButton(
                        onClick = onDismissPixCharge,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Fechar cobrança", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }

        // Plano 1: Ação Única (24h) — R$ 20,00
        PlanCard(
            badge = "VALIDADE DE 24 HORAS • USO PONTUAL",
            title = "Ação Única (24 horas)",
            price = "$pass24hPrice / 24h",
            validityNotice = "Válido por exatamente 24 horas a partir da ativação. Ideal para fazer uma faxina completa hoje ou uso de emergência rápida.",
            perks = listOf(
                "Desbloqueia todas as 6 ferramentas PRO: Raio-X, Galeria, Apps, Arquivos, SMS e Anti-Golpe",
                "Encontrar Celular completo: GPS, Sirene máxima, Painel Web, SMS e WhatsApp",
                "Sem assinatura — pague apenas quando precisar",
            ),
            ctaText = "Ativar Ação Única 24h ($pass24hPrice)",
            accent = CyanAccent,
            highlighted = false,
            isBusy = state.isBusy,
            onClick = { onSelectPixPlan(PlanTier.PASS_24H) },
        )

        // Plano 2: Individual Anual — R$ 50,00 (Destaque recomendado)
        PlanCard(
            badge = "MAIS ESCOLHIDO • VALIDADE DE 1 ANO",
            title = "Individual (1 Conta • 1 Ano)",
            price = "$individualPrice / ano",
            validityNotice = "Válido por 365 dias para 1 conta protegida o ano inteiro (menos de R$ 4,17/mês).",
            perks = listOf(
                "Proteção contínua: Painel Web, SMS Offline, WhatsApp Local, Palmas e Modo Não Mexa",
                "Todas as 6 ferramentas PRO liberadas o ano todo (Raio-X, Galeria, Apps, Arquivos, SMS e Anti-Golpe)",
                "Cofre IMEI com validação + Kit Pós-Roubo com bloqueio rápido de bancos",
            ),
            ctaText = "Assinar Individual via Pix ($individualPrice)",
            accent = EmeraldPrimary,
            highlighted = true,
            isBusy = state.isBusy,
            onClick = { onSelectPixPlan(PlanTier.INDIVIDUAL) },
        )

        // Plano 3: Familiar Anual (3 Contas) — R$ 70,00
        PlanCard(
            badge = "MELHOR CUSTO-BENEFÍCIO • ATÉ ${cfg.familyMaxAccounts} CONTAS",
            title = "Familiar (${cfg.familyMaxAccounts} Contas • 1 Ano)",
            price = "$familyPrice / ano",
            validityNotice = "Válido por 365 dias para até ${cfg.familyMaxAccounts} contas/celulares da família (~R$ 1,94 por celular/mês).",
            perks = listOf(
                "Tudo do plano Individual + todas as ferramentas PRO em até ${cfg.familyMaxAccounts} celulares",
                "Ideal para casal, filhos e pais com proteção o ano inteiro",
                "Suporte prioritário no Portal GOS",
            ),
            ctaText = "Assinar Familiar via Pix ($familyPrice)",
            accent = ProGold,
            highlighted = false,
            isBusy = state.isBusy,
            onClick = { onSelectPixPlan(PlanTier.FAMILY) },
        )

        // Conta logada & Sair
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = BgCard,
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(state.profile?.displayName.orEmpty().ifBlank { "Minha Conta" }, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text(state.profile?.email.orEmpty(), color = TextSecondary, fontSize = 12.sp)
                }
                TextButton(onClick = onSignOut) {
                    Icon(Icons.Default.Logout, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Sair", color = CrimsonAlert)
                }
            }
        }

        OutlinedButton(
            onClick = onOpenSupport,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("Central de Suporte & Enviar Comprovante", color = TextPrimary, fontWeight = FontWeight.SemiBold)
        }

        // Remocao simplificada (desativa Administrador do Dispositivo automaticamente antes de desinstalar)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = BgCard,
            border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Precisa desinstalar o aplicativo?",
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                Text(
                    text = if (state.permissions.hasDeviceAdmin) {
                        "O Administrador do Dispositivo está ativo (proteção antifurto). Use o botão abaixo para desativar essa trava automaticamente e desinstalar em 1 toque."
                    } else {
                        "Encerra os serviços de proteção ativos e abre a confirmação oficial de desinstalação do Android."
                    },
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
                OutlinedButton(
                    onClick = { showUninstallConfirm = true },
                    enabled = !state.isBusy,
                    border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Desinstalar o CadêMeuCelular", color = CrimsonAlert, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PlanCard(
    badge: String,
    title: String,
    price: String,
    validityNotice: String,
    perks: List<String>,
    ctaText: String,
    accent: Color,
    highlighted: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (highlighted) accent.copy(alpha = 0.08f) else BgCard,
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            color = if (highlighted) accent.copy(alpha = 0.65f) else BorderSubtle,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = accent.copy(alpha = 0.14f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                    Text(badge, color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
                }
            }
            Text(title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(price, color = accent, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.11f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = validityNotice,
                    color = TextPrimary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }

            perks.forEach { perk ->
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Text(perk, color = TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = onClick,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF042F2E)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text(ctaText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}
