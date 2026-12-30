package com.gos.cademeucelular.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gos.cademeucelular.ui.components.CadeBrandIcon
import com.gos.cademeucelular.ui.theme.AmberWarn
import com.gos.cademeucelular.ui.theme.BgCard
import com.gos.cademeucelular.ui.theme.BgCardElevated
import com.gos.cademeucelular.ui.theme.BgDeep
import com.gos.cademeucelular.ui.theme.BorderSubtle
import com.gos.cademeucelular.ui.theme.CrimsonAlert
import com.gos.cademeucelular.ui.theme.CyanAccent
import com.gos.cademeucelular.ui.theme.EmeraldPrimary
import com.gos.cademeucelular.ui.theme.ProGold
import com.gos.cademeucelular.ui.theme.TextPrimary
import com.gos.cademeucelular.ui.theme.TextSecondary

private enum class HelpCategory(val label: String) {
    ALL("Tudo"),
    PROTECTION("Proteção"),
    TRIGGERS("Gatilhos & B.O."),
    CLEANER("Limpeza PRO"),
    WEB_PLANS("Web & Planos"),
}

private data class HelpFeatureItem(
    val id: String,
    val category: HelpCategory,
    val title: String,
    val badge: String,
    val isPro: Boolean,
    val icon: ImageVector,
    val accent: Color,
    val summary: String,
    val whereToAccess: String,
    val steps: List<String>,
    val targetTab: Int? = null,
)

