package com.example.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.AppLanguage
import com.example.data.remote.SupabaseAuthClient
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.DeepNavyDark
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.SoftMint
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(currentLanguage: AppLanguage, onLanguageChange: (AppLanguage) -> Unit, onAuthSuccess: (SupabaseAuthClient.User) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val auth = remember(context) { SupabaseAuthClient(context) }
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }; var register by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }; var error by remember { mutableStateOf<String?>(null) }; var notice by remember { mutableStateOf<String?>(null) }
    val bn = currentLanguage == AppLanguage.BENGALI
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(DeepNavyDark, DeepNavy, MaterialTheme.colorScheme.background))).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).widthIn(max=520.dp).align(Alignment.TopCenter), horizontalAlignment=Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                Row(verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Rounded.AccountBalanceWallet, null, tint=EmeraldGreen); Spacer(Modifier.width(10.dp)); Text("Finora", color=Color.White, style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold) }
                TextButton(onClick={onLanguageChange(if(bn) AppLanguage.ENGLISH else AppLanguage.BENGALI)}) { Text(if(bn) "EN" else "বাংলা", color=Color.White) }
            }
            Spacer(Modifier.height(44.dp))
            Text(if(bn) "আপনার অর্থের হিসাব থাকুক সহজ" else "Take control of your money", color=Color.White, style=MaterialTheme.typography.headlineMedium, textAlign=TextAlign.Center, fontWeight=FontWeight.Bold)
            Text(if(bn) "নিরাপদে লগইন করুন অথবা নতুন অ্যাকাউন্ট খুলুন।" else "Sign in securely or create a new account.", color=SoftMint, textAlign=TextAlign.Center)
            Spacer(Modifier.height(28.dp))
            Card(Modifier.fillMaxWidth(), shape=RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(20.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(if(register) { if(bn) "নতুন অ্যাকাউন্ট" else "Create account" } else { if(bn) "লগইন" else "Welcome back" }, style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold)
                    if(register) OutlinedTextField(name,{name=it},label={Text(if(bn) "আপনার নাম" else "Name")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(email,{email=it},label={Text("Email")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(password,{password=it},label={Text(if(bn) "পাসওয়ার্ড" else "Password")},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
                    if(!error.isNullOrBlank()) Text(error!!,color=MaterialTheme.colorScheme.error)\n                    if(!notice.isNullOrBlank()) Text(notice!!,color=EmeraldGreen)
                    Button(onClick={error=null;loading=true;scope.launch { val result=if(register) auth.signUp(email,password,name) else auth.signIn(email,password); loading=false; result.onSuccess{onAuthSuccess(it.user)}.onFailure{error=it.localizedMessage ?: "Authentication failed"} }},enabled=!loading && email.isNotBlank() && password.isNotBlank() && (!register || name.isNotBlank()),modifier=Modifier.fillMaxWidth().height(52.dp),colors=ButtonDefaults.buttonColors(containerColor=EmeraldGreen)) {
                        if(loading) CircularProgressIndicator(Modifier.size(22.dp),color=Color.White) else Text(if(register) {if(bn) "রেজিস্ট্রেশন করুন" else "Create account"} else {if(bn) "লগইন করুন" else "Sign in"},color=Color.White)
                    }
                    if (!register) {
                        TextButton(
                            onClick = {
                                error = null
                                notice = null
                                loading = true
                                scope.launch {
                                    auth.requestPasswordReset(email)
                                        .onSuccess {
                                            notice = if (bn) {
                                                "পাসওয়ার্ড রিসেটের নির্দেশনা আপনার ইমেইলে পাঠানো হয়েছে (যদি অ্যাকাউন্টটি থাকে)।"
                                            } else {
                                                "If an account exists for this email, password reset instructions have been sent."
                                            }
                                        }
                                        .onFailure { error = it.localizedMessage ?: "Password reset failed" }
                                    loading = false
                                }
                            },
                            enabled = !loading && email.isNotBlank(),
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text(if (bn) "পাসওয়ার্ড ভুলে গেছেন?" else "Forgot password?")
                        }
                    }
                    TextButton(onClick={register=!register;error=null;notice=null},modifier=Modifier.align(Alignment.CenterHorizontally)) { Text(if(register) {if(bn) "আগে থেকেই অ্যাকাউন্ট আছে? লগইন" else "Already registered? Sign in"} else {if(bn) "নতুন ব্যবহারকারী? অ্যাকাউন্ট খুলুন" else "New user? Create account"}) }
                }
            }
            Spacer(Modifier.height(18.dp)); Text(if(bn) "Supabase Authentication দ্বারা সুরক্ষিত" else "Secured by Supabase Authentication",color=SoftMint)
        }
    }
}
