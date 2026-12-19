package com.drs.studyworld

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drs.studyworld.core.auth.AuthSession

private val PremiumBg = Color(0xFF07111F)
private val PremiumSurface = Color(0xFF101F33)
private val PremiumSurface2 = Color(0xFF172A43)
private val PremiumText = Color(0xFFF4F7FC)
private val PremiumMuted = Color(0xFF9BAFC7)
private val PremiumBlue = Color(0xFF48B9F5)
private val PremiumGold = Color(0xFFE8C36A)

private enum class MainArea(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    LEARN("Learn", Icons.Rounded.School),
    TESTS("Tests", Icons.Rounded.Quiz),
    LIBRARY("Library", Icons.Rounded.LibraryBooks),
    PROFILE("Profile", Icons.Rounded.Person)
}

private data class LearningFeature(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
    val area: MainArea
)

private val learningFeatures = listOf(
    LearningFeature("My Courses", "Your enrolled learning programmes", Icons.Rounded.School, PremiumBlue, MainArea.LEARN),
    LearningFeature("Video Classes", "Recorded lessons and class resources", Icons.Rounded.PlayCircle, Color(0xFF64CDB4), MainArea.LEARN),
    LearningFeature("My Batches", "Your batches and course groups", Icons.Rounded.Groups, PremiumGold, MainArea.LEARN),
    LearningFeature("Syllabus", "Subjects, chapters and topics", Icons.Rounded.MenuBook, Color(0xFFB39BFF), MainArea.LEARN),
    LearningFeature("Test Center", "Practice, chapter tests and mock exams", Icons.Rounded.Quiz, Color(0xFFFF829B), MainArea.TESTS),
    LearningFeature("Question Practice", "Topic-wise MCQ practice", Icons.Rounded.CheckCircle, Color(0xFF62D6A9), MainArea.TESTS),
    LearningFeature("Results & Analysis", "Review scores and weak topics", Icons.Rounded.TrendingUp, PremiumBlue, MainArea.TESTS),
    LearningFeature("Digital Books", "Your digital bookshelf", Icons.Rounded.AutoStories, Color(0xFFFFB477), MainArea.LIBRARY),
    LearningFeature("Notes & PDFs", "Class notes and study material", Icons.Rounded.LibraryBooks, Color(0xFF64CDB4), MainArea.LIBRARY),
    LearningFeature("Saved Material", "Your bookmarks and saved items", Icons.Rounded.Bookmark, Color(0xFFB39BFF), MainArea.LIBRARY),
    LearningFeature("Timetable", "Your study schedule", Icons.Rounded.CalendarMonth, PremiumGold, MainArea.HOME),
    LearningFeature("Revision", "Revision tools and practice", Icons.Rounded.Timelapse, PremiumBlue, MainArea.HOME)
)

@Composable
fun PremiumStudentShell(session: AuthSession, onSignOut: () -> Unit) {
    var area by remember { mutableStateOf(MainArea.HOME) }
    var openedFeature by remember { mutableStateOf<LearningFeature?>(null) }
    var searchText by remember { mutableStateOf("") }

    Scaffold(
        containerColor = PremiumBg,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0B192A), contentColor = PremiumText) {
                MainArea.values().forEach { destination ->
                    NavigationBarItem(
                        selected = area == destination && openedFeature == null,
                        onClick = { area = destination; openedFeature = null },
                        icon = { Icon(destination.icon, contentDescription = destination.label) },
                        label = { Text(destination.label, fontSize = 10.sp) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).background(
                Brush.verticalGradient(listOf(Color(0xFF0B1B30), PremiumBg, Color(0xFF070E18)))
            )
        ) {
            AnimatedContent(
                targetState = openedFeature,
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInHorizontally(tween(220)) { it / 14 }) togetherWith
                        (fadeOut(tween(140)) + slideOutHorizontally(tween(180)) { -it / 14 })
                },
                label = "premium-feature-navigation"
            ) { feature ->
                if (feature != null) {
                    FeatureOverview(feature = feature, onBack = { openedFeature = null })
                } else {
                    when (area) {
                        MainArea.HOME -> PremiumHome(
                            userName = session.user.displayName,
                            searchText = searchText,
                            onSearchChange = { searchText = it },
                            onFeatureClick = { openedFeature = it },
                            onAreaClick = { area = it }
                        )
                        MainArea.LEARN -> RemoteCoursesScreen(accessToken = session.accessToken)
                        MainArea.TESTS -> FeatureHub(
                            title = "Test Center",
                            subtitle = "Practice and evaluate your preparation.",
                            features = learningFeatures.filter { it.area == MainArea.TESTS },
                            emptyMessage = "Published tests will appear here after they are added from the Admin Panel.",
                            onFeatureClick = { openedFeature = it }
                        )
                        MainArea.LIBRARY -> FeatureHub(
                            title = "Digital Library",
                            subtitle = "Books, notes and study resources in one place.",
                            features = learningFeatures.filter { it.area == MainArea.LIBRARY },
                            emptyMessage = "Published books and notes will appear here after the Admin Panel is connected to this section.",
                            onFeatureClick = { openedFeature = it }
                        )
                        MainArea.PROFILE -> PremiumProfile(session = session, onSignOut = onSignOut)
                    }
                }
            }
        }
    }
}

