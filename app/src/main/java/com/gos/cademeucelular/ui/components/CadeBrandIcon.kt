package com.gos.cademeucelular.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gos.cademeucelular.R
import com.gos.cademeucelular.ui.theme.EmeraldPrimary

/**
 * Ícone oficial do CadêMeuCelular (Celular + Lupa + Chave), espelhando exatamente
 * as camadas do Adaptive Icon (ic_launcher_background + ic_launcher_foreground)
 * com enquadramento da safe-zone de 66dp.
 */
@Composable
fun CadeBrandIcon(
    size: Dp,
    modifier: Modifier = Modifier,
    borderColor: Color = EmeraldPrimary.copy(alpha = 0.40f),
) {
    val shape = RoundedCornerShape(size * 0.26f)
    Surface(
        shape = shape,
        color = Color(0xFF081224),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.size(size),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_background),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                contentDescription = "Ícone CadêMeuCelular",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = 1.38f,
                        scaleY = 1.38f,
                    ),
            )
        }
    }
}
