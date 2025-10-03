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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.foundation.clickable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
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
                                return ContactViewModel(repository, app.favoritesRepository, app.ttsManager) as T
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

    // Load contacts only once, using a key to ensure it only runs on first composition
    LaunchedEffect(key1 = viewModel) {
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
                        onContactChange = { contactWithFavorite ->
                            viewModel.speakContactName(contactWithFavorite.contact.name, contactWithFavorite.isFavorite)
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
    contacts: List<ContactWithFavorite>,
    viewModel: ContactViewModel,
    onContactChange: (ContactWithFavorite) -> Unit,
    onCall: (String) -> Unit
) {
    // Infinite cycling pager using Int.MAX_VALUE approach
    val actualPageCount = contacts.size
    val maxPages = Int.MAX_VALUE
    val midPoint = maxPages / 2

    android.util.Log.d("ContactPager", "Pager setup: actualPageCount=$actualPageCount, contacts.size=${contacts.size}")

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
    val coroutineScope = rememberCoroutineScope()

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
            android.util.Log.d("ContactPager", "Page changed: virtualPage=${pagerState.currentPage}, actualIndex=$actualIndex, actualPageCount=$actualPageCount")
            val contact = contacts[actualIndex]
            onContactChange(contact)
            viewModel.updateCurrentLetterFromContact(actualIndex)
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
                        onCall(contacts[actualIndex].contact.phoneNumber)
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
                val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
                ContactCard(
                    contactWithFavorite = contacts[actualIndex],
                    onClick = { expandedContactIndex = actualIndex },
                    onToggleFavorite = { contactId ->
                        coroutineScope.launch {
                            viewModel.toggleFavorite(contactId)
                        }
                    }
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
                    onClick = {
                        viewModel.navigateToPreviousLetterSection { targetIndex ->
                            // Navigate to the target index in the pager
                            coroutineScope.launch {
                                if (actualPageCount > 0) {
                                    val currentVirtualPage = pagerState.currentPage
                                    val currentCycle = currentVirtualPage / actualPageCount
                                    val targetVirtualPage = (currentCycle * actualPageCount) + targetIndex
                                    pagerState.scrollToPage(targetVirtualPage)
                                }
                            }
                        }
                    },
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
                    onClick = {
                        viewModel.navigateToNextLetterSection { targetIndex ->
                            // Navigate to the target index in the pager
                            coroutineScope.launch {
                                if (actualPageCount > 0) {
                                    val currentVirtualPage = pagerState.currentPage
                                    val currentCycle = currentVirtualPage / actualPageCount
                                    val targetVirtualPage = (currentCycle * actualPageCount) + targetIndex
                                    pagerState.scrollToPage(targetVirtualPage)
                                }
                            }
                        }
                    },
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
                            text = contacts[index].contact.name,
                            fontSize = 52.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            lineHeight = 60.sp
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = contacts[index].contact.phoneNumber,
                            fontSize = 36.sp,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }

                    // Call button at bottom
                    Button(
                        onClick = {
                            onCall(contacts[index].contact.phoneNumber)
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
fun ContactCard(
    contactWithFavorite: ContactWithFavorite,
    onClick: () -> Unit = {},
    onToggleFavorite: (String) -> Unit = {}
) {
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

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
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Name - 70% visual weight
                Text(
                    text = contactWithFavorite.contact.name,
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
                    text = contactWithFavorite.contact.phoneNumber,
                    fontSize = 32.sp,
                    color = Color(0xFFBBBBBB),
                    textAlign = TextAlign.Center,
                    lineHeight = 40.sp,
                    modifier = Modifier.weight(0.3f, fill = false)
                )
            }

            // Star icon overlay at top right
            Icon(
                imageVector = if (contactWithFavorite.isFavorite) Icons.Filled.Star else Icons.Outlined.Star,
                contentDescription = if (contactWithFavorite.isFavorite) "Remove from favorites" else "Add to favorites",
                tint = if (contactWithFavorite.isFavorite) Color(0xFFFFD700) else Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(48.dp)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) {
                        coroutineScope.launch {
                            onToggleFavorite(contactWithFavorite.contact.id)
                        }
                    }
            )
        }
    }
}