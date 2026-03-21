package com.example.pphticket

import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.FirebaseFirestore
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import com.google.firebase.firestore.FieldValue
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.width


// 1. Data Class
data class Ticket(
    val uid: String = "",
    val studentName: String = "",
    val studentClass: String = "",
    val sellerUsername: String = "",
    val entryTimestamps: List<Long> = emptyList(),
    val exitTimestamps: List<Long> = emptyList(),
    val isValidated: Boolean = false
)

// 2. Main Activity
class MainActivity : ComponentActivity(), NfcAdapter.ReaderCallback {

    private var nfcAdapter: NfcAdapter? = null
    private val currentUser = "StaffMember1"

    private var isCheckingMode by mutableStateOf(false)
    private var scannedCardStatus by mutableStateOf("")

    private var studentName by mutableStateOf("")
    private var selectedClass by mutableStateOf("")
    private var expandedDropdown by mutableStateOf(false)

    private var checkScreenColor by mutableStateOf(Color.White)
    private var activeTicketId by mutableStateOf<String?>(null)
    private var isCurrentlyInside by mutableStateOf(false)

    private val db = FirebaseFirestore.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        scannedCardStatus = getString(R.string.status_ready)

        setContent {
            val classOptions = stringArrayResource(id = R.array.school_classes)
            if (selectedClass.isEmpty() && classOptions.isNotEmpty()) {
                selectedClass = classOptions[0]
            }

            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = if (isCheckingMode) checkScreenColor else MaterialTheme.colorScheme.background
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {

                        LiveDigitalClock()

                        Button(
                            onClick = {
                                isCheckingMode = !isCheckingMode
                                scannedCardStatus = getString(R.string.status_ready)
                                checkScreenColor = Color.White
                                activeTicketId = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (isCheckingMode) stringResource(id = R.string.button_switch_to_sales)
                                else stringResource(id = R.string.button_switch_to_checking)
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (isCheckingMode) {
                            CheckingModeScreen()
                        } else {
                            SalesModeScreen(classOptions)
                        }
                    }
                }
            }
        }
    }

    // 3. UI Functions
    @Composable
    fun LiveDigitalClock() {
        var currentTime by remember { mutableStateOf("") }

        LaunchedEffect(Unit) {
            val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            while (true) {
                currentTime = timeFormatter.format(Date())
                delay(1000L)
            }
        }

        Surface(
            color = Color(0xFFE0E0E0),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
        ) {
            Text(
                text = currentTime,
                style = MaterialTheme.typography.displayMedium,
                color = Color.Black,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(8.dp)
            )
        }
    }

    @Composable
    fun SalesModeScreen(classOptions: Array<String>) {
        Column {
            Text(text = stringResource(id = R.string.sales_mode_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = studentName,
                onValueChange = { studentName = it },
                label = { Text(stringResource(id = R.string.full_name_label)) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(16.dp))
            Box {
                Button(onClick = { expandedDropdown = true }) {
                    Text(stringResource(id = R.string.class_prefix) + selectedClass)
                }
                DropdownMenu(
                    expanded = expandedDropdown,
                    onDismissRequest = { expandedDropdown = false },
                    modifier = Modifier.heightIn(max = 400.dp)
                ) {
                    classOptions.forEach { className ->
                        DropdownMenuItem(
                            text = { Text(className) },
                            onClick = {
                                selectedClass = className
                                expandedDropdown = false
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
            Text(text = stringResource(id = R.string.status_prefix) + scannedCardStatus, style = MaterialTheme.typography.titleMedium)
            Text(text = stringResource(id = R.string.instructions_text))
        }
    }

    @Composable
    fun CheckingModeScreen() {
        Column(
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Text(text = stringResource(id = R.string.checking_mode_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(32.dp))

            if (activeTicketId != null && isCurrentlyInside) {
                Surface(
                    color = Color.Yellow,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.warning_already_inside),
                        color = Color.Black,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(16.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }

            Text(
                text = scannedCardStatus,
                style = MaterialTheme.typography.headlineSmall,
                color = if (checkScreenColor == Color.White) Color.Black else Color.White
            )

            Spacer(modifier = Modifier.height(32.dp))

            if (activeTicketId != null) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { logTimestamp(activeTicketId!!, "entryTimestamps") },
                        modifier = Modifier.weight(1f),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20))
                    ) {
                        Text(stringResource(id = R.string.button_mark_entry))
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Button(
                        onClick = { logTimestamp(activeTicketId!!, "exitTimestamps") },
                        modifier = Modifier.weight(1f),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C))
                    ) {
                        Text(stringResource(id = R.string.button_mark_exit))
                    }
                }
            } else {
                Text(text = stringResource(id = R.string.checking_instructions_text))
            }
        }
    }

    // 4. Logic Functions
    private fun logTimestamp(ticketId: String, arrayField: String) {
        val currentTime = System.currentTimeMillis()
        db.collection("tickets").document(ticketId)
            .update(arrayField, FieldValue.arrayUnion(currentTime))
            .addOnSuccessListener {
                scannedCardStatus = getString(R.string.status_action_saved, if (arrayField == "entryTimestamps") "ENTRY" else "EXIT")
                activeTicketId = null
                checkScreenColor = Color.White
            }
            .addOnFailureListener { e ->
                scannedCardStatus = getString(R.string.status_db_error, e.message)
            }
    }

    override fun onResume() {
        super.onResume()
        val flags = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_V or NfcAdapter.FLAG_READER_NFC_F
        nfcAdapter?.enableReaderMode(this, this, flags, null)
    }

    override fun onPause() {
        super.onPause()
        nfcAdapter?.disableReaderMode(this)
    }

    override fun onTagDiscovered(tag: Tag?) {
        tag?.let {
            val idBytes = it.id
            val hexString = idBytes.joinToString("") { byte -> "%02X".format(byte) }

            if (isCheckingMode) {
                scannedCardStatus = getString(R.string.status_checking_db, hexString)
                activeTicketId = null
                isCurrentlyInside = false

                db.collection("tickets").document(hexString).get()
                    .addOnSuccessListener { document ->
                        if (document.exists()) {
                            val ticket = document.toObject(Ticket::class.java)
                            if (ticket != null) {
                                val entriesCount = ticket.entryTimestamps.size
                                val exitsCount = ticket.exitTimestamps.size
                                isCurrentlyInside = entriesCount > exitsCount

                                val locationStatus = if (isCurrentlyInside) getString(R.string.status_currently_inside)
                                else getString(R.string.status_currently_outside)

                                scannedCardStatus = getString(R.string.status_entry_allowed, ticket.studentName, ticket.studentClass) +
                                        "\n$locationStatus\nEntries: $entriesCount | Exits: $exitsCount"

                                checkScreenColor = Color(0xFF4CAF50)
                                activeTicketId = hexString
                            }
                        } else {
                            scannedCardStatus = getString(R.string.status_entry_denied)
                            checkScreenColor = Color(0xFFF44336)
                        }
                    }
                    .addOnFailureListener { e ->
                        scannedCardStatus = getString(R.string.status_db_error, e.message)
                        checkScreenColor = Color.Yellow
                    }
            } else {
                if (studentName.isNotBlank()) {
                    scannedCardStatus = getString(R.string.status_saving, hexString)
                    val newTicket = Ticket(
                        uid = hexString, studentName = studentName, studentClass = selectedClass,
                        sellerUsername = currentUser, entryTimestamps = emptyList(),
                        exitTimestamps = emptyList(), isValidated = false
                    )
                    db.collection("tickets").document(hexString).set(newTicket)
                        .addOnSuccessListener {
                            scannedCardStatus = getString(R.string.status_success, hexString)
                            studentName = ""
                        }.addOnFailureListener { e ->
                            scannedCardStatus = getString(R.string.status_error_saving, e.message)
                        }
                } else {
                    scannedCardStatus = getString(R.string.status_error_name, hexString)
                }
            }
        }
    }
}
