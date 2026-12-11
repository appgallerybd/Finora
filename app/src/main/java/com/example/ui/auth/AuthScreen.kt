package com.example.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.AppLanguage
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.DeepNavyDark
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.SoftMint

@Composable
fun AuthScreen(
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    loading: Boolean,
    error: String?,
    onGoogleSignIn: () -> Unit
) {
    val bn = currentLanguage == AppLanguage.BENGALI
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(DeepNavyDark, DeepNavy, MaterialTheme.colorScheme.background)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Soft ambient accents in the background.
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 74.dp, y = 70.dp)
                .size(190.dp),
            shape = CircleShape,
            color = EmeraldGreen.copy(alpha = 0.10f)
        ) {}
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-90).dp, y = (-70).dp)
                .size(210.dp),
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.035f)
        ) {}

        TextButton(
            onClick = { onLanguageChange(if (bn) AppLanguage.ENGLISH else AppLanguage.BENGALI) },
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
        ) {
            Text(if (bn) "English" else "বাংলা", color = Color.White)
        }

        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = EmeraldGreen.copy(alpha = 0.16f),
                modifier = Modifier.size(76.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = SoftMint,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Finora",
                color = Color.White,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(10.dp))
            Text(
                if (bn) "আপনার অর্থের হিসাব থাকুক সহজ" else "Take control of your money",
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (bn) "আয়, ব্যয় ও সঞ্চয়—সবকিছু এক জায়গায়, সহজ ও নিরাপদে।"
                else "Income, expenses and savings — beautifully organized in one secure place.",
                color = SoftMint.copy(alpha = 0.88f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(30.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (bn) "স্বাগতম" else "Welcome back",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (bn) "আপনার Google অ্যাকাউন্ট দিয়ে প্রবেশ করুন"
                        else "Sign in securely with your Google account",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (!error.isNullOrBlank()) {
                        Spacer(Modifier.height(16.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                error,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    Button(
                        onClick = onGoogleSignIn,
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldGreen,
                            contentColor = Color.White
                        )
                    ) {
                        if (loading) {
                            CircularProgressIndicator(
                                Modifier.size(22.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("G", color = Color.White, fontWeight = FontWeight.ExtraBold)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                if (bn) "Google দিয়ে চালিয়ে যান" else "Continue with Google",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = EmeraldGreen.copy(alpha = 0.12f),
                            modifier = Modifier.size(7.dp)
                        ) {}
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (bn) "Supabase দ্বারা সুরক্ষিত Authentication"
                            else "Secure authentication powered by Supabase",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}
