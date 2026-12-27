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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.gos.cademeucelular.ui.theme.CrimsonAlert
import com.gos.cademeucelular.ui.theme.CyanAccent
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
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
) {
    val cfg = state.appConfig
    val access = state.access
    val ptBr = Locale("pt", "BR")
    val clipboard = LocalClipboardManager.current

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
        // Card de status + validade explicita
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = statusColor.copy(alpha = 0.14f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = statusColor, modifier = Modifier.size(30.dp))
                    Text(access.planDisplayName, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = access.formatValidityHeadline(),
                    color = if (access.isPass24h || access.isExpired) statusColor else TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Pagamento 100% direto via Pix / Mercado Pago (sem intermediario de loja).",
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
            }
        }

        // Cobranca Pix ativa (quando o usuario escolhe um dos 3 planos)
        val charge = state.activePixCharge
        if (charge != null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = EmeraldPrimary.copy(alpha = 0.14f),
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
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BgCardElevated,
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
                                onNotifyCopied("Codigo Pix Copia e Cola copiado! Cole no app do seu banco.")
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
                            Text("Ja paguei", fontSize = 12.sp)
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
                        Text("Fechar cobranca", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }

        // Plano 1: Acao Unica (24h) — R$ 20,00
        PlanCard(
            badge = "VALIDADE DE 24 HORAS • USO PONTUAL",
            title = "Acao Unica (24 horas)",
            price = "$pass24hPrice / 24h",
            validityNotice = "Valido por exatamente 24 horas a partir da ativacao. Ideal para quem perde pouco o celular ou quer apenas fazer uma limpeza completa / emergencia rapida.",
            perks = listOf(
                "Acesso total por 24h: Limpa Galeria, Apps Tinder, Limpeza Profunda e Raio-X",
                "Rastreio em tempo real, sirene maxima, SMS offline e WhatsApp pessoal",
                "Sem renovacao automatica — pague apenas quando precisar",
            ),
            ctaText = "Ativar Acao Unica 24h ($pass24hPrice)",
            accent = CyanAccent,
            isBusy = state.isBusy,
            onClick = { onSelectPixPlan(PlanTier.PASS_24H) },
        )

        // Plano 2: Individual Anual — R$ 50,00
        PlanCard(
            badge = "MAIS POPULAR • VALIDADE DE 1 ANO",
            title = "Individual (1 Conta • 1 Ano)",
            price = "$individualPrice / ano",
            validityNotice = "Valido por 365 dias para 1 conta protegida o ano inteiro (menos de R$ 4,17/mes).",
            perks = listOf(
                "Protecao continua: SMS Offline, WhatsApp Local, Palmas e Modo Nao Mexa",
                "Painel Web PWA + Sirene maxima + Lanterna + Bloqueio remoto",
                "Limpeza Profunda, Galeria/Apps estilo Tinder, Raio-X e Detector de Golpes",
                "Cofre IMEI + Kit Pos-Roubo com bloqueio rapido de bancos",
            ),
            ctaText = "Assinar Individual via Pix ($individualPrice)",
            accent = EmeraldPrimary,
            isBusy = state.isBusy,
            onClick = { onSelectPixPlan(PlanTier.INDIVIDUAL) },
        )

        // Plano 3: Familiar Anual (3 Contas) — R$ 70,00
        PlanCard(
            badge = "ATE ${cfg.familyMaxAccounts} CONTAS • VALIDADE DE 1 ANO",
            title = "Familiar (${cfg.familyMaxAccounts} Contas • 1 Ano)",
            price = "$familyPrice / ano",
            validityNotice = "Valido por 365 dias para ate ${cfg.familyMaxAccounts} contas/celulares da familia.",
            perks = listOf(
                "Tudo do plano Individual para ate ${cfg.familyMaxAccounts} contas protegidas",
                "Ideal para casal, filhos e pais (~R$ 1,94 por celular/mes)",
                "Suporte prioritario no Portal GOS",
            ),
            ctaText = "Assinar Familiar via Pix ($familyPrice)",
            accent = AmberWarn,
            isBusy = state.isBusy,
            onClick = { onSelectPixPlan(PlanTier.FAMILY) },
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = BgCard,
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
    isBusy: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = BgCard,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Default.Bolt, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                Text(badge, color = accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
            }
            Text(title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(price, color = accent, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.12f),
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
                    verticalAlignment = Alignment.CenterVertically,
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
