package com.example.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepNavyDark, DeepNavy, MaterialTheme.colorScheme.background)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp).widthIn(max = 520.dp).align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AccountBalanceWallet, null, tint = EmeraldGreen)
                Spacer(Modifier.width(10.dp))
                Text("Finora", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(32.dp))
            Text(
                if (bn) "আপনার অর্থের হিসাব থাকুক সহজ" else "Take control of your money",
                color = Color.White, style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (bn) "আপনার Google অ্যাকাউন্ট দিয়ে নিরাপদে প্রবেশ করুন।"
                else "Sign in securely with your Google account.",
                color = SoftMint, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(28.dp))
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (bn) "Google দিয়ে চালিয়ে যান" else "Continue with Google",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(20.dp))
                    if (!error.isNullOrBlank()) {
                        Text(error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                    }
                    Button(
                        onClick = onGoogleSignIn,
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
                    ) {
                        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White)
                        else {
                            Text("G", color = Color.White, fontWeight = FontWeight.ExtraBold)
                            Spacer(Modifier.width(12.dp))
                            Text(if (bn) "Sign in with Google" else "Sign in with Google", color = Color.White)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(if (bn) "Supabase দ্বারা সুরক্ষিত Google Authentication" else "Secure Google authentication powered by Supabase",
                color = SoftMint, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = { onLanguageChange(if (bn) AppLanguage.ENGLISH else AppLanguage.BENGALI) }) {
                Text(if (bn) "English" else "বাংলা", color = Color.White)
            }
        }
    }
}