private val ALL_HELP_FEATURES = listOf(
    HelpFeatureItem(
        id = "sos_panic",
        category = HelpCategory.PROTECTION,
        title = "Botão do Pânico • SOS (Ligação + WhatsApp + SMS + GPS)",
        badge = "Teste + Todos",
        isPro = false,
        icon = Icons.Default.Call,
        accent = CrimsonAlert,
        summary = "Em emergências, liga para seu contato principal, envia SMS automático com link do Google Maps para todos os N contatos e prepara o envio em 1 toque no WhatsApp.",
        whereToAccess = "Aba Proteção → card vermelho \"Botão do Pânico • SOS\".",
        steps = listOf(
            "Toque em \"Contatos\" no card SOS para cadastrar quantos familiares/amigos desejar e escolher quem recebe a Ligação Principal.",
            "Escolha um dos 3 modelos prontos (Socorro Urgente, Mal-estar/Saúde ou Situação Insegura) ou personalize a mensagem.",
            "Toque em \"Liberar Telefone e SMS\" para disparo automático e use \"Pré-visualizar mensagem\" para conferir como chega.",
            "Na hora da emergência, toque em \"SOS • PEDIR AJUDA\": uma contagem de 3 segundos protege contra toque acidental; ao confirmar, o app liga, dispara SMS + GPS, registra no Painel Web e abre os botões de 1 toque do WhatsApp (Grupo e individual).",
        ),
        targetTab = 0,
    ),
    HelpFeatureItem(
        id = "permissions_wizard",
        category = HelpCategory.PROTECTION,
        title = "Assistente de Permissões (Blindagem 4/4)",
        badge = "Essencial",
        isPro = false,
        icon = Icons.Default.AdminPanelSettings,
        accent = AmberWarn,
        summary = "Guia passo a passo para liberar GPS, 2º plano, Notificações e Bloqueio Remoto sem travar nas telas do Android.",
        whereToAccess = "Aba Proteção → banner \"Falta ativar permissão(ões)\" ou Checklist de Blindagem.",
        steps = listOf(
            "Toque em \"Ativar permissões passo a passo\" no card superior da aba Proteção.",
            "Siga cada etapa (GPS, GPS em 2º Plano → 'Permitir o tempo todo', Notificações e Bloqueio Remoto).",
            "Ao conceder e voltar para o app, o assistente avança sozinho para o próximo passo.",
            "No Checklist de Blindagem você também pode liberar Não Perturbe (DND) e Isenção de Bateria.",
        ),
        targetTab = 0,
    ),
    HelpFeatureItem(
        id = "web_panel",
        category = HelpCategory.WEB_PLANS,
        title = "Painel Web de Emergência (Qualquer Navegador)",
        badge = "Teste + Todos",
        isPro = false,
        icon = Icons.Default.OpenInBrowser,
        accent = EmeraldPrimary,
        summary = "Localize no mapa, toque sirene máxima, ative o Modo Perdido, exiba mensagem ou bloqueie a tela de qualquer PC ou celular emprestado.",
        whereToAccess = "Aba Proteção → botão \"Painel Web\" ou acesse https://cademeucelular.vercel.app.",
        steps = listOf(
            "Abra o site em qualquer navegador e entre com o mesmo e-mail e senha do app.",
            "Escolha o aparelho no topo para ver o mapa em tempo real, bateria, operadora e última posição.",
            "Use os botões de 1 toque: Tocar Sirene Máxima, Localizar Agora, Modo Perdido (30s), Mensagem na Tela ou Bloquear Tela.",
            "Se esquecer a senha, toque em \"Esqueci minha senha\" para redefinir por e-mail.",
        ),
        targetTab = 0,
    ),
    HelpFeatureItem(
        id = "gps_lost_mode",
        category = HelpCategory.PROTECTION,
        title = "Sincronizar GPS & Modo Perdido (30s)",
        badge = "Teste + Todos",
        isPro = false,
        icon = Icons.Default.GpsFixed,
        accent = CyanAccent,
        summary = "Atualiza a posição sob demanda ou mantém envio contínuo de coordenadas a cada 30 segundos em movimento.",
        whereToAccess = "Aba Proteção → Ações Rápidas (\"Sincronizar GPS\" e \"Modo Perdido\") ou Painel Web.",
        steps = listOf(
            "Toque em \"Sincronizar GPS\" para enviar localização, nível de bateria e operadora na hora.",
            "Ative o \"Modo Perdido\" para rastreamento contínuo mesmo com a tela bloqueada.",
            "No Painel Web, clique em \"Abrir Rota\" para traçar o caminho direto no Google Maps.",
        ),
        targetTab = 0,
    ),
    HelpFeatureItem(
        id = "siren_flash",
        category = HelpCategory.PROTECTION,
        title = "Sirene Máxima + Lanterna (e Como Parar Fácil)",
        badge = "Teste + Todos",
        isPro = false,
        icon = Icons.AutoMirrored.Filled.VolumeUp,
        accent = AmberWarn,
        summary = "Toca sirene no volume máximo e pisca o flash mesmo no silencioso ou Não Perturbe — e agora você silencia em 1 segundo sem complicação.",
        whereToAccess = "Aba Proteção → \"Tocar Sirene\", Painel Web, SMS Offline, WhatsApp ou Palmas.",
        steps = listOf(
            "Conceda o reforço \"Furar Modo Não Perturbe (DND)\" no Checklist de Blindagem para máxima garantia.",
            "Acione pelo Painel Web, por SMS (CadeMeuCelular_bip_PIN), WhatsApp ou batendo palmas.",
            "Para PARAR O ALARME facilmente (3 formas instantâneas):",
            "1) Toque no botão gigante \"PARAR ALARME AGORA\" (na tela cheia, na notificação ou no banner vermelho no topo do app).",
            "2) Aperte qualquer tecla física lateral (Volume +, Volume - ou botão Ligar/Desligar).",
            "3) Vire o celular de tela para baixo (ou vire ao contrário se já estava virado).",
            "Obs.: apenas no Modo Não Mexa antifurto (com PIN configurado) continua exigindo o PIN secreto para impedir que terceiros desliguem a sirene.",
        ),
        targetTab = 0,
    ),
    HelpFeatureItem(
        id = "clap_finder",
        category = HelpCategory.PROTECTION,
        title = "Encontrar por Palmas (Anti-Bolso & Anti-Moto)",
        badge = "Teste + Todos",
        isPro = false,
        icon = Icons.Default.GraphicEq,
        accent = CyanAccent,
        summary = "Perdeu o celular em casa entre almofadas ou móveis? Bata 2 ou 3 palmas e ele toca e pisca — com bloqueio automático no bolso, na rua e contra barulho de moto.",
        whereToAccess = "Aba Proteção → cartão \"Encontrar por Palmas\".",
        steps = listOf(
            "Ative a chave de \"Encontrar por Palmas\" e autorize o uso do microfone.",
            "Blindagem automática na rua e no bolso: o app pausa sensores e microfone quando a tela está ligada, quando está fora do Wi-Fi (opção \"Só no Wi-Fi\" ativa por padrão), quando detecta bolso/bolsa (sensor de proximidade) ou enquanto você anda.",
            "Economia inteligente de bateria: pausa automaticamente quando está no carregador, na madrugada (23h–07h) e quando a bateria chega em ≤ 20% (para preservar GPS/WhatsApp/SMS), além de usar motor de áudio eco 8 kHz com 4x menos despertares de CPU.",
            "O microfone só arma após a tela apagar e o celular ficar parado pelo tempo escolhido (padrão: 60s — ajustável para 4s, 30s, 60s ou 2 min), aplicando filtro de frequência que rejeita motos, vento e trânsito.",
            "Toque no cartão para escolher 2 palmas ou 3 palmas (anti-ruído), ajustar sensibilidade (Baixa, Média ou Alta), personalizar as pausas de bateria e conferir o registro do último alarme disparado.",
            "Quando o alarme tocar, pare em 1 segundo tocando no botão grande, apertando o Volume ou virando o celular.",
        ),
        targetTab = 0,
    ),
    HelpFeatureItem(
        id = "anti_touch",
        category = HelpCategory.PROTECTION,
        title = "Modo Não Mexa (Carregador & Movimento)",
        badge = "Teste + Todos",
        isPro = false,
        icon = Icons.Default.Lock,
        accent = EmeraldPrimary,
        summary = "Dispara alarme se alguém tirar o celular da tomada ou pegar o aparelho da mesa sem autorização.",
        whereToAccess = "Aba Proteção → cartão \"Modo Não Mexa\".",
        steps = listOf(
            "Ative \"Alerta ao desconectar carregador\" antes de deixar o celular carregando em locais públicos.",
            "Ative \"Alerta de movimento\" ao apoiar o telefone em uma mesa ou balcão (há 4 segundos de carência para apoiá-lo).",
            "Se você tiver cadastrado um PIN na aba Gatilhos, o alarme antifurto exigirá esse PIN na tela para silenciar; se não tiver PIN, você pode desarmar pelo botão na tela ou na notificação.",
        ),
        targetTab = 0,
    ),
    HelpFeatureItem(
        id = "offline_sms_whatsapp",
        category = HelpCategory.TRIGGERS,
        title = "Gatilhos Diretos: SMS Offline & WhatsApp Pessoal",
        badge = "Sem Bot",
        isPro = false,
        icon = Icons.Default.Sms,
        accent = EmeraldPrimary,
        summary = "Controle o celular perdido mesmo sem internet (SMS) ou por mensagem no seu próprio WhatsApp — com frases prontas, backup por e-mail e envio para um contato.",
        whereToAccess = "Aba Gatilhos → seção \"Gatilhos Diretos (SMS Offline & WhatsApp)\".",
        steps = listOf(
            "Defina um PIN (4 a 8 dígitos), ligue SMS Offline e/ou WhatsApp Pessoal (libere o \"Acesso a Notificações\" para o WhatsApp) e toque em Salvar.",
            "Confira o selo verde \"PIN SALVO\" e \"ATIVO\" na frase (ex.: CadeMeuCelular_bip_2203) — se aparecer amarelo \"NÃO SALVO\", basta tocar em Salvar abaixo para ativar a mudança.",
            "Use os botões de 1 toque para Copiar ou Compartilhar a frase. Ao salvar, o app também pode enviar automaticamente uma cópia para o seu e-mail.",
            "Você também pode digitar o telefone de um familiar e enviar os comandos prontos por WhatsApp ou SMS em 1 toque.",
            "Comandos (aceita também o prefixo curto CMC_): _bip_PIN (sirene), _gps_PIN (mapa), _perdido_PIN (modo perdido), _bloquear_PIN (travar tela), _msg_PIN texto, _parar_PIN e _achei_PIN.",
        ),
        targetTab = 2,
    ),
    HelpFeatureItem(
        id = "vault_bo",
        category = HelpCategory.TRIGGERS,
        title = "Cofre Digital, IMEI & Kit B.O. (Celular Seguro)",
        badge = "Teste + Todos",
        isPro = false,
        icon = Icons.Default.Shield,
        accent = CyanAccent,
        summary = "Guarda IMEI, Nota Fiscal (número + foto) e Contato Anjo prontos para registrar B.O. e acionar o Celular Seguro Gov.br.",
        whereToAccess = "Aba Gatilhos → seção \"Cofre do Aparelho\" e Painel Web → \"Kit B.O.\".",
        steps = listOf(
            "Preencha o apelido do aparelho, IMEI (use o leitor assistido ou disque *#06# e cole), Nota Fiscal e Contato Anjo.",
            "Anexe opcionalmente a foto da Nota Fiscal pelo botão da câmera/galeria.",
            "Em caso de roubo, abra o Painel Web e clique em \"Imprimir / PDF\" para gerar o resumo do B.O. ou abra o Celular Seguro Gov.br.",
        ),
        targetTab = 2,
    ),
    HelpFeatureItem(
        id = "health_battery",
        category = HelpCategory.CLEANER,
        title = "Saúde do Aparelho & Guardião de Bateria",
        badge = "PRO",
        isPro = true,
        icon = Icons.Default.BatteryChargingFull,
        accent = ProGold,
        summary = "Monitora RAM, armazenamento, temperatura e avisa ao atingir a carga ideal ou superaquecimento.",
        whereToAccess = "Aba Limpeza → sub-aba \"Saúde\".",
        steps = listOf(
            "Abra a aba Limpeza e confira os medidores de Armazenamento, Memória RAM e Temperatura.",
            "Configure a porcentagem alvo de carga (ex.: 85% ou 90%) e o alerta de superaquecimento para prolongar a vida útil da bateria.",
        ),
        targetTab = 1,
    ),
    HelpFeatureItem(
        id = "gallery_tinder",
        category = HelpCategory.CLEANER,
        title = "Limpeza de Galeria (Deslizar + Lixeira em Lote)",
        badge = "PRO",
        isPro = true,
        icon = Icons.Default.PhotoLibrary,
        accent = ProGold,
        summary = "Revise fotos, prints, mídias do WhatsApp e vídeos deslizando para Lixeira ou Manter, com envio em lote para a Lixeira do Android.",
        whereToAccess = "Aba Limpeza → sub-aba \"Galeria\".",
        steps = listOf(
            "Conceda permissão de mídia e escolha um filtro (Tudo, Prints, WhatsApp, Vídeos ou Grandes).",
            "Deslize para a esquerda (ou toque em Lixeira) para excluir, ou para a direita (Manter) para guardar.",
            "Marque \"Perguntar uma única vez por sessão (em lote)\" para acumular várias fotos e enviá-las juntas para a Lixeira com 1 única confirmação do Android.",
            "Errou? Use o botão \"Desfazer\" antes de confirmar o lote.",
        ),
        targetTab = 1,
    ),
    HelpFeatureItem(
        id = "apps_uninstall_realign",
        category = HelpCategory.CLEANER,
        title = "Desinstalador Inteligente & Realinhar Ícones",
        badge = "PRO",
        isPro = true,
        icon = Icons.Default.Apps,
        accent = ProGold,
        summary = "Mostra quais apps ocupam mais espaço, classifica o risco de desinstalação e ajuda a eliminar espaços vazios na tela inicial.",
        whereToAccess = "Aba Limpeza → sub-aba \"Apps\".",
        steps = listOf(
            "Veja os selos automáticos de segurança: Verde (Seguro remover), Amarelo (Avaliar antes — bancos/mensageiros/nuvem) e Vermelho (Essencial do sistema — não desinstalar).",
            "Use os filtros rápidos por recomendação e toque em \"Desinstalar\" — o app pede confirmação extra em itens sensíveis.",
            "Depois de remover apps, toque em \"Realinhar Apps\" para abrir o guia exato da sua tela inicial (Samsung One UI, Motorola, Xiaomi, Pixel, etc.) e fechar os buracos entre ícones.",
        ),
        targetTab = 1,
    ),
    HelpFeatureItem(
        id = "deep_files",
        category = HelpCategory.CLEANER,
        title = "Arquivos Grandes & Downloads Esquecidos",
        badge = "PRO",
        isPro = true,
        icon = Icons.Default.FolderOpen,
        accent = ProGold,
        summary = "Localiza APKs antigos, vídeos pesados e documentos grandes em Downloads e pastas públicas.",
        whereToAccess = "Aba Limpeza → sub-aba \"Arquivos\".",
        steps = listOf(
            "Autorize o acesso aos arquivos quando solicitado e toque em \"Escanear\".",
            "Selecione os arquivos que não precisa mais e toque em \"Remover selecionados\" para liberar espaço imediatamente.",
        ),
        targetTab = 1,
    ),
    HelpFeatureItem(
        id = "sms_cleaner",
        category = HelpCategory.CLEANER,
        title = "Limpeza Inteligente de SMS (OTP & Spam)",
        badge = "PRO",
        isPro = true,
        icon = Icons.Default.DeleteSweep,
        accent = ProGold,
        summary = "Identifica códigos temporários (OTP) vencidos, promoções e mensagens antigas para limpar sua caixa de entrada.",
        whereToAccess = "Aba Limpeza → sub-aba \"SMS\".",
        steps = listOf(
            "Toque em \"Analisar SMS\" e conceda permissão de leitura.",
            "Revise as categorias sugeridas (OTP vencido, spam/promoções) e selecione o que deseja remover.",
            "Para apagar SMS no Android, aceite definir temporariamente o app como SMS padrão e depois restaure seu app de mensagens normal em 1 toque.",
        ),
        targetTab = 1,
    ),
    HelpFeatureItem(
        id = "link_scanner",
        category = HelpCategory.CLEANER,
        title = "Detector Anti-Golpe (Links Suspeitos)",
        badge = "PRO",
        isPro = true,
        icon = Icons.Default.Link,
        accent = ProGold,
        summary = "Verifica se um link recebido por WhatsApp, SMS ou e-mail tenta imitar bancos, Correios, Gov.br ou usa encurtadores arriscados.",
        whereToAccess = "Aba Limpeza → sub-aba \"Links\" (ou compartilhe qualquer link do WhatsApp direto para o CadêMeuCelular).",
        steps = listOf(
            "Copie o link suspeito (sem abrir no navegador!), cole na sub-aba \"Links\" e toque em \"Verificar Link\".",
            "Você também pode tocar em Compartilhar no WhatsApp/SMS e escolher \"CadêMeuCelular\" para analisar na hora.",
            "Leia o veredito de risco e os motivos encontrados antes de clicar.",
        ),
        targetTab = 1,
    ),
    HelpFeatureItem(
        id = "plans_pix_support",
        category = HelpCategory.WEB_PLANS,
        title = "Teste Grátis, Planos Pix (3 Passos), Download & Suporte",
        badge = "Sem Assinatura",
        isPro = false,
        icon = Icons.Default.QrCode2,
        accent = EmeraldPrimary,
        summary = "7 dias grátis (Encontrar Celular + Botão SOS); depois escolha Ação Única 24h, Individual (1 ano) ou Familiar (3 contas / 1 ano) via Pix sem renovação automática.",
        whereToAccess = "Aba Planos (ou selo do plano no topo) • Download sempre atualizado em /baixar.",
        steps = listOf(
            "1) Na aba Planos, escolha seu plano e toque em gerar Pix — depois toque no botão verde \"Copiar Pix Copia e Cola\".",
            "2) Abra o app do seu banco → Pix → Pix Copia e Cola → confirme o pagamento.",
            "3) Volte ao app e toque em \"Já paguei\" para liberar as ferramentas PRO na hora.",
            "Para baixar ou indicar sempre a versão mais recente do app, use o link permanente https://cademeucelular.vercel.app/baixar.",
            "Precisa de atendimento humano com protocolo? Toque em \"Central de Suporte\" na aba Planos ou acesse /suporte.",
        ),
        targetTab = 3,
    ),
    HelpFeatureItem(
        id = "uninstall_app_guide",
        category = HelpCategory.WEB_PLANS,
        title = "Como Desinstalar o CadêMeuCelular (Desativar Administrador)",
        badge = "1 Toque",
        isPro = false,
        icon = Icons.Default.DeleteOutline,
        accent = CrimsonAlert,
        summary = "Quando o Bloqueio Remoto (Administrador do Dispositivo) está ativo, o Android protege o app contra desinstalação comum. Remova em 1 toque direto pelo app.",
        whereToAccess = "Aba Planos → rolar até o final → \"Desinstalar o CadêMeuCelular\".",
        steps = listOf(
            "Abra a aba Planos, role até o final e toque em \"Desinstalar o CadêMeuCelular\".",
            "Confirme tocando em \"Sim, desinstalar\": o app desativa automaticamente o Administrador do Dispositivo, encerra os alertas ativos e abre a confirmação oficial do Android.",
            "Se preferir fazer manualmente pelas Configurações do Android (Samsung/Motorola/Xiaomi): vá em Configurações → Segurança e privacidade → Outras configurações de segurança → Apps do administrador do aparelho → desative o CadêMeuCelular e depois desinstale normalmente.",
        ),
        targetTab = 3,
    ),
)

