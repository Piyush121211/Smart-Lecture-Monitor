package com.example.smartlecture

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.app.ActivityCompat
import coil.compose.AsyncImage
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val roleStr = intent.getStringExtra("USER_ROLE") ?: "TIMETABLE"
        val role = UserRole.valueOf(roleStr)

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
                    val user = FirebaseAuth.getInstance().currentUser
                    val context = LocalContext.current
                    
                    Column {
                        DYPHeader() 
                        
                        Box(modifier = Modifier.weight(1f)) {
                            if (role == UserRole.TIMETABLE) {
                                TimetableScreen(onBack = { restartApp(context) })
                            } else if (user != null) {
                                DashboardScreen(role = role, user = user, onLogout = {
                                    FirebaseAuth.getInstance().signOut()
                                    restartApp(context)
                                })
                            } else {
                                Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Session expired. Please log in again.")
                                    Button(onClick = { restartApp(context) }) { Text("Go to Login") }
                                }
                            }
                        }
                        
                        DYPFooter()
                    }
                }
            }
        }
    }

    private fun restartApp(context: Context) {
        val intent = Intent(context, LoginActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        finish()
    }
}

private const val FIREBASE_DATABASE_URL = "https://smartlecturesystem-5b4d4-default-rtdb.asia-southeast1.firebasedatabase.app"
private const val CLOUDINARY_UPLOAD_PRESET = "smart_lecture_upload"
private const val CLOUDINARY_URL = "https://api.cloudinary.com/v1_1/doc1hkbs2/image/upload"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    var lectures by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    val today = SimpleDateFormat("EEEE", Locale.US).format(Date()).lowercase()
    val isHoliday = today == "saturday" || today == "sunday"

    LaunchedEffect(Unit) {
        if (!isHoliday) {
            val database = FirebaseDatabase.getInstance(FIREBASE_DATABASE_URL).reference
            // Pointing specifically to the 'lecture' node as requested
            database.child("lecture").addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val list = mutableListOf<Map<String, Any>>()
                    
                    // Look for today's node under 'lecture' or 'lecture/timetable'
                    val dayNode = if (snapshot.hasChild("timetable/$today")) {
                        snapshot.child("timetable/$today")
                    } else if (snapshot.hasChild(today)) {
                        snapshot.child(today)
                    } else {
                        // Fallback search in the lecture node
                        snapshot.children.find { it.key?.lowercase() == today }
                    }

                    dayNode?.children?.forEach { lecture ->
                        val data = mutableMapOf<String, Any>()
                        val type = lecture.child("type").value?.toString() ?: "lecture"
                        data["type"] = type
                        data["time"] = lecture.child("time").value?.toString() ?: "00:00"
                        
                        if (type == "Practical/Batch") {
                            val batches = mutableListOf<Map<String, String>>()
                            lecture.child("batches").children.forEach { batch ->
                                batches.add(mapOf(
                                    "batch" to (batch.child("batch").value?.toString() ?: ""),
                                    "subject" to (batch.child("subject").value?.toString() ?: ""),
                                    "faculty" to (batch.child("faculty").value?.toString() ?: ""),
                                    "location" to (batch.child("location").value?.toString() ?: "")
                                ))
                            }
                            data["batches"] = batches
                        } else {
                            data["subject"] = lecture.child("subject").value?.toString() ?: "N/A"
                            data["faculty"] = lecture.child("faculty").value?.toString() ?: "N/A"
                            data["location"] = lecture.child("location").value?.toString() ?: "N/A"
                        }
                        list.add(data)
                    }
                    lectures = list
                    isLoading = false
                }
                override fun onCancelled(error: DatabaseError) { isLoading = false }
            })
        } else {
            isLoading = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Today's Timetable (${today.replaceFirstChar { it.uppercase() }})", color = Color.White) },
                navigationIcon = {
                    IconButton(onClick = onBack) { 
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White) 
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DYPBlue)
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (isLoading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = DYPBlue)
            } else if (isHoliday) {
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.holiday_sticker),
                        contentDescription = "Holiday Sticker",
                        modifier = Modifier.size(280.dp),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "It's ${today.replaceFirstChar { it.uppercase() }}!",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = DYPBlue
                    )
                    Text(
                        text = "No lectures scheduled for today. Enjoy your holiday!",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            } else if (lectures.isEmpty()) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No lectures for today.", style = MaterialTheme.typography.bodyLarge)
                    Text("Ensure node 'lecture/$today' exists in Firebase", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
                    items(lectures) { lecture ->
                        var visible by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) { visible = true }
                        AnimatedVisibility(
                            visible = visible,
                            enter = fadeIn(animationSpec = tween(500)) + slideInHorizontally()
                        ) {
                            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Column(Modifier.padding(16.dp)) {
                                    Text("Time: ${lecture["time"]}", style = MaterialTheme.typography.labelMedium, color = DYPBlue)
                                    if (lecture["type"] == "Practical/Batch") {
                                        Text("Type: Practical/Batch", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                                        val batches = lecture["batches"] as? List<Map<String, String>> ?: emptyList()
                                        batches.forEach { batch ->
                                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                                            Text("${batch["batch"]}: ${batch["subject"]}", fontWeight = FontWeight.Bold, color = DYPBlue)
                                            Text("Faculty: ${batch["faculty"]}")
                                            Text("Lab: ${batch["location"]}", style = MaterialTheme.typography.bodySmall)
                                        }
                                    } else {
                                        Text(lecture["subject"]?.toString() ?: "", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DYPBlue)
                                        Text("Faculty: ${lecture["faculty"]}")
                                        Text("Location: ${lecture["location"]}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(role: UserRole, user: FirebaseUser, onLogout: () -> Unit) {
    BackHandler { onLogout() }
    val context = LocalContext.current
    val database = FirebaseDatabase.getInstance(FIREBASE_DATABASE_URL).reference
    val scope = rememberCoroutineScope()

    var facultyName by remember { mutableStateOf(if(role == UserRole.FACULTY) user.email?.substringBefore("@") ?: "" else "") }
    var subject by remember { mutableStateOf("Detecting...") }
    var timeSlot by remember { mutableStateOf("") }
    var topicsCovered by remember { mutableStateOf("") }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var isUploading by remember { mutableStateOf(false) }
    var lecturesData by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var showAddFacultyDialog by remember { mutableStateOf(false) }
    var showRemoveFacultyDialog by remember { mutableStateOf(false) }
    
    val today = SimpleDateFormat("EEEE", Locale.US).format(Date()).lowercase()

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> 
        imageUri = uri 
    }

    LaunchedEffect(Unit) {
        database.child("lectures").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<Map<String, Any>>()
                snapshot.children.forEach { child ->
                    val data = mutableMapOf<String, Any>()
                    data["id"] = child.key ?: ""
                    data["faculty"] = child.child("faculty").getValue(String::class.java) ?: ""
                    data["subject"] = child.child("subject").getValue(String::class.java) ?: ""
                    data["topic"] = child.child("topic").getValue(String::class.java) ?: ""
                    data["time"] = child.child("time").getValue(String::class.java) ?: ""
                    list.add(data)
                }
                lecturesData = list
            }
            override fun onCancelled(error: DatabaseError) {}
        })

        if (role == UserRole.FACULTY) {
            // Updated Dashboard detection to look into the 'lecture' node
            database.child("lecture").addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val dayNode = if (snapshot.hasChild("timetable/$today")) {
                        snapshot.child("timetable/$today")
                    } else if (snapshot.hasChild(today)) {
                        snapshot.child(today)
                    } else {
                        snapshot.children.find { it.key?.lowercase() == today }
                    }

                    val currentTime = Calendar.getInstance()
                    val nowMinutes = currentTime.get(Calendar.HOUR_OF_DAY) * 60 + currentTime.get(Calendar.MINUTE)
                    var foundMatch = false

                    dayNode?.children?.forEach { lecture ->
                        val fac = lecture.child("faculty").value?.toString() ?: ""
                        val slot = lecture.child("time").value?.toString() ?: ""
                        val type = lecture.child("type").value?.toString() ?: "lecture"

                        if (fac.uppercase().contains(facultyName.uppercase())) {
                            val isCurrent = try {
                                val times = slot.split("-")
                                val start = times[0].trim().split(":")
                                val end = times[1].trim().split(":")
                                val startM = start[0].toInt() * 60 + start[1].toInt()
                                val endM = end[0].toInt() * 60 + end[1].toInt()
                                nowMinutes in startM..endM
                            } catch (e: Exception) { false }

                            if (isCurrent) {
                                subject = lecture.child("subject").value?.toString() ?: ""
                                timeSlot = slot
                                foundMatch = true
                            }
                        }

                        if (!foundMatch && type == "Practical/Batch") {
                            lecture.child("batches").children.forEach { batch ->
                                val bFac = batch.child("faculty").value?.toString() ?: ""
                                if (bFac.uppercase().contains(facultyName.uppercase())) {
                                    val isCurrent = try {
                                        val times = slot.split("-")
                                        val start = times[0].trim().split(":")
                                        val end = times[1].trim().split(":")
                                        val startM = start[0].toInt() * 60 + start[1].toInt()
                                        val endM = end[0].toInt() * 60 + end[1].toInt()
                                        nowMinutes in startM..endM
                                    } catch (e: Exception) { false }

                                    if (isCurrent) {
                                        subject = batch.child("subject").value?.toString() ?: ""
                                        timeSlot = slot
                                        foundMatch = true
                                    }
                                }
                            }
                        }
                    }
                    if (!foundMatch) {
                        subject = "No Active Lecture Found"
                    }
                }
                override fun onCancelled(error: DatabaseError) {}
            })
        }
    }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if(role == UserRole.FACULTY) "Faculty Session Report" else "Admin Dashboard", style = MaterialTheme.typography.headlineSmall, color = DYPBlue, fontWeight = FontWeight.Bold)
            Button(onClick = onLogout, colors = ButtonDefaults.buttonColors(containerColor = DYPBlue)) { Text("Logout") }
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (role == UserRole.FACULTY) {
            Card(
                colors = CardDefaults.cardColors(containerColor = if(subject.startsWith("No")) MaterialTheme.colorScheme.errorContainer else Color(0xFFE3F2FD)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Auto-Detected Lecture", style = MaterialTheme.typography.labelLarge, color = DYPBlue)
                    Text("Subject: $subject", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if(subject.startsWith("No")) Color.Red else DYPBlue)
                    if (timeSlot.isNotEmpty()) {
                        Text("Timeslot: $timeSlot", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = topicsCovered, 
                onValueChange = { topicsCovered = it }, 
                label = { Text("Topics Covered in this Session") }, 
                modifier = Modifier.fillMaxWidth().height(120.dp),
                maxLines = 5,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = DYPBlue, focusedLabelColor = DYPBlue)
            )
            Spacer(modifier = Modifier.height(8.dp))

            Button(onClick = { 
                galleryLauncher.launch("image/*")
            }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = DYPBlue)) {
                Text(if (imageUri == null) "Select Session Photo" else "Photo Ready ✅")
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isUploading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = DYPBlue)
            } else {
                Button(
                    onClick = {
                        val currentUri = imageUri
                        if (subject.startsWith("No") || subject == "Detecting...") {
                            Toast.makeText(context, "No active lecture detected to report on.", Toast.LENGTH_LONG).show()
                            return@Button
                        }
                        if (topicsCovered.isBlank() || currentUri == null) {
                            Toast.makeText(context, "Fill all fields and pick photo", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        isUploading = true
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    val inputStream: InputStream? = context.contentResolver.openInputStream(currentUri)
                                    val tempFile = File.createTempFile("faculty_rep", ".jpg", context.cacheDir)
                                    inputStream?.use { input -> tempFile.outputStream().use { output -> input.copyTo(output) } }

                                    val client = OkHttpClient()
                                    val requestBody = MultipartBody.Builder()
                                        .setType(MultipartBody.FORM)
                                        .addFormDataPart("file", tempFile.name, tempFile.asRequestBody("image/*".toMediaTypeOrNull()))
                                        .addFormDataPart("upload_preset", CLOUDINARY_UPLOAD_PRESET)
                                        .build()
                                    val request = Request.Builder().url(CLOUDINARY_URL).post(requestBody).build()

                                    val resp = client.newCall(request).execute()
                                    val json = JSONObject(resp.body?.string() ?: "{}")

                                    if (json.has("secure_url")) {
                                        val entry = mapOf(
                                            "faculty" to facultyName,
                                            "subject" to subject,
                                            "topic" to topicsCovered,
                                            "time" to if (timeSlot.isNotEmpty()) timeSlot else SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()),
                                            "photoUrl" to json.getString("secure_url"),
                                            "at" to Date().toString()
                                        )
                                        database.child("lectures").push().setValue(entry)
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(context, "Session Saved!", Toast.LENGTH_SHORT).show()
                                            topicsCovered = ""; imageUri = null
                                            isUploading = false
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                isUploading = false
                                withContext(Dispatchers.Main) { Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_LONG).show() }
                            }
                        }
                    }, 
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !subject.startsWith("No") && subject != "Detecting...",
                    colors = ButtonDefaults.buttonColors(containerColor = DYPBlue)
                ) { 
                    Text("Submit Session Report") 
                }
            }
        }

        if (role == UserRole.ADMIN) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { showAddFacultyDialog = true },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = DYPBlue)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Add Faculty", fontSize = 12.sp)
                }
                Button(
                    onClick = { showRemoveFacultyDialog = true },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) {
                    Icon(Icons.Default.Person, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Remove Faculty", fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(if(role == UserRole.ADMIN) "Faculty Attendance Table" else "Your Recent Reports", style = MaterialTheme.typography.titleMedium, color = DYPBlue, fontWeight = FontWeight.Bold)
        
        Spacer(modifier = Modifier.height(8.dp))

        if (role == UserRole.ADMIN) {
            val columnWidths = listOf(100.dp, 80.dp, 120.dp, 80.dp, 50.dp)
            val headerNames = listOf("Faculty", "Subject", "Topic", "Time", "Action")

            Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Column {
                    Row(modifier = Modifier.background(Color(0xFFE3F2FD)).border(1.dp, DYPBlue)) {
                        headerNames.forEachIndexed { index, name ->
                            Text(
                                text = name,
                                modifier = Modifier.width(columnWidths[index]).padding(8.dp),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                                color = DYPBlue
                            )
                        }
                    }
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(lecturesData) { data ->
                            var visible by remember { mutableStateOf(false) }
                            LaunchedEffect(Unit) { visible = true }
                            AnimatedVisibility(visible = visible, enter = fadeIn() + expandVertically()) {
                                Row(modifier = Modifier.border(0.5.dp, Color.LightGray), verticalAlignment = Alignment.CenterVertically) {
                                    Text(data["faculty"]?.toString() ?: "", Modifier.width(columnWidths[0]).padding(8.dp), fontSize = 14.sp)
                                    Text(data["subject"]?.toString() ?: "", Modifier.width(columnWidths[1]).padding(8.dp), fontSize = 14.sp)
                                    Text(data["topic"]?.toString() ?: "", Modifier.width(columnWidths[2]).padding(8.dp), fontSize = 14.sp)
                                    Text(data["time"]?.toString() ?: "", Modifier.width(columnWidths[3]).padding(8.dp), fontSize = 14.sp)
                                    IconButton(
                                        onClick = {
                                            database.child("lectures").child(data["id"].toString()).removeValue()
                                                .addOnSuccessListener { Toast.makeText(context, "Entry deleted", Toast.LENGTH_SHORT).show() }
                                        },
                                        modifier = Modifier.width(columnWidths[4])
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(lecturesData.filter { it["faculty"] == facultyName }) { data ->
                    var visible by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { visible = true }
                    AnimatedVisibility(visible = visible, enter = fadeIn() + slideInHorizontally()) {
                        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Text("Subject: ${data["subject"]}", fontWeight = FontWeight.Bold, color = DYPBlue)
                                Text("Topic: ${data["topic"]}")
                                Text("Time: ${data["time"]}")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddFacultyDialog) {
        AddFacultyDialog(onDismiss = { showAddFacultyDialog = false })
    }
    
    if (showRemoveFacultyDialog) {
        RemoveFacultyDialog(onDismiss = { showRemoveFacultyDialog = false })
    }
}

@Composable
fun AddFacultyDialog(onDismiss: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var selectedSubject by remember { mutableStateOf("Select Subject") }
    var expanded by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    val context = LocalContext.current
    
    val subjects = listOf("ETL", "DV", "NLP", "EL-I", "DL", "DL-LAB", "DV-LAB", "ETL-LAB", "DSMP")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Register New Faculty") },
        text = {
            Column {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Username/Email") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                
                // Subject Dropdown
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedSubject,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Assigned Subject") },
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            IconButton(onClick = { expanded = true }) {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }
                        }
                    )
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.fillMaxWidth(0.8f)
                    ) {
                        subjects.forEach { subject ->
                            DropdownMenuItem(
                                text = { Text(subject) },
                                onClick = {
                                    selectedSubject = subject
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (email.isBlank() || password.isBlank() || selectedSubject == "Select Subject") {
                        Toast.makeText(context, "Fill all fields and select subject", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    isLoading = true
                    val fullEmail = if (email.contains("@")) email else "$email@smartlecture.com"
                    val auth = FirebaseAuth.getInstance()
                    val database = FirebaseDatabase.getInstance(FIREBASE_DATABASE_URL).reference

                    auth.createUserWithEmailAndPassword(fullEmail, password)
                        .addOnCompleteListener { task ->
                            if (task.isSuccessful) {
                                val userId = task.result?.user?.uid ?: ""
                                val facultyData = mapOf(
                                    "email" to fullEmail,
                                    "username" to email,
                                    "subject" to selectedSubject,
                                    "role" to "FACULTY"
                                )
                                database.child("users").child(userId).setValue(facultyData)
                                    .addOnSuccessListener {
                                        isLoading = false
                                        Toast.makeText(context, "Faculty registered successfully!", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    }
                            } else {
                                isLoading = false
                                Toast.makeText(context, "Error: ${task.exception?.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                },
                enabled = !isLoading
            ) {
                if (isLoading) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White)
                else Text("Register")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RemoveFacultyDialog(onDismiss: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove Faculty Account") },
        text = {
            Column {
                Text("Warning: This action cannot be undone. To delete a user, you must provide their credentials for security validation.", style = MaterialTheme.typography.bodySmall, color = Color.Red)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Faculty Username/Email") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Faculty Password") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (email.isBlank() || password.isBlank()) return@Button
                    isLoading = true
                    val fullEmail = if (email.contains("@")) email else "$email@smartlecture.com"
                    
                    // To delete a user in Firebase, we must first sign them in
                    val auth = FirebaseAuth.getInstance()
                    
                    auth.signInWithEmailAndPassword(fullEmail, password)
                        .addOnCompleteListener { task ->
                            if (task.isSuccessful) {
                                auth.currentUser?.delete()?.addOnCompleteListener { deleteTag ->
                                    isLoading = false
                                    if (deleteTag.isSuccessful) {
                                        Toast.makeText(context, "Faculty account removed.", Toast.LENGTH_SHORT).show()
                                        // Re-authenticate admin (or just logout since the session is now the deleted user)
                                        auth.signOut() 
                                        onDismiss()
                                    } else {
                                        Toast.makeText(context, "Delete failed: ${deleteTag.exception?.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            } else {
                                isLoading = false
                                Toast.makeText(context, "Authentication failed for faculty.", Toast.LENGTH_LONG).show()
                            }
                        }
                },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
            ) {
                if (isLoading) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White)
                else Text("Delete Account")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

fun findNodeRecursive(snapshot: DataSnapshot, targetKey: String): DataSnapshot? {
    if (snapshot.key?.lowercase() == targetKey) return snapshot
    for (child in snapshot.children) {
        val found = findNodeRecursive(child, targetKey)
        if (found != null) return found
    }
    return null
}
