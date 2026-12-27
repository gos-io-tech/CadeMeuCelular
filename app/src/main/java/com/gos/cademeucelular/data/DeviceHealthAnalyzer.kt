package com.gos.cademeucelular.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DeviceHealthReport(
    val score: Int = 100,
    val verdictTitle: String = "",
    val verdictSubtitle: String = "",
    val storageUsedPercent: Int = 0,
    val storageFreeGb: Double = 0.0,
    val storageTotalGb: Double = 0.0,
    val ramUsedPercent: Int = 0,
    val ramAvailMb: Long = 0L,
    val ramTotalGb: Double = 0.0,
    val batteryLevel: Int = -1,
    val batteryTempC: Double = 0.0,
    val batteryHealthLabel: String = "Boa",
    val batteryHealthOk: Boolean = true,
    val securityPatch: String = "",
    val securityPatchAgeMonths: Int = 0,
    val androidVersionLabel: String = "",
    val sensorSummary: String = "",
    val recommendations: List<String> = emptyList(),
)

/**
 * Raio-X / Saude do Celular ("Esta na hora de trocar?"):
 * Calcula score 0-100 com metricas reais de armazenamento, RAM, bateria, patch de seguranca e sensores.
 */
object DeviceHealthAnalyzer {

    val SAFE_TRADE_IN_CHECKLIST: List<String> = listOf(
        "Faca backup das fotos e conversas do WhatsApp na nuvem ou PC.",
        "Salve o IMEI (*#06#) e a Nota Fiscal no Cofre do CadeMeuCelular.",
        "Desative senhas de apps bancarios e autorize o novo aparelho antes de apagar o antigo.",
        "Remova sua conta Google em Configuracoes > Contas (evita bloqueio FRP para o comprador).",
        "Retire o chip SIM / cartao SD e faca a restauracao de fabrica completa.",
    )

    fun analyze(context: Context, nowMs: Long = System.currentTimeMillis()): DeviceHealthReport {
        // 1. Armazenamento interno
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalBytes = stat.totalBytes.coerceAtLeast(1L)
        val availBytes = stat.availableBytes.coerceAtLeast(0L)
        val usedBytes = (totalBytes - availBytes).coerceAtLeast(0L)
        val storageUsedPct = ((usedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        val gbDiv = 1024.0 * 1024.0 * 1024.0
        val storageFreeGb = availBytes / gbDiv
        val storageTotalGb = totalBytes / gbDiv

        // 2. Memoria RAM
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRam = memInfo.totalMem.coerceAtLeast(1L)
        val availRam = memInfo.availMem.coerceAtLeast(0L)
        val ramUsedPct = (((totalRam - availRam) * 100L) / totalRam).toInt().coerceIn(0, 100)
        val ramAvailMb = availRam / (1024L * 1024L)
        val ramTotalGb = totalRam / gbDiv

        // 3. Bateria (saude, nivel e temperatura)
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val batteryPct = if (level >= 0) (level * 100) / scale else -1
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10.0
        val healthCode = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
            ?: BatteryManager.BATTERY_HEALTH_GOOD
        val (healthLabel, healthOk) = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Boa" to true
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Superaquecendo" to false
            BatteryManager.BATTERY_HEALTH_DEAD -> "Degradada" to false
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Sobretensao" to false
            BatteryManager.BATTERY_HEALTH_COLD -> "Muito fria" to true
            else -> "Atencao" to false
        }

        // 4. Patch de seguranca
        val patchStr = Build.VERSION.SECURITY_PATCH.orEmpty()
        val patchAgeMonths = computePatchAgeMonths(patchStr, nowMs)

        // 5. Sensores
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val hasAccel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        val hasGyro = sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
        val hasProx = sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null
        val sensorSummary = listOfNotNull(
            if (hasAccel) "Acelerometro OK" else null,
            if (hasGyro) "Giroscopio OK" else null,
            if (hasProx) "Proximidade OK" else null,
        ).joinToString(" • ").ifBlank { "Sensores basicos" }

        val computed = computeScore(
            storageUsedPercent = storageUsedPct,
            ramUsedPercent = ramUsedPct,
            batteryTempC = tempC,
            batteryHealthOk = healthOk,
            securityPatchAgeMonths = patchAgeMonths,
            sdkInt = Build.VERSION.SDK_INT,
        )

        return DeviceHealthReport(
            score = computed.first,
            verdictTitle = computed.second,
            verdictSubtitle = computed.third.first,
            storageUsedPercent = storageUsedPct,
            storageFreeGb = storageFreeGb,
            storageTotalGb = storageTotalGb,
            ramUsedPercent = ramUsedPct,
            ramAvailMb = ramAvailMb,
            ramTotalGb = ramTotalGb,
            batteryLevel = batteryPct,
            batteryTempC = tempC,
            batteryHealthLabel = healthLabel,
            batteryHealthOk = healthOk,
            securityPatch = patchStr.ifBlank { "Nao informado" },
            securityPatchAgeMonths = patchAgeMonths,
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            sensorSummary = sensorSummary,
            recommendations = computed.third.second,
        )
    }

    fun computePatchAgeMonths(patchYmd: String, nowMs: Long = System.currentTimeMillis()): Int {
        if (patchYmd.length < 10) return 0
        val parsed = runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(patchYmd.take(10))?.time
        }.getOrNull() ?: return 0
        val diffDays = TimeUnit.MILLISECONDS.toDays((nowMs - parsed).coerceAtLeast(0L))
        return (diffDays / 30L).toInt().coerceAtLeast(0)
    }

