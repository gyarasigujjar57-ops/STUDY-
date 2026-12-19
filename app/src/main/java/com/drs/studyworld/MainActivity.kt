package com.drs.studyworld

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drs.studyworld.core.auth.AuthHttpRepository
import com.drs.studyworld.core.auth.LoginRequest
import com.drs.studyworld.core.auth.AuthUser
import com.drs.studyworld.core.auth.AuthSession
import com.drs.studyworld.core.auth.AuthSessionStore
import kotlinx.coroutines.launch

private val Night = Color(0xFF07111F)
private val Panel = Color(0xFF101F33)
private val PanelLight = Color(0xFF172A43)
private val ElectricBlue = Color(0xFF36B7FF)
private val Gold = Color(0xFFE8C36A)
private val Muted = Color(0xFF9BAFC7)
private val White = Color(0xFFF4F7FC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(color = Night, modifier = Modifier.fillMaxSize()) {
                    StudyWorldApp()
                }
            }
        }
    }
}

private data class StudyModule(
    val title: String,
    val subtitle: String,
    val symbol: String,
    val accent: Color
)

private val modules = listOf(
    StudyModule("Video Classes", "Recorded lessons • Streaming", "▶", ElectricBlue),
    StudyModule("My Batches", "Your courses and learning groups", "▦", Gold),
    StudyModule("Syllabus", "Subjects, chapters and topics", "◎", Color(0xFF9A8BFF)),
    StudyModule("Notes", "Class notes and study material", "▤", Color(0xFF4ED6B0)),
    StudyModule("Books", "Your digital library", "▣", Color(0xFFFFA86B)),
    StudyModule("Test Center", "Daily, chapter and mock tests", "✦", Color(0xFFFF7F9D)),
    StudyModule("Revision", "Flashcards and repeat practice", "↻", Color(0xFF69C9FF)),
    StudyModule("Timetable", "Your daily study plan", "◷", Gold),
    StudyModule("Smart Reminders", "Study, water, meals and breaks", "♧", Color(0xFF65D5C0)),
    StudyModule("Homework", "Assigned learning tasks", "✎", Color(0xFFB49BFF)),
    StudyModule("Attendance", "Your class record", "✓", Color(0xFF69D99B)),
    StudyModule("Government Jobs", "Recruitment and exam updates", "★", Color(0xFFFFB86B)),
    StudyModule("Progress", "Learning and test analytics", "↗", ElectricBlue),
    StudyModule("Doubt Center", "Questions and explanations", "?", Color(0xFFFF8FA3))
)

private data class BottomDestination(val label: String, val icon: ImageVector)

