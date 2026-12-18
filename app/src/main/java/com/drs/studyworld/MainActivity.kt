package com.drs.studyworld

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    StudyHomeScreen()
                }
            }
        }
    }
}

private data class StudySection(
    val title: String,
    val subtitle: String
)

private val sections = listOf(
    StudySection("Video Classes", "Recorded streaming classes"),
    StudySection("My Batches", "Your courses and batches"),
    StudySection("Syllabus", "Subjects, chapters and topics"),
    StudySection("Notes", "Class notes and study material"),
    StudySection("Books", "Digital library"),
    StudySection("Tests", "Daily, chapter and mock tests"),
    StudySection("Revision", "Flashcards and repeat practice"),
    StudySection("Timetable", "Your daily study plan"),
    StudySection("Reminders", "Study, water, meals and breaks"),
    StudySection("Homework", "Assigned learning tasks"),
    StudySection("Attendance", "Class attendance record"),
    StudySection("Government Jobs", "Recruitment and exam updates"),
    StudySection("Progress", "Learning and test performance"),
    StudySection("Doubt Center", "Ask and review questions")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudyHomeScreen() {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("DRS Study World", fontWeight = FontWeight.Bold)
                        Text(
                            "Learn • Revise • Practice",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Welcome, Student",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
            )
            Text(
                text = "Your complete study space",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = 14.dp)
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(sections) { section ->
                    SectionCard(section)
                }
            }
        }
    }
}

@Composable
private fun SectionCard(section: StudySection) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = section.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = section.subtitle,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 5.dp)
            )
        }
    }
}
