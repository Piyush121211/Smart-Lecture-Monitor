package com.example.smartlecture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.*

enum class UserRole { ADMIN, FACULTY, TIMETABLE }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            FirebaseApp.initializeApp(this)
        } catch (e: Exception) {
            Log.e("FirebaseInit", "Error: ${e.message}")
        }
        
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SmartLectureApp()
                }
            }
        }
    }
}

private const val FIREBASE_DATABASE_URL = "https://smartlecturesystem-5b4d4-default-rtdb.asia-southeast1.firebasedatabase.app"
private const val CLOUDINARY_UPLOAD_PRESET = "smart_lecture_upload"
private const val CLOUDINARY_URL = "https://api.cloudinary.com/v1_1/doc1hkbs2/image/upload"

@Composable
fun SmartLectureApp() {
    var selectedRole by rememberSaveable { mutableStateOf<UserRole?>(null) }
    var user by remember { mutableStateOf(FirebaseAuth.getInstance().currentUser) }

    when {
        selectedRole == null -> {
            RoleSelectionScreen(onRoleSelected = { selectedRole = it })
        }
        selectedRole == UserRole.TIMETABLE -> {
            TimetableScreen(onBack = { selectedRole = null })
        }
        user == null -> {
            AuthScreen(role = selectedRole!!, onLoginSuccess = { user = it }, onBack = { selectedRole = null })
        }
        else -> {
            DashboardScreen(role = selectedRole!!, user = user!!, onLogout = { 
                FirebaseAuth.getInstance().signOut()
                user = null
                selectedRole = null 
            })
        }
    }
}

@Composable
fun RoleSelectionScreen(onRoleSelected: (UserRole) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Smart Lecture System", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("Select your access level", style = MaterialTheme.typography.bodyLarge)
        
        Spacer(modifier = Modifier.height(48.dp))
        
        RoleCard("Admin", "System management", UserRole.ADMIN, onRoleSelected)
        Spacer(modifier = Modifier.height(16.dp))
        RoleCard("Faculty", "Lecture & Photo Uploads", UserRole.FACULTY, onRoleSelected)
        Spacer(modifier = Modifier.height(16.dp))
        RoleCard("Timetable", "View daily schedule", UserRole.TIMETABLE, onRoleSelected)
    }
}

