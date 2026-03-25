package com.example.smartlecture

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.FirebaseAuthException

enum class UserRole { ADMIN, FACULTY, TIMETABLE }

// Define the DYP Navy Blue color for consistency
val DYPBlue = Color(0xFF0D3471)

class LoginActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = DYPBlue,
                    secondary = DYPBlue,
                    onPrimary = Color.White
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var selectedRole by rememberSaveable { mutableStateOf<UserRole?>(null) }
                    var user by remember { mutableStateOf(FirebaseAuth.getInstance().currentUser) }

                    Column {
                        DYPHeader()

                        AnimatedContent(
                            targetState = selectedRole,
                            modifier = Modifier.weight(1f),
                            transitionSpec = {
                                if (targetState != null) {
                                    slideInHorizontally { it } + fadeIn() togetherWith
                                            slideOutHorizontally { -it } + fadeOut()
                                } else {
                                    slideInHorizontally { -it } + fadeIn() togetherWith
                                            slideOutHorizontally { it } + fadeOut()
                                }
                            },
                            label = "screen_transition"
                        ) { targetRole ->
                            when {
                                targetRole == null -> {
                                    RoleSelectionScreen(onRoleSelected = { selectedRole = it })
                                }
                                targetRole == UserRole.TIMETABLE -> {
                                    LaunchedEffect(Unit) { startMainActivity(UserRole.TIMETABLE) }
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator()
                                    }
                                }
                                else -> {
                                    AuthScreen(
                                        role = targetRole,
                                        onLoginSuccess = { 
                                            user = it
                                            startMainActivity(targetRole)
                                        },
                                        onBack = { selectedRole = null }
                                    )
                                }
                            }
                        }
                        
                        // Footer added here
                        DYPFooter()
                    }
                }
            }
        }
    }

    private fun startMainActivity(role: UserRole) {
        val intent = Intent(this, MainActivity::class.java)
        intent.putExtra("USER_ROLE", role.name)
        startActivity(intent)
        finish()
    }
}

@Composable
fun RoleSelectionScreen(onRoleSelected: (UserRole) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Smart Lecture System",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = DYPBlue
        )
        Text(
            text = "Select your role to continue",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp)
        )
        
        Spacer(modifier = Modifier.height(40.dp)) // Reduced initial gap
        
        val roleOptions = listOf(
            Triple("Admin", "System management", UserRole.ADMIN),
            Triple("Faculty", "Lecture & Photo Uploads", UserRole.FACULTY),
            Triple("Timetable", "View daily schedule", UserRole.TIMETABLE)
        )

        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) { // Reduced spacing between roles
            roleOptions.forEachIndexed { index, option ->
                var visible by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(100L * index)
                    visible = true
                }

                AnimatedVisibility(
                    visible = visible,
                    enter = slideInVertically(initialOffsetY = { 50 }) + fadeIn()
                ) {
                    RoleCard(option.first, option.second, option.third, onRoleSelected)
                }
            }
        }
    }
}

@Composable
fun RoleCard(title: String, subtitle: String, role: UserRole, onClick: (UserRole) -> Unit) {
    ElevatedCard(
        onClick = { onClick(role) },
        modifier = Modifier.fillMaxWidth().height(90.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = DYPBlue)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun AuthScreen(role: UserRole, onLoginSuccess: (FirebaseUser) -> Unit, onBack: () -> Unit) {
    var isLogin by remember { mutableStateOf(true) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "$role Authentication", 
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(bottom = 24.dp),
            color = DYPBlue
        )

        OutlinedTextField(
            value = username, 
            onValueChange = { username = it }, 
            label = { Text("Username") }, 
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = DYPBlue,
                focusedLabelColor = DYPBlue
            )
        )
        Spacer(modifier = Modifier.height(10.dp))
        
        OutlinedTextField(
            value = password, 
            onValueChange = { password = it }, 
            label = { Text("Password") }, 
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = DYPBlue,
                focusedLabelColor = DYPBlue
            )
        )

        Spacer(modifier = Modifier.height(24.dp))

        AnimatedContent(targetState = isLoading, label = "loading_toggle") { loading ->
            if (loading) {
                CircularProgressIndicator(color = DYPBlue)
            } else {
                Button(
                    onClick = {
                        val cleanUsername = username.trim().lowercase()
                        if (cleanUsername.isBlank() || password.isBlank()) {
                            Toast.makeText(context, "Please fill all fields", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        
                        if (role == UserRole.ADMIN && cleanUsername != "admin") {
                            Toast.makeText(context, "Unauthorized: Only 'admin' can login as Admin", Toast.LENGTH_LONG).show()
                            return@Button
                        }
                        
                        val auth = FirebaseAuth.getInstance()
                        isLoading = true
                        
                        val email = if (cleanUsername.contains("@")) cleanUsername else "$cleanUsername@smartlecture.com"
                        
                        if (isLogin) {
                            auth.signInWithEmailAndPassword(email, password.trim())
                                .addOnCompleteListener { task ->
                                    isLoading = false
                                    if (task.isSuccessful) {
                                        onLoginSuccess(auth.currentUser!!)
                                    } else {
                                        val userMsg = when((task.exception as? FirebaseAuthException)?.errorCode) {
                                            "ERROR_USER_NOT_FOUND" -> "User not found. Please Register first."
                                            "ERROR_WRONG_PASSWORD" -> "Incorrect password."
                                            "ERROR_NETWORK_REQUEST_FAILED" -> "Network error. Check internet connection."
                                            else -> task.exception?.message ?: "Login failed"
                                        }
                                        Toast.makeText(context, userMsg, Toast.LENGTH_LONG).show()
                                    }
                                }
                        } else {
                            if (role == UserRole.ADMIN) {
                                isLoading = false
                                Toast.makeText(context, "Admin registration is disabled", Toast.LENGTH_SHORT).show()
                            } else {
                                auth.createUserWithEmailAndPassword(email, password.trim())
                                    .addOnCompleteListener { task ->
                                        isLoading = false
                                        if (task.isSuccessful) {
                                            onLoginSuccess(auth.currentUser!!)
                                        } else {
                                            val errorCode = (task.exception as? FirebaseAuthException)?.errorCode ?: "Unknown"
                                            Toast.makeText(context, "Registration failed: $errorCode", Toast.LENGTH_LONG).show()
                                        }
                                    }
                            }
                        }
                    }, 
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = DYPBlue)
                ) {
                    Text(if (isLogin) "Sign In" else "Create Account")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        
        if (role != UserRole.ADMIN) {
            TextButton(onClick = { isLogin = !isLogin }, colors = ButtonDefaults.textButtonColors(contentColor = DYPBlue)) {
                Text(if (isLogin) "Need an account? Register" else "Back to Login")
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        TextButton(onClick = onBack, colors = ButtonDefaults.textButtonColors(contentColor = DYPBlue)) {
            Text("Back to Role Selection")
        }
    }
}
