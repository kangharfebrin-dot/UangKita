package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.financial.MoneyParser
import com.example.domain.model.AccountType
import com.example.domain.model.DomainResult
import com.example.ui.theme.*
import com.example.utils.DateUtils
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizationSetupScreen(
    isDark: Boolean,
    isBusy: Boolean,
    legacyTxCount: Int,
    onSubmitSetup: (
        orgName: String,
        treasurerName: String,
        accountName: String,
        accountType: AccountType,
        openingBalance: Long,
        cutOffDate: String,
        pinOptional: String?
    ) -> Unit
) {
    val context = LocalContext.current
    var orgName by remember { mutableStateOf("") }
    var treasurerName by remember { mutableStateOf("") }
    var accountName by remember { mutableStateOf("Kas Tunai") }
    var accountType by remember { mutableStateOf(AccountType.CASH) }
    var openingBalanceStr by remember { mutableStateOf("0") }
    var cutOffDate by remember { mutableStateOf(DateUtils.yesterdayIso()) }
    var pinStr by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val gradientColors = if (isDark) {
        listOf(FluentGradientDark1, FluentGradientDark2, FluentGradientDark3)
    } else {
        listOf(FluentGradientLight1, FluentGradientLight2, FluentGradientLight3)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Banner (UangKita 3-stop gradient)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(gradientColors))
                    .padding(24.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = "UangKita — Kas Karang Taruna",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                    Text(
                        text = "Siapkan identitas organisasi dan akun kas utama untuk memulai pencatatan keuangan Bendahara secara offline & aman.",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp
                    )
                }
            }

            if (legacyTxCount > 0) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Text(
                        text = "Info Migrasi: Ditemukan $legacyTxCount transaksi pribadi lama. Data lama telah diamankan di Arsip Legacy dan tidak dicampurkan ke kas organisasi.",
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = orgName,
                        onValueChange = { orgName = it; localError = null },
                        label = { Text("Nama Karang Taruna *") },
                        placeholder = { Text("Contoh: Karang Taruna Tunas Muda RW 05") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )

                    OutlinedTextField(
                        value = treasurerName,
                        onValueChange = { treasurerName = it; localError = null },
                        label = { Text("Nama Bendahara *") },
                        placeholder = { Text("Contoh: Budi Santoso") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )

                    OutlinedTextField(
                        value = accountName,
                        onValueChange = { accountName = it },
                        label = { Text("Nama Akun Kas Utama") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )

                    Text("Tipe Akun Utama", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccountType.entries.forEach { t ->
                            FilterChip(
                                selected = accountType == t,
                                onClick = { accountType = t },
                                label = { Text(t.label, fontSize = 11.sp) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = openingBalanceStr,
                        onValueChange = { openingBalanceStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Saldo Awal Kas (Rp, opsional)") },
                        prefix = { Text("Rp ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )

                    OutlinedTextField(
                        value = cutOffDate,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Tanggal Cut-Off Saldo Awal") },
                        supportingText = { Text("Transaksi operasional normal dicatat setelah tanggal cut-off.") },
                        trailingIcon = {
                            IconButton(onClick = {
                                val cal = Calendar.getInstance().apply {
                                    timeInMillis = DateUtils.isoDateToMillis(cutOffDate)
                                }
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        cutOffDate = String.format("%04d-%02d-%02d", y, m + 1, d)
                                    },
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            }) {
                                Icon(Icons.Default.CalendarToday, contentDescription = "Pilih Tanggal")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )

                    OutlinedTextField(
                        value = pinStr,
                        onValueChange = { pinStr = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("PIN Kunci Lokal (Opsional, 4-6 digit)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )

                    if (localError != null) {
                        Text(
                            text = localError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Button(
                        onClick = {
                            if (orgName.isBlank()) {
                                localError = "Nama Karang Taruna wajib diisi."
                                return@Button
                            }
                            if (treasurerName.isBlank()) {
                                localError = "Nama Bendahara wajib diisi."
                                return@Button
                            }
                            val parsedBal = if (openingBalanceStr.isBlank() || openingBalanceStr == "0") {
                                0L
                            } else {
                                when (val r = MoneyParser.parseNonNegativeRupiah(openingBalanceStr)) {
                                    is DomainResult.Success -> r.data
                                    is DomainResult.Failure -> {
                                        localError = r.error.message
                                        return@Button
                                    }
                                }
                            }
                            if (pinStr.isNotEmpty() && pinStr.length < 4) {
                                localError = "PIN minimal 4 digit angka (atau kosongkan jika tidak ingin pakai PIN)."
                                return@Button
                            }
                            onSubmitSetup(
                                orgName.trim(),
                                treasurerName.trim(),
                                accountName.trim().ifEmpty { "Kas Tunai" },
                                accountType,
                                parsedBal,
                                cutOffDate,
                                pinStr.takeIf { it.isNotEmpty() }
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Mulai Kelola Kas Karang Taruna", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PinLockScreen(
    orgName: String,
    isDark: Boolean,
    onUnlock: (String, (Boolean) -> Unit) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Kunci PIN",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(orgName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(
                "Masukkan PIN Bendahara untuk membuka buku kas",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter { c -> c.isDigit() }.take(6); errorMsg = null },
                label = { Text("PIN Lokal") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            if (errorMsg != null) {
                Spacer(Modifier.height(8.dp))
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    onUnlock(pin) { ok ->
                        if (!ok) {
                            errorMsg = "PIN salah. Silakan coba lagi."
                            pin = ""
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Buka Aplikasi", fontWeight = FontWeight.Bold)
            }
        }
    }
}
