package com.example.ui.components

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.data.local.*
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import com.example.util.DateUtils
import com.example.util.LocalAppStrings
import com.example.util.SecurityUtils

@Composable
fun SyncStatusBadge(
    syncHealth: SyncHealth,
    pendingCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val (label, tint, bg) = when (syncHealth) {
        SyncHealth.SYNCED -> Triple(
            if (pendingCount > 0) "$pendingCount ${strings.pendingChanges}" else strings.syncSynced,
            EmeraldGreen,
            EmeraldGreen.copy(alpha = 0.14f)
        )
        SyncHealth.SYNCING -> Triple(strings.syncSyncing, TransferBlue, TransferBlue.copy(alpha = 0.14f))
        SyncHealth.OFFLINE -> Triple(strings.syncOffline, WarningAmber, WarningAmber.copy(alpha = 0.16f))
        SyncHealth.SYNC_FAILED -> Triple(strings.syncFailed, ExpenseCoral, ExpenseCoral.copy(alpha = 0.14f))
    }
    val icon = when (syncHealth) {
        SyncHealth.SYNCED -> Icons.Rounded.CloudDone
        SyncHealth.SYNCING -> Icons.Rounded.CloudSync
        SyncHealth.OFFLINE -> Icons.Rounded.CloudOff
        SyncHealth.SYNC_FAILED -> Icons.Rounded.SyncProblem
    }

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
        modifier = modifier.testTag("sync_status_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

fun parseColorSafe(hex: String, fallback: Color = EmeraldGreen): Color =
    try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }

fun iconForName(iconName: String): ImageVector = when (iconName) {
    "work" -> Icons.Rounded.Work
    "storefront" -> Icons.Rounded.Storefront
    "laptop" -> Icons.Rounded.LaptopMac
    "trending_up" -> Icons.AutoMirrored.Rounded.TrendingUp
    "home" -> Icons.Rounded.Home
    "card_giftcard" -> Icons.Rounded.CardGiftcard
    "savings" -> Icons.Rounded.Savings
    "attach_money" -> Icons.Rounded.AttachMoney
    "restaurant" -> Icons.Rounded.Restaurant
    "shopping_cart" -> Icons.Rounded.ShoppingCart
    "directions_car" -> Icons.Rounded.DirectionsCar
    "shopping_bag" -> Icons.Rounded.ShoppingBag
    "bolt" -> Icons.Rounded.Bolt
    "school" -> Icons.Rounded.School
    "medical_services" -> Icons.Rounded.MedicalServices
    "movie" -> Icons.Rounded.Movie
    "flight" -> Icons.Rounded.Flight
    "family_restroom" -> Icons.Rounded.FamilyRestroom
    "spa" -> Icons.Rounded.Spa
    "wifi" -> Icons.Rounded.Wifi
    "subscriptions" -> Icons.Rounded.Subscriptions
    "receipt_long" -> Icons.AutoMirrored.Rounded.ReceiptLong
    "payments" -> Icons.Rounded.Payments
    "account_balance" -> Icons.Rounded.AccountBalance
    "credit_card" -> Icons.Rounded.CreditCard
    "smartphone" -> Icons.Rounded.Smartphone
    "swap_horiz" -> Icons.Rounded.SwapHoriz
    else -> Icons.Rounded.Category
}

@Composable
fun CategoryIconBadge(
    iconName: String,
    colorHex: String,
    sizeDp: Int = 42
) {
    val color = parseColorSafe(colorHex)
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape((sizeDp / 3).dp))
            .background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = iconForName(iconName),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size((sizeDp * 0.52f).dp)
        )
    }
}

