package com.drs.studyworld

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class PublishedCourse(val id: String, val title: String, val description: String, val isFree: Boolean = true, val priceRupees: Int = 0, val discountPercent: Int = 0, val thumbnailUrl: String = "", val unlocked: Boolean = true)

private suspend fun fetchPublishedCourses(baseUrl: String, accessToken: String): List<PublishedCourse> = withContext(Dispatchers.IO) {
    val connection = URL(baseUrl.trimEnd('/') + "/v1/courses").openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "GET"
        connection.connectTimeout = 10000
        connection.readTimeout = 10000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Authorization", "Bearer $accessToken")
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val payload = stream.bufferedReader().use { it.readText() }
        if (code !in 200..299) error("Server returned HTTP " + code)
        val array = JSONObject(payload).optJSONArray("courses") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(PublishedCourse(item.optString("id"), item.optString("title"), item.optString("description"), item.optInt("is_free", 1) == 1, item.optInt("price_rupees", 0), item.optInt("discount_percent", 0), item.optString("thumbnail_url"), item.optInt("unlocked", if (item.optInt("is_free", 1) == 1) 1 else 0) == 1))
            }
        }
    } finally {
        connection.disconnect()
    }
}

@Composable
fun RemoteCoursesScreen(accessToken: String) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("study_api", Context.MODE_PRIVATE) }
    var endpoint by remember { mutableStateOf(prefs.getString("base_url", "https://drs-study-world-api.gyarasigujjar57.workers.dev") ?: "https://drs-study-world-api.gyarasigujjar57.workers.dev") }
    var endpointInput by remember { mutableStateOf(endpoint) }
    var courses by remember { mutableStateOf<List<PublishedCourse>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Cloudflare Worker URL set karke Save & Connect dabayein.") }
    var refreshTrigger by remember { mutableStateOf(0) }
    var selectedCourse by remember { mutableStateOf<PublishedCourse?>(null) }

    if (selectedCourse != null) {
        RemoteCurriculumScreen(baseUrl = endpoint, course = selectedCourse!!, accessToken = accessToken, onBack = { selectedCourse = null })
        return
    }

    fun loadCourses() {
        val clean = endpointInput.trim().trimEnd('/')
        if (!clean.startsWith("https://") || clean.contains("YOUR-WORKER")) {
            message = "Valid deployed HTTPS Worker URL enter karein."
            return
        }
        endpoint = clean
        prefs.edit().putString("base_url", clean).apply()
        message = "Published courses load ho rahe hain..."
        refreshTrigger += 1
    }

    LaunchedEffect(endpoint, refreshTrigger) {
        if (endpoint.startsWith("https://") && !endpoint.contains("YOUR-WORKER")) {
            loading = true
            try {
                courses = fetchPublishedCourses(endpoint, accessToken)
                message = if (courses.isEmpty()) "Abhi koi published course nahi hai." else courses.size.toString() + " published course(s) loaded."
            } catch (error: Exception) {
                message = "Connection nahi hua: " + (error.message ?: "Network error")
            } finally {
                loading = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("LIVE COURSE CATALOGUE", color = Color(0xFFE8C36A), fontSize = 11.sp)
        Text("Admin ke Published Courses", color = Color(0xFFF4F7FC), fontSize = 24.sp)
        Text("Yahan sirf wahi courses aayenge jinhe Admin Panel se Published kiya gaya hai.", color = Color(0xFF9BAFC7), fontSize = 12.sp)
        OutlinedTextField(
            value = endpointInput,
            onValueChange = { endpointInput = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Cloudflare Worker HTTPS URL") },
            placeholder = { Text("https://your-worker.workers.dev") }
        )
        Button(onClick = { loadCourses() }, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
            Text("Save & Connect / Refresh")
        }
        if (loading) CircularProgressIndicator()
        Text(message, color = Color(0xFF9BAFC7), fontSize = 12.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(courses, key = { it.id }) { course ->
                Card(modifier = Modifier.clickable(enabled = course.unlocked) { selectedCourse = course }, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF101F33))) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(course.title, color = Color(0xFFF4F7FC), fontSize = 16.sp)
                        Text(if (course.unlocked) { if (course.isFree) "FREE • Open access" else "ENROLLED • Access granted" } else "LOCKED • ₹" + course.priceRupees + (if (course.discountPercent > 0) " • " + course.discountPercent + "% off" else ""), color = if (course.unlocked) Color(0xFF83E0BB) else Color(0xFFE8C36A), fontSize = 12.sp)
                        Spacer(Modifier.height(5.dp))
                        Text(
                            course.description.ifBlank { "Course details Admin Panel se add honge." },
                            color = Color(0xFF9BAFC7),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}


private data class CurriculumItem(val id: String, val title: String, val description: String = "", val url: String = "", val type: String = "")
private data class CurriculumChapter(
    val id: String, val title: String, val lessons: List<CurriculumItem>,
    val resources: List<CurriculumItem>, val tests: List<CurriculumItem>
)
private data class CurriculumSubject(val id: String, val title: String, val chapters: List<CurriculumChapter>)

private suspend fun fetchCurriculum(baseUrl: String, courseId: String, accessToken: String): List<CurriculumSubject> = withContext(Dispatchers.IO) {
    val connection = URL(baseUrl.trimEnd('/') + "/v1/learning/courses/" + courseId).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "GET"
        connection.connectTimeout = 10000
        connection.readTimeout = 10000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Authorization", "Bearer $accessToken")
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val payload = stream.bufferedReader().use { it.readText() }
        if (code !in 200..299) error("Server returned HTTP " + code)
        val subjects = JSONObject(payload).optJSONArray("subjects") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until subjects.length()) {
                val s = subjects.optJSONObject(i) ?: continue
                val chaptersJson = s.optJSONArray("chapters")
                val chapters = buildList {
                    for (j in 0 until (chaptersJson?.length() ?: 0)) {
                        val ch = chaptersJson?.optJSONObject(j) ?: continue
                        fun items(key: String, titleKey: String = "title"): List<CurriculumItem> {
                            val array = ch.optJSONArray(key) ?: return emptyList()
                            return buildList {
                                for (k in 0 until array.length()) {
                                    val item = array.optJSONObject(k) ?: continue
                                    add(CurriculumItem(item.optString("id"), item.optString(titleKey), item.optString("description"), item.optString(if (key == "lessons") "video_url" else "resource_url"), item.optString("resource_type")))
                                }
                            }
                        }
                        add(CurriculumChapter(ch.optString("id"), ch.optString("title"), items("lessons"), items("resources"), items("tests")))
                    }
                }
                add(CurriculumSubject(s.optString("id"), s.optString("title"), chapters))
            }
        }
    } finally {
        connection.disconnect()
    }
}

@Composable
private fun RemoteCurriculumScreen(baseUrl: String, course: PublishedCourse, accessToken: String, onBack: () -> Unit) {
    var subjects by remember(course.id) { mutableStateOf<List<CurriculumSubject>>(emptyList()) }
    var loading by remember(course.id) { mutableStateOf(true) }
    var message by remember(course.id) { mutableStateOf("Syllabus load ho raha hai...") }
    var videoUrl by remember(course.id) { mutableStateOf<String?>(null) }
    var videoTitle by remember(course.id) { mutableStateOf("") }
    var pdfUrl by remember(course.id) { mutableStateOf<String?>(null) }
    var pdfTitle by remember(course.id) { mutableStateOf("") }
    val context = LocalContext.current

    if (videoUrl != null) {
        StudyVideoPlayer(videoUrl!!, videoTitle) { videoUrl = null }
        return
    }
    if (pdfUrl != null) {
        StudyPdfViewer(pdfUrl!!, pdfTitle) { pdfUrl = null }
        return
    }

    LaunchedEffect(course.id, baseUrl) {
        loading = true
        try {
            subjects = fetchCurriculum(baseUrl, course.id, accessToken)
            message = if (subjects.isEmpty()) "Is course me abhi published syllabus nahi hai." else "Published syllabus"
        } catch (e: Exception) {
            message = "Load nahi hua: " + (e.message ?: "Network error")
        } finally { loading = false }
    }

    Column(modifier = Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = onBack) { Text("← Courses par wapas") }
        Text(course.title, color = Color(0xFFF4F7FC), fontSize = 23.sp)
        Text(message, color = Color(0xFF9BAFC7), fontSize = 12.sp)
        if (loading) CircularProgressIndicator()
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(subjects, key = { it.id }) { subject ->
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF142943))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(subject.title, color = Color(0xFFE8C36A), fontSize = 17.sp)
                        subject.chapters.forEach { chapter ->
                            Text("• " + chapter.title, color = Color(0xFFF4F7FC), fontSize = 14.sp)
                            chapter.lessons.forEach { lesson ->
                                val isYoutube = lesson.url.contains("youtube.com/") || lesson.url.contains("youtu.be/")
                                Text("  ▶ " + lesson.title + if (lesson.url.isBlank()) " • Link pending" else " • Play", color = Color(0xFF9BD9FF), fontSize = 12.sp,
                                    modifier = Modifier.clickable(enabled = lesson.url.startsWith("https://")) {
                                        videoTitle = lesson.title
                                        if (isYoutube) context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lesson.url)))
                                        else videoUrl = lesson.url
                                    })
                            }
                            chapter.resources.forEach { resource ->
                                val isPdf = resource.type.equals("pdf", true) || resource.url.substringBefore('?').endsWith(".pdf", true)
                                Text("  ▤ " + resource.title + if (resource.url.isBlank()) " • File pending" else " • Open " + resource.type.uppercase(), color = Color(0xFF83E0BB), fontSize = 12.sp,
                                    modifier = Modifier.clickable(enabled = resource.url.startsWith("https://")) {
                                        if (isPdf) { pdfTitle = resource.title; pdfUrl = resource.url }
                                        else context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(resource.url)))
                                    })
                            }
                            chapter.tests.forEach { Text("  ✦ " + it.title, color = Color(0xFFFFB4C0), fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    }
}
