package com.example.pphticket

import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions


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

    private var isCheckingMode by mutableStateOf(false)
    private var scannedCardStatus by mutableStateOf("")

    private var studentName by mutableStateOf("")
    private var selectedClass by mutableStateOf("")
    private var expandedDropdown by mutableStateOf(false)

    private var checkScreenColor by mutableStateOf(Color.White)
    private var activeTicketId by mutableStateOf<String?>(null)
    private var isCurrentlyInside by mutableStateOf(false)

    private var showSoldTicketDialog by mutableStateOf(false)
    private var lastSoldUid by mutableStateOf("")

    private val db = FirebaseFirestore.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        scannedCardStatus = getString(R.string.status_ready)

        setContent {
            val navController = rememberNavController()

            // 1. We move the BackStack tracker up here so the Surface can see it!
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route

            val classOptions = stringArrayResource(id = R.array.school_classes)
            if (selectedClass.isEmpty() && classOptions.isNotEmpty()) {
                selectedClass = classOptions[0]
            }

            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    // 2. The Surface now actively listens to currentRoute AND checkScreenColor!
                    color = if (isCheckingMode && currentRoute == "scanner") checkScreenColor else MaterialTheme.colorScheme.background
                ) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        bottomBar = {
                            NavigationBar(containerColor = Color(0xFFE0E0E0)) {
                                // 3. The bottom bar uses the exact same currentRoute variable
                                NavigationBarItem(
                                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Scanner") },
                                    label = { Text(stringResource(R.string.nav_scanner)) },
                                    selected = currentRoute == "scanner",
                                    onClick = { navController.navigate("scanner") }
                                )
                                NavigationBarItem(
                                    icon = { Icon(Icons.Filled.Info, contentDescription = "Stats") },
                                    label = { Text(stringResource(R.string.nav_statistics)) },
                                    selected = currentRoute == "stats",
                                    onClick = { navController.navigate("stats") }
                                )
                            }
                        }
                    ) { innerPadding ->

                        // 3. NavHost applies the exact padding automatically
                        NavHost(
                            navController = navController,
                            startDestination = "scanner",
                            modifier = Modifier.padding(innerPadding).fillMaxSize()
                        ) {

                            composable("scanner") {
                                // No more Surface here! Just a simple Column.
                                Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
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
                                        Text(if (isCheckingMode) stringResource(id = R.string.button_switch_to_sales) else stringResource(id = R.string.button_switch_to_checking))
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    if (isCheckingMode) CheckingModeScreen() else SalesModeScreen(classOptions)
                                    SoldTicketDialog()
                                }
                            }

                            composable("stats") {
                                StatisticsScreen()
                            }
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
    fun DataMatrixImage(content: String, sizeDp: Int = 300) {
        val bitmap = remember(content) {
            try {
                val matrix = MultiFormatWriter().encode(
                    content, BarcodeFormat.DATA_MATRIX, sizeDp, sizeDp
                )
                Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
                    for (x in 0 until matrix.width) {
                        for (y in 0 until matrix.height) {
                            setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                        }
                    }
                }
            } catch (e: Exception) { null }
        }

        bitmap?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Backup ticket code",
                modifier = Modifier.size(sizeDp.dp)
            )
        } ?: Text("Error generating code")
    }

    @Composable
    fun SoldTicketDialog() {
        if (showSoldTicketDialog && lastSoldUid.isNotEmpty()) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { showSoldTicketDialog = false }
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                    ) {
                        Text("Ticket Sold!", style = MaterialTheme.typography.headlineSmall)
                        Spacer(modifier = Modifier.height(16.dp))
                        DataMatrixImage(lastSoldUid, sizeDp = 280)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Have the student screenshot this code")
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { showSoldTicketDialog = false }) {
                            Text("Done")
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun SalesModeScreen(classOptions: Array<String>) {
        val context = LocalContext.current
        val sharedPrefs = context.getSharedPreferences("TicketingPrefs", MODE_PRIVATE)

        // Load the saved username when the screen opens (defaults to empty if none exists)
        var sellerUsername by remember {
            mutableStateOf(sharedPrefs.getString("saved_username", "") ?: "")
        }

        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text(text = stringResource(id = R.string.sales_mode_title), style = MaterialTheme.typography.headlineMedium)

            Spacer(modifier = Modifier.height(16.dp))

            // --- NEW: Seller Username Input ---
            OutlinedTextField(
                value = sellerUsername,
                onValueChange = { newValue ->
                    sellerUsername = newValue
                    // Instantly save it to the phone's local storage so it persists forever
                    sharedPrefs.edit().putString("saved_username", newValue).apply()
                },
                label = { Text(stringResource(id = R.string.seller_username_label)) },
                modifier = Modifier.fillMaxWidth()
            )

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
        Column(modifier = Modifier.fillMaxSize()) {

            // 1. SCROLLABLE MIDDLE SECTION
            Column(
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f) // This forces the text to take all space EXCEPT the buttons
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()) // Only the text scrolls!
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
            }

            // 2. PINNED BOTTOM BUTTONS (Outside the scroll area)
            if (activeTicketId != null) {
                Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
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
                Text(
                    text = stringResource(id = R.string.checking_instructions_text),
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }
    }


    @Composable
    fun StatisticsScreen() {
        // --- 1. Load the active username from SharedPreferences here too ---
        val context = LocalContext.current
        val sharedPrefs = context.getSharedPreferences("TicketingPrefs", MODE_PRIVATE)
        val activeUsername = sharedPrefs.getString("saved_username", "UnknownSeller") ?: "UnknownSeller"

        var totalSold by remember { mutableStateOf(0) }
        var currentlyInside by remember { mutableStateOf(0) }
        var mySales by remember { mutableStateOf(0) }
        var isLoading by remember { mutableStateOf(true) }

        DisposableEffect(Unit) {
            val listener = db.collection("tickets").addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("STATS", "Listen failed.", error)
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    var tempTotal = 0
                    var tempInside = 0
                    var tempMySales = 0

                    for (document in snapshot.documents) {
                        val ticket = document.toObject(Ticket::class.java)
                        if (ticket != null) {
                            tempTotal++

                            // --- 2. Compare against the dynamically loaded username! ---
                            if (ticket.sellerUsername == activeUsername) {
                                tempMySales++
                            }

                            val entries = ticket.entryTimestamps.size
                            val exits = ticket.exitTimestamps.size
                            if (entries > exits) {
                                tempInside++
                            }
                        }
                    }

                    totalSold = tempTotal
                    currentlyInside = tempInside
                    mySales = tempMySales
                    isLoading = false
                }
            }

            onDispose {
                listener.remove()
            }
        }

        // ... Keep the rest of your StatisticsScreen UI exactly the same ...


        // --- UI LAYOUT ---
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(id = R.string.stats_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(32.dp))

            if (isLoading) {
                Text("Načítavam dáta (Loading...)", style = MaterialTheme.typography.titleMedium)
            } else {
                // Calculate how many people we are still waiting for
                val expected = totalSold - currentlyInside

                // 1. Total Sold Card
                StatCard(
                    title = "Celkovo predaných lístkov",
                    value = totalSold.toString(),
                    color = Color(0xFF2196F3) // Blue
                )

                // 2. Currently Inside Card
                StatCard(
                    title = "Prítomní hostia dnu",
                    value = currentlyInside.toString(),
                    color = Color(0xFF4CAF50) // Green
                )

                // 3. Yet to Arrive Card
                StatCard(
                    title = "Ešte sa očakáva",
                    value = expected.toString(),
                    color = Color(0xFFFF9800) // Orange
                )

                Spacer(modifier = Modifier.height(32.dp))

                // Gamification Leaderboard snippet
                Text(
                    text = "Moje predané lístky: $mySales",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color(0xFFFFC107), // Gold
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    // A reusable UI widget to make the stats look like nice, colorful cards
    @Composable
    fun StatCard(title: String, value: String, color: Color) {
        Surface(
            color = color.copy(alpha = 0.2f), // Light translucent background
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(text = value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = color)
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

                    // Grab the saved username at the exact moment of the scan
                    val sharedPrefs = this@MainActivity.getSharedPreferences("TicketingPrefs",
                        MODE_PRIVATE
                    )
                    val activeSeller = sharedPrefs.getString("saved_username", "UnknownSeller") ?: "UnknownSeller"

                    val newTicket = Ticket(
                        uid = hexString,
                        studentName = studentName,
                        studentClass = selectedClass,
                        sellerUsername = activeSeller, // Uses the dynamic seller now!
                        entryTimestamps = emptyList(),
                        exitTimestamps = emptyList(),
                        isValidated = false
                    )
                    db.collection("tickets").document(hexString).set(newTicket)
                        .addOnSuccessListener {
                            scannedCardStatus = getString(R.string.status_success, hexString)
                            lastSoldUid = hexString
                            showSoldTicketDialog = true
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
