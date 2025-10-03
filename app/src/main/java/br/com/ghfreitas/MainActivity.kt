package br.com.ghfreitas

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel


data class Contact(
    val id: String,
    val name: String,
    val phoneNumber: String
)

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            // Permissions granted, check dialer role
            checkAndRequestDefaultDialerRole()
        } else {
            Toast.makeText(this, "Permissions are required for this app", Toast.LENGTH_LONG).show()
        }
    }

    private val dialerRoleRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val isDefaultDialer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val telecomManager = getSystemService(TelecomManager::class.java)
            packageName == telecomManager?.defaultDialerPackage
        } else {
            false
        }

        if (isDefaultDialer) {
            Toast.makeText(
                this,
                "Easy Caller is now your default phone app - caller ID will work!",
                Toast.LENGTH_LONG
            ).show()
            android.util.Log.d("MainActivity", "App is now default dialer")
        } else {
            Toast.makeText(
                this,
                "Please set Easy Caller as default phone app for caller ID",
                Toast.LENGTH_SHORT
            ).show()
            android.util.Log.d("MainActivity", "User declined default dialer role")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Check and request permissions
        if (!hasRequiredPermissions()) {
            requestPermissions()
            return
        }

        // Check default dialer role
        checkAndRequestDefaultDialerRole()

        val app = application as AccessibleCallerApp
        val repository = ContactRepository(this)

        setContent {
            MaterialTheme {
                // Force fixed font scaling - prevents system font size from affecting our layout
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        density = LocalDensity.current.density,
                        fontScale = 1f  // Disable system font scaling
                    )
                ) {
                    val viewModel: ContactViewModel = viewModel(
                        factory = object : ViewModelProvider.Factory {
                            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                @Suppress("UNCHECKED_CAST")
                                return ContactViewModel(repository, app.ttsManager) as T
                            }
                        }
                    )

                    ContactCallerScreen(
                        viewModel = viewModel,
                        onCall = { phoneNumber -> makeCall(phoneNumber) }
                    )
                }
            }
        }
    }

    private fun hasRequiredPermissions(): Boolean {
        val permissions = arrayOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE
        )
        return permissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestPermissions() {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_PHONE_STATE
            )
        )
    }

    private fun checkAndRequestDefaultDialerRole() {
        val isDefaultDialer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val telecomManager = getSystemService(TelecomManager::class.java)
            packageName == telecomManager?.defaultDialerPackage
        } else {
            false
        }

        android.util.Log.d("MainActivity", "Is default dialer: $isDefaultDialer")

        if (!isDefaultDialer) {
            android.util.Log.d("MainActivity", "Requesting default dialer role")

            try {
                // Use RoleManager on Android Q+ (API 29+), TelecomManager on older versions
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val roleManager = getSystemService(RoleManager::class.java)
                    if (roleManager?.isRoleAvailable(RoleManager.ROLE_DIALER) == true) {
                        val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
                        dialerRoleRequestLauncher.launch(intent)
                        android.util.Log.d(
                            "MainActivity",
                            "Launched RoleManager intent for DIALER role"
                        )
                    } else {
                        android.util.Log.w("MainActivity", "ROLE_DIALER not available")
                        Toast.makeText(
                            this,
                            "Cannot set as default dialer on this device",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    // Use deprecated API for Android M-P (API 23-28)
                    val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                        putExtra(
                            TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME,
                            packageName
                        )
                    }
                    dialerRoleRequestLauncher.launch(intent)
                    android.util.Log.d("MainActivity", "Launched TelecomManager intent")
                }
            } catch (e: Exception) {
                android.util.Log.e("MainActivity", "Failed to request dialer role", e)
                Toast.makeText(
                    this,
                    "Please set Easy Caller as default phone app in Settings",
                    Toast.LENGTH_LONG
                ).show()
            }
        } else {
            android.util.Log.d("MainActivity", "App is already default dialer")
        }
    }

    private fun makeCall(phoneNumber: String) {
        val intent = Intent(Intent.ACTION_CALL).apply {
            setData("tel:$phoneNumber".toUri())
        }
        startActivity(intent)
    }
}

// ============================================================================
// Main Composable Screen
// ============================================================================

