package com.drs.studyworld

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val COURSE_API = "https://drs-study-world-api.gyarasigujjar57.workers.dev"

private data class CourseCardData(
    val id: String, val title: String, val description: String,
    val free: Boolean, val price: Int, val unlocked: Boolean, val enrolled: Boolean
)

private suspend fun courseApi(path: String, token: String, method: String = "GET"): JSONObject = withContext(Dispatchers.IO) {
    val c = URL(COURSE_API + path).openConnection() as HttpURLConnection
    try {
        c.requestMethod = method
        c.connectTimeout = 12000
        c.readTimeout = 12000
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("Authorization", "Bearer " + token)
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val body = stream.bufferedReader().use { it.readText() }
        if (code !in 200..299) error("HTTP " + code)
        JSONObject(body)
    } finally { c.disconnect() }
}

@Composable
fun CourseHubScreen(accessToken: String) {
    var courses by remember { mutableStateOf<List<CourseCardData>>(emptyList()) }
    var tab by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(accessToken, reload) {
        loading = true
        try {
            val arr = courseApi("/v1/courses", accessToken).optJSONArray("courses")
            courses = buildList {
                for (i in 0 until (arr?.length() ?: 0)) {
                    val x = arr?.optJSONObject(i) ?: continue
                    add(CourseCardData(x.optString("id"), x.optString("title"), x.optString("description"),
                        x.optInt("is_free", 1) == 1, x.optInt("price_rupees", 0),
                        x.optInt("unlocked", 0) == 1, x.optInt("enrolled", 0) == 1))
                }
            }
            notice = if (courses.isEmpty()) "अभी कोई नया कोर्स प्रकाशित नहीं है।" else ""
        } catch (e: Exception) {
            notice = "कोर्स लोड नहीं हुए: " + (e.message ?: "Network error")
        } finally { loading = false }
    }

    val shown = if (tab == 0) courses.filter { !it.enrolled } else courses.filter { it.enrolled }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("MY COURSE", color = Color(0xFFE8C36A), fontSize = 11.sp)
        Text("अपनी पढ़ाई चुनें", color = Color(0xFFF4F7FC), fontSize = 25.sp)
        Text("नया कोर्स खोजें या अपने जुड़े हुए कोर्स खोलें।", color = Color(0xFF9BAFC7), fontSize = 12.sp)
        TabRow(selectedTabIndex = tab, containerColor = Color(0xFF101F33), contentColor = Color(0xFFE8C36A)) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("New Course") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("My Course") })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            OutlinedButton(onClick = { reload++ }, enabled = !loading) {
                androidx.compose.material3.Icon(Icons.Rounded.Refresh, contentDescription = null)
                Text(" Refresh")
            }
        }
        if (loading) CircularProgressIndicator()
        if (notice.isNotBlank() && !loading) Text(notice, color = Color(0xFF9BAFC7), fontSize = 13.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(shown, key = { it.id }) { course ->
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF101F33))) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(course.title, color = Color(0xFFF4F7FC), fontSize = 17.sp)
                        Text(course.description, color = Color(0xFF9BAFC7), fontSize = 12.sp)
                        Text(if (course.enrolled) "MY COURSE • JOINED" else if (course.free) "FREE COURSE" else "PAID • ₹" + course.price,
                            color = if (course.enrolled || course.free) Color(0xFF83E0BB) else Color(0xFFE8C36A), fontSize = 11.sp)
                        if (course.enrolled) {
                            Button(onClick = { notice = "Course curriculum is available through the existing learning course screen." }, modifier = Modifier.fillMaxWidth()) {
                                Text("Open Course")
                            }
                        } else if (course.free) {
                            Button(
                                enabled = busy == null,
                                onClick = {
                                    scope.launch {
                                        busy = course.id
                                        try {
                                            courseApi("/v1/courses/" + course.id + "/enroll", accessToken, "POST")
                                            notice = "कोर्स My Course में जोड़ दिया गया।"
                                            tab = 1
                                            reload++
                                        } catch (e: Exception) {
                                            notice = "Join नहीं हुआ: " + (e.message ?: "Network error")
                                        } finally { busy = null }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (busy == course.id) "Joining..." else "Join Free Course") }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFFE8C36A))
                                Text("Paid course access Admin enrollment से मिलेगा।", color = Color(0xFF9BAFC7), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
