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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Logout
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gos.cademeucelular.CadeUiState
import com.gos.cademeucelular.ui.theme.AmberWarn
import com.gos.cademeucelular.ui.theme.BgCard
import com.gos.cademeucelular.ui.theme.CrimsonAlert
import com.gos.cademeucelular.ui.theme.CyanAccent
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
import com.gos.cademeucelular.ui.theme.TextPrimary
import com.gos.cademeucelular.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SubscriptionScreen(
    state: CadeUiState,
    onSubscribeIndividual: () -> Unit,
    onSubscribeFamily: () -> Unit,
    onRestore: () -> Unit,
    onOpenSupport: () -> Unit,
    onSignOut: () -> Unit,
) {
    val cfg = state.appConfig
    val access = state.access
    val ptBr = Locale("pt", "BR")
    val annualPrice = state.billing.formattedPricesById[cfg.playProductIdAnnual]
        ?: String.format(ptBr, "R$ %.2f", cfg.annualPriceBrl)
    val familyPrice = state.billing.formattedPricesById[cfg.playProductIdFamily]
        ?: String.format(ptBr, "R$ %.2f", cfg.familyPriceBrl)

    val expiresLabel = if (access.expiresAtMs > 0L) {
        SimpleDateFormat("dd/MM/yyyy", ptBr).format(Date(access.expiresAtMs))
    } else {
        "--/--/----"
    }

    val statusColor = when {
        access.isPaidActive -> EmeraldPrimary
        access.isTrial -> CyanAccent
        else -> CrimsonAlert
    }

    val statusTitle = when {
        access.isPaidActive -> "Assinatura Anual Ativa"
        access.isTrial -> "Periodo de Teste Gratis (${access.daysRemaining} dias)"
        else -> "Licenca Expirada — Acesso Bloqueado"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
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
                    Text(statusTitle, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = if (access.isExpired) {
                        "Venceu em $expiresLabel. Voce recebera notificacao diaria ate renovar a anuidade."
                    } else {
                        "Valido ate $expiresLabel (${access.daysRemaining} dia(s) restante(s))."
                    },
                    color = TextSecondary,
                    fontSize = 13.sp,
                )
            }
        }

        // Plano Individual Anual
        PlanCard(
            badge = "MAIS POPULAR",
            title = "Protecao Individual (1 Ano)",
            price = "$annualPrice / ano",
            perks = listOf(
                "Rastreio em tempo real no mapa (30s em movimento)",
                "Sirene maxima mesmo no modo silencioso",
                "Bloqueio remoto + Mensagem na tela de bloqueio",
                "Alerta de troca de chip SIM, bateria critica e senha errada",
                "Cofre IMEI + Kit B.O. e Celular Seguro no painel Web",
            ),
            ctaText = "Assinar Anual ($annualPrice)",
            accent = EmeraldPrimary,
            onClick = onSubscribeIndividual,
        )

        // Plano Familia Anual
        PlanCard(
            badge = "ATE 4 CELULARES",
            title = "Protecao Familia (1 Ano)",
            price = "$familyPrice / ano",
            perks = listOf(
                "Tudo do plano Individual para ate 4 celulares na mesma conta",
                "Ideal para proteger filhos, conjuge e pais no mesmo mapa",
                "Custa menos de R$ 1,90 por aparelho/mes",
            ),
            ctaText = "Assinar Familia ($familyPrice)",
            accent = AmberWarn,
            onClick = onSubscribeFamily,
        )

        OutlinedButton(
            onClick = onRestore,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Restaurar assinatura Google Play")
        }

        Text(
            text = "Cobranca segura processada pelo Google Play. Apos 1 ano, caso nao renovada, o app envia um lembrete diario e bloqueia os comandos remotos ate nova ativacao.",
            color = TextSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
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
            Text("Central de Suporte & Ajuda GOS", color = TextPrimary, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PlanCard(
    badge: String,
    title: String,
    price: String,
    perks: List<String>,
    ctaText: String,
    accent: Color,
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
            Text(badge, color = accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text(title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(price, color = accent, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)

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
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF042F2E)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text(ctaText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}