@Composable
fun ContactCallerScreen(
    viewModel: ContactViewModel,
    onCall: (String) -> Unit
) {
    val contacts by viewModel.contacts.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadContacts()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .padding(
                top = WindowInsets.systemBars
                    .asPaddingValues()
                    .calculateTopPadding(),
                bottom = WindowInsets.systemBars
                    .asPaddingValues()
                    .calculateBottomPadding()
            )
    ) {
        // Content area
        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            when {
                isLoading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = Color.White
                    )
                }

                contacts.isEmpty() -> {
                    Text(
                        text = "No contacts found",
                        modifier = Modifier.align(Alignment.Center),
                        fontSize = 32.sp,
                        color = Color.White
                    )
                }

                else -> {
                    ContactPager(
                        contacts = contacts,
                        viewModel = viewModel,
                        onContactChange = { contact ->
                            viewModel.speakContactName(contact.name)
                            viewModel.updateCurrentLetterFromContact(contact.name)
                        },
                        onCall = onCall
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContactPager(
    contacts: List<Contact>,
    viewModel: ContactViewModel,
    onContactChange: (Contact) -> Unit,
    onCall: (String) -> Unit
) {
    // Infinite cycling pager using Int.MAX_VALUE approach
    val actualPageCount = contacts.size
    val maxPages = Int.MAX_VALUE
    val midPoint = maxPages / 2

    // Calculate initial page at the middle, aligned to start of a cycle
    val initialPage = if (actualPageCount > 0) {
        midPoint - (midPoint % actualPageCount)
    } else {
        0
    }

    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { maxPages }
    )
    val currentLetterSection by viewModel.currentLetterSection.collectAsState()
    val alphabetSections by viewModel.alphabetSections.collectAsState()
    var expandedContactIndex by remember { mutableStateOf<Int?>(null) }

    // Calculate previous and next letters for display
    val currentIndex = alphabetSections.indexOf(currentLetterSection)
    val previousLetter = if (alphabetSections.isNotEmpty()) {
        val prevIndex = if (currentIndex <= 0) alphabetSections.size - 1 else currentIndex - 1
        alphabetSections[prevIndex]
    } else ""

    val nextLetter = if (alphabetSections.isNotEmpty()) {
        val nextIndex = (currentIndex + 1) % alphabetSections.size
        alphabetSections[nextIndex]
    } else ""

    // Trigger TTS when page changes (use modulo to get actual contact)
    LaunchedEffect(pagerState.currentPage) {
        if (actualPageCount > 0) {
            val actualIndex = pagerState.currentPage % actualPageCount
            onContactChange(contacts[actualIndex])
        }
    }

    // Handle letter section changes - scroll to first contact in that section
    LaunchedEffect(currentLetterSection) {
        if (actualPageCount > 0 && currentLetterSection.isNotEmpty()) {
            val firstContactIndex = contacts.indexOfFirst { contact ->
                val firstChar = contact.name.firstOrNull() ?: return@indexOfFirst false
                val normalized = java.text.Normalizer.normalize(
                    firstChar.toString(),
                    java.text.Normalizer.Form.NFD
                )
                    .replace("\\p{Mn}+".toRegex(), "")
                    .uppercase()
                    .firstOrNull()?.toString()

                normalized == currentLetterSection ||
                        (currentLetterSection == "#" && !firstChar.isLetter())
            }
            if (firstContactIndex >= 0) {
                // Find the closest virtual page that maps to this contact
                val currentVirtualPage = pagerState.currentPage
                val currentCycle = currentVirtualPage / actualPageCount
                val targetVirtualPage = (currentCycle * actualPageCount) + firstContactIndex
                pagerState.scrollToPage(targetVirtualPage)
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        // Main contact list view
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Call button at top
            Button(
                onClick = {
                    if (actualPageCount > 0) {
                        val actualIndex = pagerState.currentPage % actualPageCount
                        onCall(contacts[actualIndex].phoneNumber)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(90.dp)
                    .padding(top = 8.dp, bottom = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF4CAF50)
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Phone,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "LIGAR",
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Pager for contacts
            VerticalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                pageSpacing = 16.dp,
                userScrollEnabled = expandedContactIndex == null // Disable scroll when expanded
            ) { page ->
                val actualIndex = if (actualPageCount > 0) page % actualPageCount else 0
                ContactCard(
                    contact = contacts[actualIndex],
                    onClick = { expandedContactIndex = actualIndex }
                )
            }

            // Letter navigation buttons at bottom
            Row(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .padding(bottom = 16.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Previous letter button
                Button(
                    onClick = { viewModel.navigateToPreviousLetterSection() },
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2C2C2C)
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = previousLetter,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Next letter button
                Button(
                    onClick = { viewModel.navigateToNextLetterSection() },
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2C2C2C)
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = nextLetter,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Expanded contact modal
        expandedContactIndex?.let { index ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF121212).copy(alpha = 0.95f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Back button at top
                    Button(
                        onClick = { expandedContactIndex = null },
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(100.dp)
                            .padding(top = 32.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF2C2C2C)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = "← Voltar",
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Contact information in center
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = contacts[index].name,
                            fontSize = 52.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            lineHeight = 60.sp
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = contacts[index].phoneNumber,
                            fontSize = 36.sp,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }

                    // Call button at bottom
                    Button(
                        onClick = {
                            onCall(contacts[index].phoneNumber)
                            expandedContactIndex = null
                        },
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(120.dp)
                            .padding(bottom = 32.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF4CAF50)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Phone,
                            contentDescription = null,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "LIGAR",
                            fontSize = 48.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

    }
}

@Composable
fun ContactCard(contact: Contact, onClick: () -> Unit = {}) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .fillMaxHeight(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF2C2C2C)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Name - 70% visual weight
            Text(
                text = contact.name,
                fontSize = 56.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                lineHeight = 64.sp,
                modifier = Modifier.weight(0.7f, fill = false)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Phone number - 30% visual weight
            Text(
                text = contact.phoneNumber,
                fontSize = 32.sp,
                color = Color(0xFFBBBBBB),
                textAlign = TextAlign.Center,
                lineHeight = 40.sp,
                modifier = Modifier.weight(0.3f, fill = false)
            )
        }
    }
}