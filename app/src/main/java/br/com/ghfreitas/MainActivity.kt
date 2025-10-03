package br.com.ghfreitas

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.net.toUri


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
            Toast.makeText(this, "Easy Caller is now your default phone app - caller ID will work!", Toast.LENGTH_LONG).show()
            android.util.Log.d("MainActivity", "App is now default dialer")
        } else {
            Toast.makeText(this, "Please set Easy Caller as default phone app for caller ID", Toast.LENGTH_SHORT).show()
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
                        android.util.Log.d("MainActivity", "Launched RoleManager intent for DIALER role")
                    } else {
                        android.util.Log.w("MainActivity", "ROLE_DIALER not available")
                        Toast.makeText(this, "Cannot set as default dialer on this device", Toast.LENGTH_SHORT).show()
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    // Use deprecated API for Android M-P (API 23-28)
                    val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                        putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
                    }
                    dialerRoleRequestLauncher.launch(intent)
                    android.util.Log.d("MainActivity", "Launched TelecomManager intent")
                }
            } catch (e: Exception) {
                android.util.Log.e("MainActivity", "Failed to request dialer role", e)
                Toast.makeText(this, "Please set Easy Caller as default phone app in Settings", Toast.LENGTH_LONG).show()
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
    val searchQuery by viewModel.searchQuery.collectAsState()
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
        // Search bar at the top
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { viewModel.updateSearchQuery(it) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            placeholder = {
                Text(
                    text = "Buscar contato...",
                    fontSize = 24.sp,
                    color = Color(0xFF888888)
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search",
                    tint = Color.White,
                    modifier = Modifier.padding(8.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear",
                            tint = Color.White
                        )
                    }
                }
            },
            colors = TextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedContainerColor = Color(0xFF2C2C2C),
                unfocusedContainerColor = Color(0xFF2C2C2C),
                focusedIndicatorColor = Color(0xFF4CAF50),
                unfocusedIndicatorColor = Color(0xFF555555),
                cursorColor = Color.White
            ),
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 24.sp),
            shape = RoundedCornerShape(12.dp)
        )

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
                        text = if (searchQuery.isEmpty()) "No contacts found" else "No matching contacts",
                        modifier = Modifier.align(Alignment.Center),
                        fontSize = 32.sp,
                        color = Color.White
                    )
                }
                else -> {
                    ContactPager(
                        contacts = contacts,
                        onContactChange = { contact ->
                            viewModel.speakContactName(contact.name)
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
    onContactChange: (Contact) -> Unit,
    onCall: (String) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { contacts.size })

    // Trigger TTS when page changes
    LaunchedEffect(pagerState.currentPage) {
        onContactChange(contacts[pagerState.currentPage])
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Pager for contacts
        VerticalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { page ->
            ContactCard(contact = contacts[page])
        }

        // Call button
        Button(
            onClick = { onCall(contacts[pagerState.currentPage].phoneNumber) },
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .height(100.dp)
                .padding(bottom = 32.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF4CAF50)
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                text = "LIGAR",
                fontSize = 42.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ContactCard(contact: Contact) {
    Card(
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .fillMaxHeight(0.7f),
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
            Text(
                text = contact.name,
                fontSize = 52.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                lineHeight = 60.sp
            )

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = contact.phoneNumber,
                fontSize = 36.sp,
                color = Color(0xFFBBBBBB),
                textAlign = TextAlign.Center
            )
        }
    }
}