@Composable
fun HelpGuideDialog(
    isLoggedIn: Boolean,
    onNavigateToTab: ((Int) -> Unit)? = null,
    onOpenSupport: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(HelpCategory.ALL) }
    var expandedId by rememberSaveable { mutableStateOf<String?>(ALL_HELP_FEATURES.first().id) }

    val filtered = remember(searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        ALL_HELP_FEATURES.filter { item ->
            val catOk = selectedCategory == HelpCategory.ALL || item.category == selectedCategory
            if (!catOk) return@filter false
            if (q.isEmpty()) return@filter true
            item.title.lowercase().contains(q) ||
                item.summary.lowercase().contains(q) ||
                item.whereToAccess.lowercase().contains(q) ||
                item.steps.any { it.lowercase().contains(q) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = BgDeep,
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CadeBrandIcon(size = 38.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ajuda & Guia Completo",
                            color = TextPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                        )
                        Text(
                            text = "${ALL_HELP_FEATURES.size} funcionalidades explicadas passo a passo",
                            color = TextSecondary,
                            fontSize = 11.sp,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar ajuda", tint = TextSecondary)
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Busca rápida
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar recurso (ex: palmas, SMS, lixeira, IMEI...)", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CyanAccent) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Limpar busca", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(8.dp))

                // Filtros por categoria
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HelpCategory.entries.forEach { cat ->
                        val selected = selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = cat },
                            label = {
                                Text(
                                    text = cat.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary.copy(alpha = 0.22f),
                                selectedLabelColor = EmeraldPrimary,
                            ),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                Spacer(Modifier.height(8.dp))

                // Lista de funcionalidades
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Nenhuma funcionalidade encontrada para \"$searchQuery\".",
                            color = TextSecondary,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filtered, key = { it.id }) { item ->
                            val isExpanded = searchQuery.isNotBlank() || expandedId == item.id
                            HelpFeatureCard(
                                item = item,
                                expanded = isExpanded,
                                canNavigate = isLoggedIn && item.targetTab != null && onNavigateToTab != null,
                                onToggle = {
                                    expandedId = if (expandedId == item.id) null else item.id
                                },
                                onGoToTab = {
                                    val tab = item.targetTab
                                    if (tab != null && onNavigateToTab != null) {
                                        onDismiss()
                                        onNavigateToTab(tab)
                                    }
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                Spacer(Modifier.height(10.dp))

                // Rodapé: Suporte + Fechar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onOpenSupport != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenSupport()
                            },
                            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.SupportAgent,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text("Suporte Online", color = CyanAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = Color(0xFF042F2E),
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = if (onOpenSupport != null) Modifier.weight(1f) else Modifier.fillMaxWidth(),
                    ) {
                        Text("Entendi", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpFeatureCard(
    item: HelpFeatureItem,
    expanded: Boolean,
    canNavigate: Boolean,
    onToggle: () -> Unit,
    onGoToTab: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = BgCard,
        border = BorderStroke(
            width = 1.dp,
            color = if (expanded) item.accent.copy(alpha = 0.55f) else BorderSubtle,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = item.accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(item.icon, contentDescription = null, tint = item.accent, modifier = Modifier.size(20.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = item.title,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = (if (item.isPro) ProGold else EmeraldPrimary).copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = item.badge,
                            color = if (item.isPro) ProGold else EmeraldPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Recolher" else "Expandir",
                    tint = TextSecondary,
                )
            }

            Text(
                text = item.summary,
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BgCardElevated,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Onde acessar:",
                                color = CyanAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                            )
                            Text(
                                text = item.whereToAccess,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )

                            HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 2.dp))

                            Text(
                                text = "Como usar:",
                                color = EmeraldPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                            )
                            item.steps.forEachIndexed { idx, step ->
                                val prefix = if (step.startsWith("•")) "" else "${idx + 1}. "
                                Text(
                                    text = "$prefix$step",
                                    color = TextPrimary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                        }
                    }

                    if (canNavigate) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = onGoToTab) {
                                Text(
                                    text = when (item.targetTab) {
                                        0 -> "Ir para aba Proteção →"
                                        1 -> "Ir para aba Limpeza →"
                                        2 -> "Ir para aba Gatilhos →"
                                        else -> "Ir para aba Planos →"
                                    },
                                    color = CyanAccent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