@Composable
fun RoleCard(title: String, subtitle: String, role: UserRole, onClick: (UserRole) -> Unit) {
    ElevatedCard(
        onClick = { onClick(role) },
        modifier = Modifier.fillMaxWidth().height(100.dp)
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(onBack: () -> Unit) {
    var lectures by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    val today = SimpleDateFormat("EEEE", Locale.US).format(Date()).lowercase()

    LaunchedEffect(Unit) {
        val database = FirebaseDatabase.getInstance(FIREBASE_DATABASE_URL).reference
        database.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<Map<String, String>>()
                val dayNode = findNodeRecursive(snapshot, today)
                dayNode?.children?.forEach { lecture ->
                    val data = mutableMapOf<String, String>()
                    data["subject"] = lecture.child("subject").value?.toString() ?: "N/A"
                    data["faculty"] = lecture.child("faculty").value?.toString() ?: "N/A"
                    data["start"] = lecture.child("start").value?.toString() ?: "00:00"
                    list.add(data)
                }
                lectures = list
                isLoading = false
            }
            override fun onCancelled(error: DatabaseError) { isLoading = false }
        })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Timetable - ${today.replaceFirstChar { it.uppercase() }}") },
                navigationIcon = {
                    IconButton(onClick = onBack) { 
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") 
                    }
                }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (isLoading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else if (lectures.isEmpty()) {
                Text("No lectures scheduled for today.", Modifier.align(Alignment.Center))
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
                    items(lectures) { lecture ->
                        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Column(Modifier.padding(16.dp)) {
                                Text(lecture["subject"] ?: "", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Faculty: ${lecture["faculty"]}")
                                Text("Time: ${lecture["start"]}", color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

fun findNodeRecursive(snapshot: DataSnapshot, targetKey: String): DataSnapshot? {
    if (snapshot.key?.lowercase() == targetKey) return snapshot
    for (child in snapshot.children) {
        val found = findNodeRecursive(child, targetKey)
        if (found != null) return found
    }
    return null
}

@Composable
fun AuthScreen(role: UserRole, onLoginSuccess: (FirebaseUser) -> Unit, onBack: () -> Unit) {
    var isLogin by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("$role Authentication", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = email, 
            onValueChange = { email = it }, 
            label = { Text("Email") }, 
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        
        OutlinedTextField(
            value = password, 
            onValueChange = { password = it }, 
            label = { Text("Password") }, 
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                val image = if (passwordVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                val description = if (passwordVisible) "Hide password" else "Show password"
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(imageVector = image, contentDescription = description)
                }
            }
        )

        Spacer(modifier = Modifier.height(24.dp))

        if (isLoading) {
            CircularProgressIndicator()
        } else {
            Button(onClick = {
                if (email.isBlank() || password.isBlank()) {
                    Toast.makeText(context, "Fill all fields", Toast.LENGTH_SHORT).show()
                    return@Button
                }
                val auth = FirebaseAuth.getInstance()
                isLoading = true
                if (isLogin) {
                    auth.signInWithEmailAndPassword(email.trim(), password.trim()).addOnCompleteListener { task ->
                        isLoading = false
                        if (task.isSuccessful) onLoginSuccess(auth.currentUser!!)
                        else Toast.makeText(context, "Error: ${task.exception?.message}", Toast.LENGTH_LONG).show()
                    }
                } else {
                    auth.createUserWithEmailAndPassword(email.trim(), password.trim()).addOnCompleteListener { task ->
                        isLoading = false
                        if (task.isSuccessful) onLoginSuccess(auth.currentUser!!)
                        else Toast.makeText(context, "Error: ${task.exception?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) {
                Text(if (isLogin) "Sign In" else "Create Account")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        TextButton(onClick = { isLogin = !isLogin }) {
            Text(if (isLogin) "Need an account? Register" else "Back to Login")
        }
        TextButton(onClick = onBack) {
            Text("Back to Role Selection", color = MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
fun DashboardScreen(role: UserRole, user: FirebaseUser, onLogout: () -> Unit) {
    val context = LocalContext.current
    val database = FirebaseDatabase.getInstance(FIREBASE_DATABASE_URL).reference.child("lectures")
    val scope = rememberCoroutineScope()
    val fusedLocationClient: FusedLocationProviderClient = remember { LocationServices.getFusedLocationProviderClient(context) }

    var facultyName by remember { mutableStateOf(if(role == UserRole.FACULTY) user.email?.substringBefore("@") ?: "" else "") }
    var subject by remember { mutableStateOf("") }
    var topicsCovered by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("") }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var isUploading by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var lectures by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> imageUri = uri }
    
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) galleryLauncher.launch("image/*")
        else Toast.makeText(context, "Location permission needed for geo-tagging", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(Unit) {
        database.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<Pair<String, String>>()
                snapshot.children.forEach { child ->
                    val f = child.child("faculty").getValue(String::class.java) ?: ""
                    val s = child.child("subject").getValue(String::class.java) ?: ""
                    val t = child.child("topic").getValue(String::class.java) ?: ""
                    val tm = child.child("time").getValue(String::class.java) ?: ""
                    list.add(Pair(child.key ?: "", "Faculty: $f\nSubject: $s\nTopic: $t\nTime: $tm"))
                }
                lectures = list
            }
            override fun onCancelled(error: com.google.firebase.database.DatabaseError) {}
        })
    }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if(role == UserRole.FACULTY) "Faculty Session Upload" else "Admin Dashboard", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = onLogout) { Text("Logout") }
        }

        Spacer(modifier = Modifier.height(20.dp))

        if (role == UserRole.FACULTY) {
            Text("Logged in as: ${user.email}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Subject always needed
        OutlinedTextField(subject, { subject = it }, label = { Text("Subject Name") }, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))

        // Topic/Topics Covered
        OutlinedTextField(
            value = topicsCovered, 
            onValueChange = { topicsCovered = it }, 
            label = { Text(if(role == UserRole.FACULTY) "Topics Covered in this Session" else "Session Topic") }, 
            modifier = Modifier.fillMaxWidth().height(120.dp),
            maxLines = 5
        )
        Spacer(modifier = Modifier.height(8.dp))

        if (role == UserRole.ADMIN) {
            OutlinedTextField(facultyName, { facultyName = it }, label = { Text("Faculty Name") }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(time, { time = it }, label = { Text("Time (HH:mm)") }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(12.dp))
        }

        Button(onClick = { 
            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }, modifier = Modifier.fillMaxWidth()) {
            Text(if (imageUri == null) "Select Session Photo (Geo-Tagged)" else "Photo Selected ✅")
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (isUploading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text("Uploading Session Data...", style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterHorizontally))
        } else {
            Button(onClick = {
                val currentUri = imageUri
                if (subject.isBlank() || topicsCovered.isBlank() || currentUri == null) {
                    Toast.makeText(context, "Please fill subject, topics and select a photo", Toast.LENGTH_SHORT).show()
                    return@Button
                }
                isUploading = true
                scope.launch {
                    try {
                        val location: Location? = if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                            fusedLocationClient.lastLocation.await()
                        } else null
                        
                        val lat = location?.latitude ?: 0.0
                        val lon = location?.longitude ?: 0.0

                        withContext(Dispatchers.IO) {
                            val inputStream: InputStream? = context.contentResolver.openInputStream(currentUri)
                            val tempFile = File.createTempFile("faculty_session", ".jpg", context.cacheDir)
                            inputStream?.use { input -> tempFile.outputStream().use { output -> input.copyTo(output) } }

                            val client = OkHttpClient()
                            val requestBody = MultipartBody.Builder()
                                .setType(MultipartBody.FORM)
                                .addFormDataPart("file", tempFile.name, tempFile.asRequestBody("image/*".toMediaTypeOrNull()))
                                .addFormDataPart("upload_preset", CLOUDINARY_UPLOAD_PRESET)
                                .build()
                            val request = Request.Builder().url(CLOUDINARY_URL).post(requestBody).build()

                            val resp = client.newCall(request).execute()
                            val jsonString = resp.body?.string() ?: "{}"
                            val json = JSONObject(jsonString)

                            if (json.has("secure_url")) {
                                val entry = mapOf(
                                    "faculty" to facultyName,
                                    "subject" to subject,
                                    "topic" to topicsCovered,
                                    "time" to if(role == UserRole.FACULTY) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) else time,
                                    "photoUrl" to json.getString("secure_url"),
                                    "lat" to lat,
                                    "lon" to lon,
                                    "uploadedAt" to Date().toString(),
                                    "role" to role.name
                                )
                                database.push().setValue(entry)
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, "Session Saved Successfully!", Toast.LENGTH_SHORT).show()
                                    subject = ""; topicsCovered = ""; time = ""; imageUri = null
                                    isUploading = false
                                }
                            }
                        }
                    } catch (e: Exception) {
                        isUploading = false
                        withContext(Dispatchers.Main) { Toast.makeText(context, "Upload Error: ${e.message}", Toast.LENGTH_LONG).show() }
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { 
                Text(if(role == UserRole.FACULTY) "Submit Session Report" else "Save Geo-Tagged Lecture") 
            }
        }

        if (role == UserRole.ADMIN) {
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(searchText, { searchText = it }, label = { Text("Search Global Lectures") }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(lectures.filter { (it.first + it.second).contains(searchText, ignoreCase = true) }) { lecture ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text(lecture.second)
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = { database.child(lecture.first).removeValue() }) { Text("Delete") }
                        }
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(24.dp))
            Text("Your Recent Uploads", style = MaterialTheme.typography.titleMedium)
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(lectures.filter { it.second.contains(facultyName, ignoreCase = true) }) { lecture ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text(lecture.second)
                        }
                    }
                }
            }
        }
    }
}