@Composable
private fun StudyWorldApp() {
    val context = LocalContext.current
    val store = remember { AuthSessionStore(context) }
    var activeSession by remember { mutableStateOf<AuthSession?>(null) }
    var checking by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        val saved = store.load()
        if (saved != null) {
            AuthHttpRepository().refresh(saved.refreshToken)
                .onSuccess { refreshed -> store.save(refreshed); activeSession = refreshed }
                .onFailure { store.clear() }
        }
        checking = false
    }
    if (checking) {
        Box(Modifier.fillMaxSize().background(Night), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ElectricBlue) }
    } else if (activeSession == null) {
        LoginScreen(onAuthenticated = { store.save(it); activeSession = it })
    } else {
    val session = activeSession ?: return
    var selectedTab by remember { mutableStateOf("Home") }
    var selectedModule by remember { mutableStateOf<StudyModule?>(null) }

    Scaffold(
        containerColor = Night,
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF0B192A),
                contentColor = White
            ) {
                val destinations = listOf(
                    BottomDestination("Home", Icons.Rounded.Home),
                    BottomDestination("Courses", Icons.Rounded.School),
                    BottomDestination("Saved", Icons.Rounded.Bookmark),
                    BottomDestination("Profile", Icons.Rounded.Person)
                )
                destinations.forEach { destination ->
                    NavigationBarItem(
                        selected = selectedTab == destination.label && selectedModule == null,
                        onClick = {
                            selectedTab = destination.label
                            selectedModule = null
                        },
                        icon = { Icon(destination.icon, contentDescription = destination.label) },
                        label = { Text(destination.label, fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0B1B30), Night, Color(0xFF07101B))
                    )
                )
        ) {
            AnimatedContent(
                targetState = selectedModule,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 12 }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally(tween(200)) { -it / 12 })
                },
                label = "screen-transition"
            ) { module ->
                if (module != null) {
                    ModuleDetailScreen(module = module, onBack = { selectedModule = null })
                } else {
                    when (selectedTab) {
                        "Home" -> HomeDashboard(userName = session.user.displayName, onModuleClick = { selectedModule = it })
                        "Courses" -> RemoteCoursesScreen(accessToken = session.accessToken)
                        "Saved" -> SimpleInfoScreen(
                            title = "Your Saved Space",
                            subtitle = "Bookmarks and saved lessons will appear here when content is connected."
                        )
                        else -> ProfileScreen(onSignedOut = { store.clear(); activeSession = null })
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun HomeDashboard(userName: String, onModuleClick: (StudyModule) -> Unit) {
    val infinite = rememberInfiniteTransition(label = "hero-glow")
    val glow by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow-alpha"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("DRS STUDY WORLD", color = Gold, fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                Text("Welcome, $userName", color = White, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { }) {
                Icon(Icons.Rounded.Notifications, contentDescription = "Notifications", tint = White)
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(ElectricBlue, Color(0xFF6556C9))))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("DRS", color = White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        androidx.compose.foundation.lazy.LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(18.dp, RoundedCornerShape(28.dp), ambientColor = ElectricBlue.copy(alpha = glow * 0.28f))
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF163D64), Color(0xFF17294C), Color(0xFF342A52))
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(28.dp))
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("LEARNING HUB", color = Color(0xFF9BD9FF), fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text("✦ PREMIUM UI", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("Build your future\none lesson at a time.", color = White, fontSize = 25.sp, lineHeight = 31.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Learn smarter. Practice better. Move forward.", color = Color(0xFFC2D5EA), fontSize = 13.sp)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 13.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Explore your learning space", color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard("YOUR PLAN", "Stay consistent", Icons.Rounded.CalendarMonth, Gold, Modifier.weight(1f))
                    MetricCard("PROGRESS", "Track learning", Icons.Rounded.QueryStats, ElectricBlue, Modifier.weight(1f))
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Explore Modules", color = White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("Everything you need to study", color = Muted, fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = ElectricBlue)
                }
            }

            items(modules.chunked(2).size) { index ->
                Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    modules.chunked(2)[index].forEach { module ->
                        ModuleCard(module, Modifier.weight(1f), onClick = { onModuleClick(module) })
                    }
                    if (modules.chunked(2)[index].size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, icon: ImageVector, accent: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp)) }
            Spacer(Modifier.width(9.dp))
            Column {
                Text(title, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                Text(value, color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ModuleCard(module: StudyModule, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(140), label = "card-press")
    val accent by animateColorAsState(module.accent, tween(300), label = "card-accent")
    Card(
        modifier = modifier
            .height(126.dp)
            .clickable {
                pressed = true
                onClick()
                pressed = false
            },
        shape = RoundedCornerShape(21.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.15f))
                        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(module.symbol, color = accent, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                Text("↗", color = Muted, fontSize = 16.sp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(module.title, color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(module.subtitle, color = Muted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ModuleListScreen(title: String, subtitle: String, onModuleClick: (StudyModule) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Text(title, color = White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
        Text(subtitle, color = Muted, modifier = Modifier.padding(top = 5.dp, bottom = 18.dp))
        androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(modules.size) { index ->
                val module = modules[index]
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(Panel).clickable { onModuleClick(module) }.padding(15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(module.symbol, color = module.accent, fontSize = 22.sp)
                    Spacer(Modifier.width(13.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(module.title, color = White, fontWeight = FontWeight.Bold)
                        Text(module.subtitle, color = Muted, fontSize = 11.sp)
                    }
                    Text("›", color = ElectricBlue, fontSize = 24.sp)
                }
            }
        }
    }
}

@Composable
private fun ModuleDetailScreen(module: StudyModule, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = White)
            }
            Text("BACK TO STUDY", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(28.dp))
        Box(
            modifier = Modifier.size(68.dp).clip(RoundedCornerShape(22.dp))
                .background(module.accent.copy(alpha = 0.15f))
                .border(1.dp, module.accent.copy(alpha = 0.4f), RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center
        ) { Text(module.symbol, color = module.accent, fontSize = 30.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(18.dp))
        Text(module.title, color = White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        Text(module.subtitle, color = Muted, modifier = Modifier.padding(top = 7.dp))
        Spacer(Modifier.height(24.dp))
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Panel)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("MODULE READY FOR CONTENT", color = Gold, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    "This section is connected to the app navigation. Its real lessons, tests and materials will appear after the content and admin services are integrated.",
                    color = White,
                    fontSize = 14.sp,
                    lineHeight = 21.sp
                )
                Text("No demo lessons or fake progress are shown.", color = Muted, fontSize = 12.sp)
            }
        }
    }
}


@Composable
private fun LoginScreen(onAuthenticated: (AuthSession) -> Unit = {}) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var invitationToken by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showRegistration by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Sign in securely with your DRS account.") }
    var busy by remember { mutableStateOf(false) }
    var signedInAs by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val authRepository = remember { AuthHttpRepository() }
    val context = LocalContext.current
    val sessionStore = remember { AuthSessionStore(context) }

    LaunchedEffect(Unit) {
        val saved = sessionStore.load()
        if (saved != null) {
            message = "Restoring your secure session..."
            authRepository.refresh(saved.refreshToken)
                .onSuccess { refreshed ->
                    sessionStore.save(refreshed)
                    signedInAs = refreshed.user.displayName
                    message = "Session restored."
                    onAuthenticated(refreshed)
                }
                .onFailure {
                    sessionStore.clear()
                    message = "Session expire ho gaya. Dobara login karein."
                }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 28.dp), verticalArrangement = Arrangement.Center) {
        Text("STUDENT ACCESS", color = Gold, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(if (signedInAs == null) "Welcome back." else "Welcome, $signedInAs", color = White, fontSize = 29.sp, fontWeight = FontWeight.ExtraBold)
        Text("Sign in to your DRS learning account.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 24.dp))
        if (signedInAs == null) {
            if (showRegistration) {
                Text("INVITED STUDENT REGISTRATION", color = Gold, fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = invitationToken, onValueChange = { invitationToken = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("One-time invitation code") })
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = password, onValueChange = { password = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(), label = { Text("Create password (12+ characters)") })
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = confirmPassword, onValueChange = { confirmPassword = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(), label = { Text("Confirm password") })
                Spacer(Modifier.height(16.dp))
                Button(
                    enabled = !busy && invitationToken.isNotBlank() && password.length >= 12 && password == confirmPassword,
                    onClick = {
                        busy = true
                        message = "Validating invitation securely..."
                        scope.launch {
                            val result = authRepository.register(invitationToken, password)
                            busy = false
                            result.onSuccess { session ->
                                sessionStore.save(session)
                                signedInAs = session.user.displayName
                                message = "Student account created. Role: student"
                                onAuthenticated(session)
                                password = ""
                                confirmPassword = ""
                                invitationToken = ""
                            }.onFailure { error ->
                                message = error.message ?: "Registration nahi ho paya."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (busy) "Creating account..." else "Create student account") }
                Text("Invitation one-time hai aur 24 ghante mein expire hoga. Password plain text mein store nahi hota.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                Button(onClick = { showRegistration = false; password = ""; confirmPassword = ""; invitationToken = ""; message = "Sign in securely with your DRS account." }, modifier = Modifier.fillMaxWidth(), enabled = !busy) { Text("Back to sign in") }
            } else {
                OutlinedTextField(value = email, onValueChange = { email = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Email address") })
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = password, onValueChange = { password = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(), label = { Text("Password") })
                Spacer(Modifier.height(18.dp))
                Button(
                    enabled = !busy && email.isNotBlank() && password.isNotBlank(),
                    onClick = {
                        busy = true
                        message = "Connecting securely..."
                        scope.launch {
                            val result = authRepository.signIn(LoginRequest(email, password))
                            busy = false
                            result.onSuccess { session ->
                                sessionStore.save(session)
                                signedInAs = session.user.displayName
                                message = "Signed in successfully."
                                onAuthenticated(session)
                                password = ""
                            }.onFailure { error ->
                                message = error.message ?: "Login nahi ho paya. Dobara try karein."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (busy) "Signing in..." else "Sign in") }
                Button(onClick = { showRegistration = true; password = ""; message = "Admin se mila hua one-time invitation code enter karein." }, modifier = Modifier.fillMaxWidth(), enabled = !busy) { Text("Register with invitation") }
                Text("Student registration sirf Admin invitation se hota hai. Password recovery abhi available nahi hai.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
            }
        } else {
            Button(
                enabled = !busy,
                onClick = {
                    val saved = sessionStore.load()
                    busy = true
                    scope.launch {
                        if (saved != null) authRepository.signOut(saved.refreshToken)
                        sessionStore.clear()
                        signedInAs = null
                        busy = false
                        message = "You have been signed out."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "Signing out..." else "Sign out") }
        }
        Spacer(Modifier.height(14.dp))
        Text(message, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun ProfileScreen(onSignedOut: () -> Unit = {}) {
    val context = LocalContext.current
    val sessionStore = remember { AuthSessionStore(context) }
    val authRepository = remember { AuthHttpRepository() }
    var user by remember { mutableStateOf<AuthUser?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Account details load ho rahe hain...") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val saved = sessionStore.load()
        if (saved == null) {
            loading = false
            message = "Sign in karke apna account dekhein."
        } else {
            authRepository.currentUser(saved.accessToken).onSuccess {
                user = it
                message = "Account secure session se load hua."
            }.onFailure {
                authRepository.refresh(saved.refreshToken).onSuccess { refreshed ->
                    sessionStore.save(refreshed)
                    authRepository.currentUser(refreshed.accessToken).onSuccess { refreshedUser ->
                        user = refreshedUser
                        message = "Session refresh karke profile load hua."
                    }.onFailure { error ->
                        sessionStore.clear()
                        message = error.message ?: "Profile load nahi hua."
                    }
                }.onFailure { error ->
                    sessionStore.clear()
                    message = error.message ?: "Dobara sign in karein."
                }
            }
            loading = false
        }
    }

    if (user == null) {
        if (loading) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = ElectricBlue)
                Spacer(Modifier.height(12.dp))
                Text(message, color = Muted, fontSize = 13.sp)
            }
        } else {
            LoginScreen()
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("MY ACCOUNT", color = Gold, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            Text("Profile & Security", color = White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier.size(58.dp).clip(CircleShape).background(Brush.linearGradient(listOf(ElectricBlue, Color(0xFF6556C9)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(user!!.displayName.take(1).uppercase(), color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(user!!.displayName, color = White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text(user!!.email, color = Muted, fontSize = 13.sp)
                    Divider(color = Color.White.copy(alpha = 0.1f))
                    Text("Account ID", color = Muted, fontSize = 11.sp)
                    Text(user!!.id, color = White, fontSize = 12.sp)
                    Text("Role", color = Muted, fontSize = 11.sp)
                    Text(user!!.roles.joinToString().ifBlank { "Not assigned" }, color = ElectricBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PanelLight)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("SECURITY STATUS", color = Gold, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                    Text("Session token Android Keystore-backed encrypted storage mein rakha jata hai.", color = White, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
            Text(message, color = Muted, fontSize = 12.sp)
            Button(
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        val saved = sessionStore.load()
                        if (saved != null) authRepository.signOut(saved.refreshToken)
                        sessionStore.clear()
                        user = null
                        busy = false
                        message = "Sign out ho gaya."
                        onSignedOut()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "Signing out..." else "Sign out") }
        }
    }
}

@Composable
private fun SimpleInfoScreen(title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 8.dp))
    }
}
