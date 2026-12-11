package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BitcoinOrange
import com.example.ui.theme.DisplayFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.76f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(20f) }

    val pulseTransition = rememberInfiniteTransition(label = "radar_splash_pulse")
    val ring1Progress by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring1"
    )
    val ring2Progress by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, delayMillis = 550, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2"
    )

    LaunchedEffect(Unit) {
        launch {
            logoAlpha.animateTo(1f, tween(durationMillis = 620, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(1.03f, tween(durationMillis = 650, easing = FastOutSlowInEasing))
            logoScale.animateTo(1.0f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
        }
        delay(320)
        launch {
            textAlpha.animateTo(1f, tween(durationMillis = 540, easing = FastOutSlowInEasing))
        }
        launch {
            textOffsetY.animateTo(0f, tween(durationMillis = 540, easing = FastOutSlowInEasing))
        }
        delay(1900)
        onFinished()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("splash_screen")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(280.dp)
            ) {
                // Subtle animated Bitcoin-orange radar waves radiating behind the logo
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(logoAlpha.value)
                ) {
                    val maxRadius = size.minDimension / 2f
                    val minRadius = maxRadius * 0.45f

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(BitcoinOrange.copy(alpha = 0.22f), Color.Transparent),
                            radius = maxRadius * 0.85f
                        )
                    )

                    listOf(ring1Progress, ring2Progress).forEach { progress ->
                        val radius = minRadius + (maxRadius - minRadius) * progress
                        val alpha = (1f - progress) * 0.45f
                        drawCircle(
                            color = BitcoinOrange.copy(alpha = alpha),
                            radius = radius,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }

                // Exact user-provided Manulex logo seamlessly integrated on pure black
                Image(
                    painter = painterResource(R.drawable.logo_manulex),
                    contentDescription = stringResource(R.string.brand_logo_cd),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(236.dp)
                        .scale(logoScale.value)
                        .alpha(logoAlpha.value)
                        .testTag("splash_logo_image")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset(y = textOffsetY.value.dp)
                    .alpha(textAlpha.value)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.brand_btc),
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFF8FAFC)
                    )
                    Text(
                        text = stringResource(R.string.brand_radar),
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                        color = BitcoinOrange
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                color = Color(0xFFF8FAFC),
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append(stringResource(R.string.brand_byline_prefix))
                        }
                        withStyle(
                            SpanStyle(
                                color = BitcoinOrange,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        ) {
                            append(stringResource(R.string.brand_byline_author))
                        }
                    },
                    fontSize = 22.sp,
                    letterSpacing = 0.2.sp,
                    modifier = Modifier.testTag("splash_byline_text")
                )
            }
        }
    }
}