    /** Calculo puro e deterministico (testavel em unit tests) do score 0-100 e recomendacoes. */
    fun computeScore(
        storageUsedPercent: Int,
        ramUsedPercent: Int,
        batteryTempC: Double,
        batteryHealthOk: Boolean,
        securityPatchAgeMonths: Int,
        sdkInt: Int,
    ): Triple<Int, String, Pair<String, List<String>>> {
        var score = 100
        val recs = mutableListOf<String>()

        when {
            storageUsedPercent >= 92 -> {
                score -= 30
                recs += "Armazenamento critico ($storageUsedPercent% cheio): use o Limpa Galeria e Limpeza Profunda agora."
            }
            storageUsedPercent >= 82 -> {
                score -= 18
                recs += "Armazenamento alto ($storageUsedPercent%): remova videos pesados, APKs e apps esquecidos."
            }
            storageUsedPercent >= 70 -> {
                score -= 8
                recs += "Espaco moderado ($storageUsedPercent%): uma limpeza rapida ajuda na fluidez."
            }
        }

        when {
            ramUsedPercent >= 90 -> {
                score -= 18
                recs += "RAM sob alta pressao ($ramUsedPercent%): feche apps em segundo plano e desinstale apps pesados."
            }
            ramUsedPercent >= 80 -> {
                score -= 10
                recs += "Uso elevado de RAM ($ramUsedPercent%): evite manter muitos apps abertos."
            }
        }

        if (!batteryHealthOk) {
            score -= 22
            recs += "Saude da bateria reportou alerta: considere calibrar ou avaliar troca de bateria."
        }
        if (batteryTempC >= 43.0) {
            score -= 14
            recs += "Temperatura elevada (${"%.1f".format(batteryTempC)}°C): evite usar enquanto carrega."
        } else if (batteryTempC >= 39.0) {
            score -= 6
            recs += "Bateria morna (${"%.1f".format(batteryTempC)}°C): ative o alerta de carga em 80%."
        }

        when {
            securityPatchAgeMonths >= 24 -> {
                score -= 20
                recs += "Patch de seguranca sem atualizacao ha $securityPatchAgeMonths meses — redobre cuidado com links e apps bancarios."
            }
            securityPatchAgeMonths >= 12 -> {
                score -= 10
                recs += "Patch de seguranca com $securityPatchAgeMonths meses de defasagem."
            }
        }

        if (sdkInt < 30) {
            score -= 10
            recs += "Versao antiga do Android (API $sdkInt): varios apps bancarios tendem a encerrar suporte."
        }

        val finalScore = score.coerceIn(5, 100)
        val (title, subtitle) = when {
            finalScore >= 80 -> "Saude Excelente ($finalScore/100)" to
                "Seu celular ainda tem muito folego! Nao precisa trocar agora."
            finalScore >= 60 -> "Saude Boa ($finalScore/100)" to
                "Uma limpeza de galeria e apps esquecidos ja deve deixar o aparelho bem mais rapido."
            finalScore >= 40 -> "Atencao ($finalScore/100)" to
                "Gargalos relevantes detectados. Faca a limpeza profunda e monitore bateria/seguranca."
            else -> "Hora de Planejar a Troca ($finalScore/100)" to
                "Armazenamento, bateria ou patches de seguranca estao bem defasados. Veja o Checklist de Troca Segura."
        }

        if (recs.isEmpty()) {
            recs += "Tudo em ordem! Mantenha o alerta de carga em 80% para preservar a bateria."
        }

        return Triple(finalScore, title, subtitle to recs)
    }
}
