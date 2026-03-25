package com.example.smartlecture

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DYPHeader() {
    var showMenu by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    Column(modifier = Modifier.fillMaxWidth().wrapContentHeight()) {
        // --- Top Navy Blue Branding Section ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0D3471)) 
                .padding(vertical = 18.dp, horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween // Space between logo and menu
        ) {
            // Logo on the left
            Image(
                painter = painterResource(id = R.drawable.dyp_logo),
                contentDescription = "DY Patil University Logo",
                modifier = Modifier
                    .height(85.dp)
                    .wrapContentWidth(),
                contentScale = ContentScale.Fit
            )

            // About Dropdown on the right
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More options",
                        tint = Color.White
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("About") },
                        onClick = {
                            showMenu = false
                            showAboutDialog = true
                        }
                    )
                }
            }
        }
        
        // Shadow/Border below the header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(Color(0xFFE0E0E0))
        )
    }

    // About Dialog
    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("About") },
            text = { 
                Column {
                    Text("Smart Lecture Monitor\nVersion 1.0\n\nDeveloped for D Y Patil Agriculture & Technical University, Talsande.")
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("For more information, visit:")
                    Text(
                        text = "https://www.dyp-atu.org/contact/",
                        color = Color(0xFF0D3471),
                        modifier = Modifier.clickable { 
                            uriHandler.openUri("https://www.dyp-atu.org/contact/")
                        }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "© 2026 Piyush. All rights reserved.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Gray
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
fun DYPFooter() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "© 2026 Piyush. All rights reserved.",
            style = MaterialTheme.typography.labelSmall,
            color = Color.Gray,
            textAlign = TextAlign.Center
        )
    }
}