@Composable
private fun PremiumHome(
    userName: String,
    searchText: String,
    onSearchChange: (String) -> Unit,
    onFeatureClick: (LearningFeature) -> Unit,
    onAreaClick: (MainArea) -> Unit
) {
    val visible = learningFeatures.filter {
        it.title.contains(searchText, ignoreCase = true) ||
            it.description.contains(searchText, ignoreCase = true)
    }
    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("DRS STUDY WORLD", color = PremiumGold, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Hello, $userName", color = PremiumText, fontSize = 23.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Your learning space is ready.", color = PremiumMuted, fontSize = 12.sp)
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(PremiumBlue, Color(0xFF6556C9))))
                        .border(1.dp, Color.White.copy(alpha = .18f), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text("DRS", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp) }
            }
        }
        item {
            OutlinedTextField(
                value = searchText,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search courses, books, tests...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                shape = RoundedCornerShape(17.dp)
            )
        }
        item {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = PremiumSurface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    Modifier.background(Brush.linearGradient(listOf(Color(0xFF16436B), Color(0xFF202C55), Color(0xFF39294F))))
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Text("YOUR LEARNING HUB", color = Color(0xFFB5E3FF), fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                        Text("Learn with focus.\nGrow with confidence.", color = PremiumText, fontSize = 25.sp, lineHeight = 31.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Courses, practice and study resources together.", color = Color(0xFFD0DDED), fontSize = 12.sp)
                        TextButton(onClick = { onAreaClick(MainArea.LEARN) }) {
                            Text("EXPLORE COURSES  →", color = PremiumGold, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniActionCard("My Courses", "Open learning", Icons.Rounded.School, PremiumBlue, Modifier.weight(1f)) { onAreaClick(MainArea.LEARN) }
                MiniActionCard("Test Center", "Practice zone", Icons.Rounded.Quiz, Color(0xFFFF829B), Modifier.weight(1f)) { onAreaClick(MainArea.TESTS) }
            }
        }
        item {
            SectionHeading("Explore your study tools", "Each section has its own workspace")
        }
        if (visible.isEmpty()) {
            item { EmptyStateCard("No matching section", "Try another course, book or feature name.") }
        } else {
            items(visible.chunked(2).size) { index ->
                Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    visible.chunked(2)[index].forEach { feature ->
                        FeatureCard(feature, Modifier.weight(1f)) { onFeatureClick(feature) }
                    }
                    if (visible.chunked(2)[index].size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun FeatureHub(
    title: String,
    subtitle: String,
    features: List<LearningFeature>,
    emptyMessage: String,
    onFeatureClick: (LearningFeature) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(title, color = PremiumText, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = PremiumMuted, fontSize = 13.sp)
        }
        items(features) { feature ->
            FeatureRow(feature) { onFeatureClick(feature) }
        }
        item { EmptyStateCard("Content status", emptyMessage) }
    }
}

@Composable
private fun FeatureOverview(feature: LearningFeature, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = PremiumText) }
            Text("STUDY WORLD", color = PremiumMuted, fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.size(58.dp).clip(RoundedCornerShape(18.dp)).background(feature.accent.copy(alpha = .14f))
                .border(1.dp, feature.accent.copy(alpha = .35f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(feature.icon, contentDescription = null, tint = feature.accent, modifier = Modifier.size(29.dp)) }
        Text(feature.title, color = PremiumText, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
        Text(feature.description, color = PremiumMuted, fontSize = 13.sp)
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = PremiumSurface)) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("SECTION WORKSPACE", color = PremiumGold, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                Text("This section has its own place in the app. Its live content and actions will be enabled when the matching backend and Admin controls are implemented and tested.", color = PremiumText, fontSize = 14.sp, lineHeight = 21.sp)
                Text("No sample scores, fake books or invented lessons are displayed.", color = PremiumMuted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun PremiumProfile(session: AuthSession, onSignOut: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text("Your Profile", color = PremiumText, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Text("Account and learning preferences", color = PremiumMuted, fontSize = 13.sp)
        }
        item {
            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = PremiumSurface)) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(54.dp).clip(CircleShape).background(Brush.linearGradient(listOf(PremiumBlue, Color(0xFF6556C9)))), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text(session.user.displayName, color = PremiumText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(session.user.email, color = PremiumMuted, fontSize = 11.sp)
                        Text(session.user.role.uppercase(), color = PremiumGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = PremiumSurface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ACCOUNT SECURITY", color = PremiumGold, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                    Text("Your account session is protected by the app's existing authentication flow.", color = PremiumText, fontSize = 13.sp)
                }
            }
        }
        item {
            TextButton(onClick = onSignOut) { Text("Sign out", color = Color(0xFFFF9B9B), fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun FeatureCard(feature: LearningFeature, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.height(132.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = PremiumSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(Modifier.fillMaxSize().padding(13.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(feature.accent.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                Icon(feature.icon, contentDescription = null, tint = feature.accent, modifier = Modifier.size(20.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(feature.title, color = PremiumText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(feature.description, color = PremiumMuted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun FeatureRow(feature: LearningFeature, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(PremiumSurface)
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(feature.accent.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            Icon(feature.icon, contentDescription = null, tint = feature.accent)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(feature.title, color = PremiumText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(feature.description, color = PremiumMuted, fontSize = 11.sp)
        }
        Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = PremiumMuted, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun MiniActionCard(title: String, subtitle: String, icon: ImageVector, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier = modifier.clickable(onClick = onClick), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = PremiumSurface2)) {
        Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            Text(title, color = PremiumText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = PremiumMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = PremiumText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = PremiumMuted, fontSize = 11.sp)
    }
}

@Composable
private fun EmptyStateCard(title: String, message: String) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = PremiumSurface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = PremiumGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(message, color = PremiumMuted, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}