@Composable
fun TransactionRowCard(
    tx: TransactionEntity,
    category: CategoryEntity?,
    account: AccountEntity?,
    toAccount: AccountEntity?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val txType = TransactionType.safeValueOf(tx.type)
    val iconName = when (txType) {
        TransactionType.TRANSFER -> "swap_horiz"
        else -> category?.iconName ?: "receipt_long"
    }
    val colorHex = when (txType) {
        TransactionType.TRANSFER -> "#3B82F6"
        TransactionType.INCOME -> category?.colorHex ?: "#16A879"
        TransactionType.EXPENSE -> category?.colorHex ?: "#E5484D"
    }
    val title = when (txType) {
        TransactionType.TRANSFER -> "${account?.name ?: strings.account} → ${toAccount?.name ?: strings.toAccount}"
        else -> tx.description.ifBlank { category?.name ?: strings.category }
    }
    val subtitle = buildString {
        if (txType != TransactionType.TRANSFER) {
            append(category?.name ?: "")
            if (account != null) append(" • ${account.name}")
        } else {
            append(strings.transfer)
        }
        append(" • ${DateUtils.formatShortDate(tx.transactionDateEpoch)}")
    }
    val amountColor = when (txType) {
        TransactionType.INCOME -> IncomeGreen
        TransactionType.EXPENSE -> ExpenseCoral
        TransactionType.TRANSFER -> TransferBlue
    }
    val prefix = when (txType) {
        TransactionType.INCOME -> "+"
        TransactionType.EXPENSE -> "-"
        TransactionType.TRANSFER -> ""
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("transaction_item_${tx.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryIconBadge(iconName = iconName, colorHex = colorHex, sizeDp = 44)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$prefix${CurrencyFormatter.format(tx.amount, tx.currency)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = amountColor
                )
                if (tx.syncStatus != SyncStatus.SYNCED.name) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarningAmber
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(EmeraldGreen.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(28.dp))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(14.dp))
                FilledTonalButton(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun FinoraLockScreen(
    expectedPinHash: String,
    biometricEnabled: Boolean,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var entered by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun launchBiometric() {
        val activity = context as? FragmentActivity ?: return
        val bm = BiometricManager.from(context)
        if (bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) != BiometricManager.BIOMETRIC_SUCCESS) return
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlocked()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(strings.unlockApp)
            .setSubtitle(strings.tagline)
            .setNegativeButtonText(strings.enterPin)
            .build()
        prompt.authenticate(info)
    }

    LaunchedEffect(biometricEnabled) {
        if (biometricEnabled) launchBiometric()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = strings.unlockApp,
                tint = EmeraldGreen,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = strings.unlockApp,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = strings.enterPin,
                style = MaterialTheme.typography.bodyMedium,
                color = SoftMint.copy(alpha = 0.8f)
            )
            Spacer(modifier = Modifier.height(22.dp))

            // PIN dots
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { idx ->
                    val filled = idx < entered.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (filled) EmeraldGreen else Color.White.copy(alpha = 0.25f))
                    )
                }
            }

            if (errorText != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(errorText!!, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall)
            }

            Spacer(modifier = Modifier.height(26.dp))

            val digits = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("BIO", "0", "DEL")
            )
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                digits.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        row.forEach { key ->
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.1f))
                                    .clickable {
                                        errorText = null
                                        when (key) {
                                            "DEL" -> if (entered.isNotEmpty()) entered = entered.dropLast(1)
                                            "BIO" -> if (biometricEnabled) launchBiometric()
                                            else -> if (entered.length < 4) {
                                                entered += key
                                                if (entered.length == 4) {
                                                    if (SecurityUtils.verifyPin(entered, expectedPinHash)) {
                                                        onUnlocked()
                                                    } else {
                                                        entered = ""
                                                        errorText = "Incorrect PIN"
                                                    }
                                                }
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                when (key) {
                                    "DEL" -> Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Backspace", tint = Color.White)
                                    "BIO" -> if (biometricEnabled) {
                                        Icon(Icons.Rounded.Fingerprint, contentDescription = "Biometric", tint = EmeraldGreen)
                                    }
                                    else -> Text(key, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
