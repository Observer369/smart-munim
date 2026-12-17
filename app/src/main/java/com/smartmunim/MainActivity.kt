package com.smartmunim

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val database by lazy {
        Room.databaseBuilder(
            applicationContext,
            LedgerDatabase::class.java,
            "smart-munim.db",
        ).build()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    LedgerScreen(database.ledgerDao())
                }
            }
        }
    }
}

@Entity(tableName = "ledger_entries")
data class LedgerEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val description: String,
    val amountPaise: Long,
    val isIncome: Boolean,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface LedgerDao {
    @Query("SELECT * FROM ledger_entries ORDER BY createdAt DESC")
    fun observeEntries(): Flow<List<LedgerEntry>>

    @Insert
    suspend fun insert(entry: LedgerEntry)
}

@Database(entities = [LedgerEntry::class], version = 1, exportSchema = false)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
}

@Composable
private fun LedgerScreen(ledgerDao: LedgerDao) {
    val entries by ledgerDao.observeEntries().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var description by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var isIncome by rememberSaveable { mutableStateOf(false) }
    val amountPaise = remember(amount) { parseAmountInPaise(amount) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
    ) {
        Text("Smart Munim", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(20.dp))

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Description") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it },
            label = { Text("Amount (INR)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !isIncome,
                onClick = { isIncome = false },
                label = { Text("Expense") },
            )
            FilterChip(
                selected = isIncome,
                onClick = { isIncome = true },
                label = { Text("Income") },
            )
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val value = amountPaise ?: return@Button
                scope.launch {
                    ledgerDao.insert(
                        LedgerEntry(
                            description = description.trim(),
                            amountPaise = value,
                            isIncome = isIncome,
                        ),
                    )
                    description = ""
                    amount = ""
                }
            },
            enabled = description.isNotBlank() && amountPaise != null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Add entry")
        }

        Spacer(Modifier.height(24.dp))
        Text("Recent entries", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(entries, key = LedgerEntry::id) { entry ->
                EntryCard(entry)
            }
        }
    }
}

@Composable
private fun EntryCard(entry: LedgerEntry) {
    val currency = remember {
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"))
    }
    val amount = currency.format(BigDecimal.valueOf(entry.amountPaise, 2))

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(entry.description, style = MaterialTheme.typography.titleMedium)
                Text(if (entry.isIncome) "Income" else "Expense")
            }
            Text(
                text = "${if (entry.isIncome) "+" else "-"}$amount",
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

private fun parseAmountInPaise(value: String): Long? = try {
    value.trim()
        .toBigDecimal()
        .takeIf { it.signum() > 0 }
        ?.movePointRight(2)
        ?.setScale(0, RoundingMode.HALF_UP)
        ?.longValueExact()
        ?.takeIf { it > 0 }
} catch (_: NumberFormatException) {
    null
} catch (_: ArithmeticException) {
    null
}
