package br.com.ghfreitas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp


class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val initialCallState = intent.getStringExtra(EXTRA_CALL_STATE) ?: STATE_ACTIVE
        val contactName = intent.getStringExtra(EXTRA_CONTACT_NAME) ?: "Unknown"
        val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER) ?: ""

        setContent {
            var currentCallState by remember { mutableStateOf(initialCallState) }

            // Observe call state changes from service
            DisposableEffect(Unit) {
                val callback = object : SimpleInCallService.CallStateCallback {
                    override fun onCallStateChanged(isActive: Boolean) {
                        currentCallState = if (isActive) STATE_ACTIVE else STATE_RINGING
                    }

                    override fun onCallEnded() {
                        finish()
                    }
                }
                SimpleInCallService.setCallStateCallback(callback)

                onDispose {
                    SimpleInCallService.setCallStateCallback(null)
                }
            }

            fun answerCall() {
                SimpleInCallService.answerCall()
            }

            fun declineCall() {
                SimpleInCallService.declineCall()
                finish()
            }

            fun endCall() {
                SimpleInCallService.endCall()
                finish()
            }

            InCallScreen(
                callState = currentCallState,
                contactName = contactName,
                phoneNumber = phoneNumber,
                onAnswer = ::answerCall,
                onDecline = ::declineCall,
                onEndCall = ::endCall
            )
        }
    }

    companion object {
        const val EXTRA_CALL_STATE = "call_state"
        const val EXTRA_CONTACT_NAME = "contact_name"
        const val EXTRA_PHONE_NUMBER = "phone_number"
        const val STATE_RINGING = "ringing"
        const val STATE_ACTIVE = "active"
    }
}

@Composable
fun InCallScreen(
    callState: String,
    contactName: String,
    phoneNumber: String,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onEndCall: () -> Unit
) {
    // Fixed font scaling for consistent sizing
    CompositionLocalProvider(
        LocalDensity provides Density(
            density = LocalDensity.current.density,
            fontScale = 1f
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF1B1B1B))
                .padding(
                    top = WindowInsets.systemBars
                        .asPaddingValues()
                        .calculateTopPadding(),
                    bottom = WindowInsets.systemBars
                        .asPaddingValues()
                        .calculateBottomPadding()
                ),
            contentAlignment = Alignment.Center
        ) {
            if (callState == InCallActivity.STATE_RINGING) {
                IncomingCallUI(
                    contactName = contactName,
                    phoneNumber = phoneNumber,
                    onAnswer = onAnswer,
                    onDecline = onDecline
                )
            } else {
                ActiveCallUI(
                    contactName = contactName,
                    phoneNumber = phoneNumber,
                    onEndCall = onEndCall
                )
            }
        }
    }
}

@Composable
fun IncomingCallUI(
    contactName: String,
    phoneNumber: String,
    onAnswer: () -> Unit,
    onDecline: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top section - Contact info (60% of screen)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.6f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Chamada de",
                fontSize = 28.sp,
                color = Color.White.copy(alpha = 0.7f),
                fontWeight = FontWeight.Normal
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = contactName,
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            if (phoneNumber.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = phoneNumber,
                    fontSize = 36.sp,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
        }

        // Bottom section - Action buttons (40% of screen)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.4f)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Answer button (green, larger)
            Button(
                onClick = onAnswer,
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(120.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF4CAF50)
                )
            ) {
                Text(
                    text = "ATENDER",
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Decline button (red, smaller)
            Button(
                onClick = onDecline,
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(90.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFD32F2F)
                )
            ) {
                Text(
                    text = "RECUSAR",
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun ActiveCallUI(
    contactName: String,
    phoneNumber: String,
    onEndCall: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top section - Contact info
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.6f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Em chamada com",
                fontSize = 28.sp,
                color = Color.White.copy(alpha = 0.7f),
                fontWeight = FontWeight.Normal
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = contactName,
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            if (phoneNumber.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = phoneNumber,
                    fontSize = 36.sp,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
        }

        // Bottom section - End call button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.4f)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Button(
                onClick = onEndCall,
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(120.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFD32F2F)
                )
            ) {
                Text(
                    text = "ENCERRAR",
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

