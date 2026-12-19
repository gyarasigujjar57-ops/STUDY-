package com.drs.studyworld

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val ExamBg = Color(0xFF07111F)
private val ExamPanel = Color(0xFF101F33)
private val ExamText = Color(0xFFF4F7FC)
private val ExamMuted = Color(0xFF9BAFC7)
private val ExamGold = Color(0xFFE8C36A)
private val ExamBlue = Color(0xFF48B9F5)

private data class TestSummary(
    val id: String, val title: String, val description: String, val duration: Int,
    val marks: Int, val unlocked: Boolean, val courseTitle: String
)
private data class TestQuestion(val id: String, val text: String, val options: List<String>, val marks: Int)
private data class TestDetail(
    val id: String, val title: String, val description: String, val duration: Int,
    val totalMarks: Int, val negativeMarking: Double, val passMarks: Int,
    val maxAttempts: Int, val questions: List<TestQuestion>
)
private data class TestAttempt(val id: String, val startedAt: Long, val mode: String = "exam")
private data class TestReview(
    val question: String, val options: List<String>, val selected: Int?,
    val correct: Int, val explanation: String
)
private data class TestResult(
    val score: Double, val total: Double, val correct: Int, val incorrect: Int,
    val unanswered: Int, val accuracy: Double, val passed: Boolean,
    val review: List<TestReview>
)

private suspend fun apiJson(
    baseUrl: String, path: String, accessToken: String, method: String = "GET", payload: JSONObject? = null
): JSONObject = withContext(Dispatchers.IO) {
    val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 15000
        readTimeout = 20000
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Authorization", "Bearer $accessToken")
        if (payload != null) {
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
    }
    try {
        if (payload != null) connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        val json = if (raw.isBlank()) JSONObject() else JSONObject(raw)
        if (status !in 200..299) {
            val code = json.optString("error", "REQUEST_FAILED")
            throw IllegalStateException(when (code) {
                "COURSE_LOCKED", "PAID_TEST_LOCKED" -> "Is test ke liye course/test access nahi mila."
                "MAX_ATTEMPTS_REACHED" -> "Is test ke maximum attempts poore ho chuke hain."
                "TEST_NOT_STARTED" -> "Test abhi start nahi hua hai."
                "TEST_CLOSED" -> "Test ki availability khatam ho gayi hai."
                "TEST_HAS_NO_QUESTIONS" -> "Is test me abhi questions nahi hain."
                "ATTEMPT_TIME_EXPIRED" -> "Test ka time khatam ho gaya."
                else -> "$code (HTTP $status)"
            })
        }
        json
    } finally { connection.disconnect() }
}

private fun parseTestDetail(json: JSONObject): TestDetail {
    val t = json.getJSONObject("test")
    val array = json.optJSONArray("questions")
    val questions = buildList {
        for (i in 0 until (array?.length() ?: 0)) {
            val q = array?.optJSONObject(i) ?: continue
            val optionsJson = q.optJSONArray("options")
            val options = buildList {
                for (j in 0 until (optionsJson?.length() ?: 0)) add(optionsJson?.optString(j).orEmpty())
            }
            add(TestQuestion(q.optString("id"), q.optString("question_text"), options, q.optInt("marks", 1)))
        }
    }
    return TestDetail(t.optString("id"), t.optString("title"), t.optString("description"),
        t.optInt("duration_minutes"), t.optInt("total_marks"), t.optDouble("negative_marking"),
        t.optInt("pass_marks"), t.optInt("max_attempts", 1), questions)
}

@Composable
fun TestCenterScreen(accessToken: String) {
    val context = LocalContext.current
    val prefs = remember(accessToken) { context.getSharedPreferences("drs_test_engine", android.content.Context.MODE_PRIVATE) }
    val cacheKey = remember(accessToken) { "active_attempt_${accessToken.hashCode()}" }
    var tests by remember { mutableStateOf<List<TestSummary>>(emptyList()) }
    var selected by remember { mutableStateOf<TestDetail?>(null) }
    var attempt by remember { mutableStateOf<TestAttempt?>(null) }
    var answers by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var markedForReview by remember { mutableStateOf<Set<String>>(emptySet()) }
    var result by remember { mutableStateOf<TestResult?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var remaining by remember { mutableIntStateOf(0) }
    var questionIndex by remember { mutableIntStateOf(0) }
    var syncLabel by remember { mutableStateOf("All changes saved") }
    val scope = rememberCoroutineScope()
    val latestAnswers by rememberUpdatedState(answers)
    val latestReview by rememberUpdatedState(markedForReview)
    val latestIndex by rememberUpdatedState(questionIndex)

    fun saveLocal(current: TestDetail, active: TestAttempt, selectedAnswers: Map<String, Int>, review: Set<String>, index: Int) {
        val testJson = JSONObject().put("id",current.id).put("title",current.title).put("description",current.description)
            .put("duration_minutes",current.duration).put("total_marks",current.totalMarks)
            .put("negative_marking",current.negativeMarking).put("pass_marks",current.passMarks).put("max_attempts",current.maxAttempts)
        val questionArray = JSONArray()
        current.questions.forEach { q ->
            val opts = JSONArray(); q.options.forEach { opts.put(it) }
            questionArray.put(JSONObject().put("id",q.id).put("question_text",q.text).put("options",opts).put("marks",q.marks))
        }
        val answerJson = JSONObject(); selectedAnswers.forEach { (id,value) -> answerJson.put(id,value) }
        val reviewJson = JSONArray(); review.forEach { reviewJson.put(it) }
        val cached = JSONObject().put("test",testJson).put("questions",questionArray)
            .put("attemptId",active.id).put("startedAt",active.startedAt).put("mode",active.mode)
            .put("answers",answerJson).put("markedForReview",reviewJson).put("currentQuestionIndex",index)
        prefs.edit().putString(cacheKey,cached.toString()).apply()
    }

    fun loadTests() {
        scope.launch {
            loading = true; error = ""
            try {
                val json = apiJson("https://drs-study-world-api.gyarasigujjar57.workers.dev", "/v1/tests", accessToken)
                val array = json.optJSONArray("tests")
                tests = buildList {
                    for (i in 0 until (array?.length() ?: 0)) {
                        val item = array?.optJSONObject(i) ?: continue
                        add(TestSummary(item.optString("id"), item.optString("title"), item.optString("description"),
                            item.optInt("duration_minutes"), item.optInt("total_marks"), item.optInt("unlocked") == 1,
                            item.optString("course_title")))
                    }
                }
            } catch (e: Exception) { error = e.message ?: "Tests load nahi hue." }
            finally { loading = false }
        }
    }

    LaunchedEffect(accessToken) {
        val cached = prefs.getString(cacheKey,null)
        if (!cached.isNullOrBlank()) runCatching {
            val json=JSONObject(cached)
            val detail=parseTestDetail(json)
            val a=TestAttempt(json.getString("attemptId"),json.optLong("startedAt"),json.optString("mode","exam"))
            val saved=json.optJSONObject("answers")?:JSONObject()
            answers=buildMap { saved.keys().forEach { key -> put(key,saved.optInt(key)) } }
            val review=json.optJSONArray("markedForReview")?:JSONArray()
            markedForReview=buildSet { for(i in 0 until review.length()) add(review.optString(i)) }
            questionIndex=json.optInt("currentQuestionIndex").coerceIn(0,(detail.questions.size-1).coerceAtLeast(0))
            selected=detail; attempt=a
            syncLabel="Offline copy loaded — checking server sync"
        }
        loadTests()
    }

    suspend fun submitAttempt(current: TestDetail, active: TestAttempt, selectedAnswers: Map<String, Int>) {
        val payload = JSONObject()
        val answerObject = JSONObject()
        selectedAnswers.forEach { (id, value) -> answerObject.put(id, value) }
        payload.put("answers", answerObject)
        val json = apiJson(
            "https://drs-study-world-api.gyarasigujjar57.workers.dev",
            "/v1/tests/${current.id}/attempts/${active.id}/submit", accessToken, "POST", payload
        )
        val r = json.getJSONObject("result")
        val reviewArray = json.optJSONArray("review")
        val review = buildList {
            for (i in 0 until (reviewArray?.length() ?: 0)) {
                val q = reviewArray?.optJSONObject(i) ?: continue
                val opts = q.optJSONArray("options")
                add(TestReview(q.optString("questionText"), buildList {
                    for (j in 0 until (opts?.length() ?: 0)) add(opts?.optString(j).orEmpty())
                }, if (q.isNull("selectedOption")) null else q.optInt("selectedOption"),
                    q.optInt("correctOption"), q.optString("explanation")))
            }
        }
        result = TestResult(r.optDouble("score"), r.optDouble("totalMarks"), r.optInt("correctCount"),
            r.optInt("incorrectCount"), r.optInt("unansweredCount"), r.optDouble("accuracy"),
            r.optBoolean("passed"), review)
        attempt = null
        prefs.edit().remove(cacheKey).apply()
    }

    LaunchedEffect(attempt?.id, selected?.duration, attempt?.startedAt, attempt?.mode) {
        val active = attempt
        val current = selected
        if (active != null && current != null && active.mode=="exam" && current.duration > 0) {
            remaining = (current.duration * 60 - ((System.currentTimeMillis()/1000L-active.startedAt).toInt())).coerceAtLeast(0)
            while (remaining > 0 && attempt?.id == active.id) {
                delay(1000)
                remaining = (current.duration * 60 - ((System.currentTimeMillis()/1000L-active.startedAt).toInt())).coerceAtLeast(0)
            }
            if (remaining <= 0 && attempt?.id == active.id && result == null) {
                runCatching { submitAttempt(current, active, latestAnswers) }
                    .onFailure { error = eMessage(it,"Auto submit failed.") }
            }
        }
    }

    val active = selected
    val running = attempt
    val finalResult = result

    LaunchedEffect(running?.id, answers, markedForReview, questionIndex) {
        val current=active
        val live=running
        if(current!=null && live!=null) {
            saveLocal(current,live,answers,markedForReview,questionIndex)
            delay(450)
            val payload=JSONObject()
            val answerJson=JSONObject(); answers.forEach { (id,value)->answerJson.put(id,value) }
            val reviewJson=JSONArray(); markedForReview.forEach { reviewJson.put(it) }
            payload.put("answers",answerJson).put("markedForReview",reviewJson).put("currentQuestionIndex",questionIndex)
            try {
                apiJson("https://drs-study-world-api.gyarasigujjar57.workers.dev",
                    "/v1/tests/${current.id}/attempts/${live.id}",accessToken,"PUT",payload)
                syncLabel="Synced securely"
            } catch (_: Exception) {
                syncLabel="Saved on this device • server sync pending"
            }
        }
    }

    Column(Modifier.fillMaxSize().background(ExamBg).padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        if (finalResult != null && active != null) {
            Text("TEST RESULT", color = ExamGold, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            Text(active.title, color = ExamText, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = ExamPanel)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (finalResult.passed) "PASSED" else "RESULT", color = if (finalResult.passed) Color(0xFF83E0BB) else ExamGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("${finalResult.score} / ${finalResult.total}", color = ExamText, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Accuracy: ${finalResult.accuracy}%   •   Correct: ${finalResult.correct}   •   Wrong: ${finalResult.incorrect}   •   Skipped: ${finalResult.unanswered}", color = ExamMuted, fontSize = 11.sp)
                }
            }
            Text("Answer Review", color = ExamText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(finalResult.review.size) { i ->
                    val item = finalResult.review[i]
                    Card(colors = CardDefaults.cardColors(containerColor = ExamPanel), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${i + 1}. ${item.question}", color = ExamText, fontWeight = FontWeight.SemiBold)
                            Text("Correct answer: ${item.options.getOrNull(item.correct) ?: "Unavailable"}", color = Color(0xFF83E0BB), fontSize = 12.sp)
                            Text("Your answer: ${item.selected?.let { item.options.getOrNull(it) } ?: "Not attempted"}", color = ExamMuted, fontSize = 12.sp)
                            if (item.explanation.isNotBlank()) Text(item.explanation, color = ExamMuted, fontSize = 12.sp)
                        }
                    }
                }
            }
            Button(onClick = { selected = null; result = null; answers = emptyMap(); markedForReview=emptySet(); loadTests() }, modifier = Modifier.fillMaxWidth()) { Text("Back to Test Center") }
        } else if (active != null && running != null) {
            Text(if(running.mode=="practice") "PRACTICE SESSION" else "EXAM IN PROGRESS", color = ExamBlue, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.ExtraBold)
            Text(active.title, color = ExamText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (running.mode=="exam" && active.duration > 0) Text("Time left: ${remaining / 60}:${(remaining % 60).toString().padStart(2, '0')}", color = if (remaining < 60) Color(0xFFFF8C9D) else ExamGold, fontWeight = FontWeight.Bold)
            Text(syncLabel,color=ExamMuted,fontSize=10.sp)
            LinearProgressIndicator(progress = { (questionIndex + 1).toFloat() / active.questions.size.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth())
            Text("QUESTION ${questionIndex + 1} / ${active.questions.size}", color = ExamMuted, fontSize = 11.sp)
            Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
                active.questions.indices.chunked(5).forEach { group ->
                    Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        group.forEach { idx ->
                            val qid=active.questions[idx].id
                            val answered=answers.containsKey(qid)
                            val flagged=markedForReview.contains(qid)
                            val bg=when { flagged -> Color(0xFF72552A); answered -> Color(0xFF15523F); else -> ExamPanel }
                            Box(Modifier.weight(1f).height(34.dp).background(bg,RoundedCornerShape(8.dp)).clickable { questionIndex=idx },contentAlignment=Alignment.Center) {
                                Text("${idx+1}",color=ExamText,fontSize=11.sp,fontWeight=FontWeight.Bold)
                            }
                        }
                        repeat(5-group.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            val question = active.questions.getOrNull(questionIndex)
            if (question != null) {
                Card(Modifier.weight(1f).fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = ExamPanel)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Text(question.text, color = ExamText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        question.options.forEachIndexed { index, option ->
                            Row(
                                Modifier.fillMaxWidth().background(if (answers[question.id] == index) Color(0xFF183C5B) else Color(0xFF172A43), RoundedCornerShape(13.dp))
                                    .clickable { answers = answers + (question.id to index) }.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = answers[question.id] == index, onClick = { answers = answers + (question.id to index) })
                                Text(option, color = ExamText, fontSize = 13.sp)
                            }
                        }
                    }
                }
                OutlinedButton(onClick={markedForReview=if(markedForReview.contains(question.id)) markedForReview-question.id else markedForReview+question.id},modifier=Modifier.fillMaxWidth()) {
                    Text(if(markedForReview.contains(question.id)) "Remove Review Mark" else "Mark for Review")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { questionIndex = (questionIndex - 1).coerceAtLeast(0) }, enabled = questionIndex > 0, modifier = Modifier.weight(1f)) { Text("Previous") }
                    Button(onClick = { questionIndex = (questionIndex + 1).coerceAtMost(active.questions.lastIndex) }, enabled = questionIndex < active.questions.lastIndex, modifier = Modifier.weight(1f)) { Text("Next") }
                }
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            try { submitAttempt(active, running, answers) }
                            catch (e: Exception) { error = e.message ?: "Submit nahi hua." }
                            finally { loading = false }
                        }
                    },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (loading) "Submitting..." else "Submit Test") }
            }
        } else if (active != null) {
            Text("TEST INSTRUCTIONS", color = ExamGold, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            Text(active.title, color = ExamText, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text(active.description, color = ExamMuted, fontSize = 12.sp)
            Card(colors = CardDefaults.cardColors(containerColor = ExamPanel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${active.questions.size} Questions", color = ExamText)
                    Text("Duration: ${if (active.duration > 0) "${active.duration} minutes" else "No time limit"}", color = ExamMuted, fontSize = 12.sp)
                    Text("Total marks: ${active.totalMarks}", color = ExamMuted, fontSize = 12.sp)
                    Text("Negative marking: ${active.negativeMarking}", color = ExamMuted, fontSize = 12.sp)
                    Text("Maximum attempts: ${active.maxAttempts}", color = ExamMuted, fontSize = 12.sp)
                    Text("Choose Exam Mode for the timer, or Practice Mode without a timer.",color=ExamMuted,fontSize=12.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    scope.launch {
                        loading = true; error = ""
                        try {
                            val payload=JSONObject().put("mode","exam")
                            val json = apiJson("https://drs-study-world-api.gyarasigujjar57.workers.dev", "/v1/tests/${active.id}/attempts", accessToken, "POST", payload)
                            attempt = TestAttempt(json.getString("attemptId"), json.optLong("startedAt"),json.optString("mode","exam"))
                            val saved=json.optJSONObject("answers")?:JSONObject()
                            answers=buildMap { saved.keys().forEach { key->put(key,saved.optInt(key)) } }
                            val review=json.optJSONArray("markedForReview")?:JSONArray()
                            markedForReview=buildSet { for(i in 0 until review.length()) add(review.optString(i)) }
                            questionIndex=json.optInt("currentQuestionIndex").coerceIn(0,(active.questions.size-1).coerceAtLeast(0))
                            result = null
                        } catch (e: Exception) { error = e.message ?: "Test start nahi hua." }
                        finally { loading = false }
                    }
                }, enabled = !loading && active.questions.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("Start Exam") }
                OutlinedButton(onClick = {
                    scope.launch {
                        loading = true; error = ""
                        try {
                            val payload=JSONObject().put("mode","practice")
                            val json = apiJson("https://drs-study-world-api.gyarasigujjar57.workers.dev", "/v1/tests/${active.id}/attempts", accessToken, "POST", payload)
                            attempt = TestAttempt(json.getString("attemptId"), json.optLong("startedAt"),json.optString("mode","practice"))
                            val saved=json.optJSONObject("answers")?:JSONObject()
                            answers=buildMap { saved.keys().forEach { key->put(key,saved.optInt(key)) } }
                            val review=json.optJSONArray("markedForReview")?:JSONArray()
                            markedForReview=buildSet { for(i in 0 until review.length()) add(review.optString(i)) }
                            questionIndex=json.optInt("currentQuestionIndex").coerceIn(0,(active.questions.size-1).coerceAtLeast(0))
                            result = null
                        } catch (e: Exception) { error = e.message ?: "Practice start nahi hua." }
                        finally { loading = false }
                    }
                }, enabled = !loading && active.questions.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("Practice Mode") }
            }
            OutlinedButton(onClick = { selected = null }, modifier = Modifier.fillMaxWidth()) { Text("Back to Tests") }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("DRS • EXAM ARENA", color = ExamBlue, fontSize = 10.sp, letterSpacing = 2.4.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Test Center", color = ExamText, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                }
                OutlinedButton(onClick = { loadTests() }, enabled = !loading) { Text("↻ Refresh") }
            }
            Text("Choose a test, track your time and review your performance.", color = ExamMuted, fontSize = 12.sp)
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF142A48))) {
                Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("READY WHEN YOU ARE", color = ExamBlue, fontSize = 9.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                        Text("Build consistency. Beat your best.", color = ExamText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Exam mode with timer • Practice mode without timer", color = ExamMuted, fontSize = 10.sp)
                    }
                    Text("✦", color = ExamGold, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (loading) CircularProgressIndicator(color = ExamBlue)
            if (tests.isEmpty() && !loading) Text("No published tests available right now.", color = ExamMuted, fontSize = 13.sp)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(tests.size) { i ->
                    val item = tests[i]
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable(enabled = item.unlocked) {
                            scope.launch {
                                loading = true; error = ""
                                try {
                                    val json = apiJson("https://drs-study-world-api.gyarasigujjar57.workers.dev", "/v1/tests/${item.id}", accessToken)
                                    selected = parseTestDetail(json)
                                } catch (e: Exception) { error = e.message ?: "Test details nahi mile." }
                                finally { loading = false }
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = ExamPanel)
                    ) {
                        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(item.title, color = ExamText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(item.courseTitle, color = ExamBlue, fontSize = 11.sp)
                            Text("${item.marks} marks • ${if (item.duration > 0) "${item.duration} min" else "No time limit"}", color = ExamMuted, fontSize = 11.sp)
                            Text(if (item.unlocked) "OPEN TEST  →" else "LOCKED • Course/Test access required", color = if (item.unlocked) Color(0xFF83E0BB) else ExamGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF9B9B), fontSize = 12.sp)
    }
}

private fun eMessage(error: Throwable, fallback: String): String = error.message ?: fallback

private data class LibraryBook(
    val id: String, val title: String, val author: String, val description: String,
    val category: String, val url: String, val unlocked: Boolean
)

@Composable
fun DigitalLibraryScreen(accessToken: String) {
    val context = LocalContext.current
    var books by remember { mutableStateOf<List<LibraryBook>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var pdfUrl by remember { mutableStateOf<String?>(null) }
    var pdfTitle by remember { mutableStateOf("") }

    LaunchedEffect(accessToken) {
        loading = true
        try {
            val json = apiJson("https://drs-study-world-api.gyarasigujjar57.workers.dev", "/v1/library/books", accessToken)
            val array = json.optJSONArray("books")
            books = buildList {
                for (i in 0 until (array?.length() ?: 0)) {
                    val item = array?.optJSONObject(i) ?: continue
                    add(LibraryBook(item.optString("id"), item.optString("title"), item.optString("author"),
                        item.optString("description"), item.optString("category"), item.optString("resource_url"),
                        item.optInt("unlocked") == 1))
                }
            }
        } catch (e: Exception) { error = e.message ?: "Library load nahi hui." }
        finally { loading = false }
    }

    if (pdfUrl != null) {
        StudyPdfViewer(pdfUrl!!, pdfTitle) { pdfUrl = null }
        return
    }

    Column(Modifier.fillMaxSize().background(ExamBg).padding(horizontal = 16.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("DIGITAL LIBRARY", color = ExamGold, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
        Text("Your Bookshelf", color = ExamText, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
        Text("Books and reading resources published by Admin.", color = ExamMuted, fontSize = 12.sp)
        if (loading) CircularProgressIndicator(color = ExamBlue)
        if (books.isEmpty() && !loading) Text("No published books available right now.", color = ExamMuted, fontSize = 13.sp)
        LazyVerticalGrid(columns = GridCells.Fixed(2), contentPadding = PaddingValues(bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            items(books) { book ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = book.unlocked && book.url.startsWith("https://")) {
                        val isPdf = book.url.substringBefore('?').endsWith(".pdf", true)
                        if (isPdf) { pdfTitle = book.title; pdfUrl = book.url }
                        else context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(book.url)))
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = ExamPanel)
                ) {
                    Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            Modifier.fillMaxWidth().height(116.dp).background(
                                Brush.linearGradient(listOf(Color(0xFF214E73), Color(0xFF302C5D), Color(0xFF5B3B54))),
                                RoundedCornerShape(13.dp)
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("DRS\nBOOK", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 22.sp)
                        }
                        Text(book.title, color = ExamText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(book.author.ifBlank { book.category }, color = ExamMuted, fontSize = 10.sp, maxLines = 1)
                        Text(if (book.unlocked) "OPEN BOOK ↗" else "LOCKED", color = if (book.unlocked) Color(0xFF83E0BB) else ExamGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF9B9B), fontSize = 12.sp)
    }
}


private data class TestHistoryItem(
    val id: String, val title: String, val status: String, val score: Double,
    val total: Double, val correct: Int, val incorrect: Int, val unanswered: Int, val submittedAt: Long
)

@Composable
private fun TestHistoryScreen(accessToken: String, onBack: () -> Unit) {
    var history by remember { mutableStateOf<List<TestHistoryItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun loadHistory() {
        scope.launch {
            loading = true; error = ""
            try {
                val json = apiJson("https://drs-study-world-api.gyarasigujjar57.workers.dev", "/v1/test-attempts", accessToken)
                val array = json.optJSONArray("attempts")
                history = buildList {
                    for (i in 0 until (array?.length() ?: 0)) {
                        val a = array?.optJSONObject(i) ?: continue
                        add(TestHistoryItem(a.optString("id"), a.optString("test_title"), a.optString("status"),
                            a.optDouble("score"), a.optDouble("total_marks"), a.optInt("correct_count"),
                            a.optInt("incorrect_count"), a.optInt("unanswered_count"), a.optLong("submitted_at")))
                    }
                }
            } catch (e: Exception) { error = e.message ?: "History load nahi hui." }
            finally { loading = false }
        }
    }
    LaunchedEffect(accessToken) { loadHistory() }
    Column(Modifier.fillMaxSize().background(ExamBg).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("YOUR RESULTS", color = ExamGold, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
        Text("Test History", color = ExamText, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
        Text("Pichhle submitted tests aur unke marks.", color = ExamMuted, fontSize = 12.sp)
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Back to Test Center") }
        if (loading) CircularProgressIndicator(color = ExamBlue)
        if (!loading && history.isEmpty()) Text("Abhi koi submitted test result nahi hai.", color = ExamMuted, fontSize = 13.sp)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(history.size) { index ->
                val item = history[index]
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = ExamPanel), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(item.title, color = ExamText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("${item.score} / ${item.total} marks", color = ExamGold, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Correct ${item.correct}  •  Wrong ${item.incorrect}  •  Skipped ${item.unanswered}", color = ExamMuted, fontSize = 11.sp)
                        Text("Status: ${item.status.uppercase()}"+if (item.submittedAt > 0) "  •  "+java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date(item.submittedAt * 1000)) else "", color = ExamMuted, fontSize = 10.sp)
                    }
                }
            }
        }
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF9B9B), fontSize = 12.sp)
    }
}


private data class StudentAnnouncement(
    val id: String, val title: String, val message: String, val createdAt: Long, val read: Boolean
)

@Composable
fun AnnouncementsScreen(accessToken: String) {
    var announcements by remember { mutableStateOf<List<StudentAnnouncement>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    suspend fun refresh() {
        loading = true
        try {
            val json = apiJson("https://drs-study-world-api.gyarasigujjar57.workers.dev", "/v1/announcements", accessToken)
            val array = json.optJSONArray("announcements")
            announcements = buildList {
                for (i in 0 until (array?.length() ?: 0)) {
                    val item = array?.optJSONObject(i) ?: continue
                    add(StudentAnnouncement(item.optString("id"), item.optString("title"), item.optString("message"),
                        item.optLong("created_at"), item.optInt("is_read") == 1))
                }
            }
            error = null
        } catch (e: Exception) { error = e.message ?: "Announcements load nahi ho sake." }
        loading = false
    }
    LaunchedEffect(accessToken) { refresh() }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ExamBg),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ANNOUNCEMENTS", color = ExamGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text("Study World Updates", color = ExamText, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Admin ke important messages", color = ExamMuted, fontSize = 12.sp)
                }
                OutlinedButton(onClick = { scope.launch { refresh() } }) { Text("Refresh") }
            }
        }
        if (loading) item { CircularProgressIndicator(color = ExamBlue) }
        error?.let { message -> item { Text(message, color = Color(0xFFFF9B9B), fontSize = 12.sp) } }
        if (!loading && announcements.isEmpty() && error == null) item {
            Card(colors = CardDefaults.cardColors(containerColor = ExamPanel), shape = RoundedCornerShape(18.dp)) {
                Text("Abhi koi announcement nahi hai.", color = ExamMuted, modifier = Modifier.padding(18.dp))
            }
        }
        announcements.forEach { announcement ->
            item(key = announcement.id) {
                Card(colors = CardDefaults.cardColors(containerColor = ExamPanel), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(announcement.title, color = ExamText, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (!announcement.read) Text("NEW", color = ExamGold, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Text(announcement.message, color = ExamMuted, fontSize = 13.sp, lineHeight = 19.sp)
                        if (!announcement.read) {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    try {
                                        apiJson("https://drs-study-world-api.gyarasigujjar57.workers.dev",
                                            "/v1/announcements/${announcement.id}/read", accessToken, "POST", JSONObject())
                                        announcements = announcements.map { if (it.id == announcement.id) it.copy(read = true) else it }
                                    } catch (e: Exception) { error = e.message ?: "Read status update nahi hua." }
                                }
                            }) { Text("Mark as read") }
                        } else Text("Read", color = Color(0xFF72D6AD), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}


private data class TimetableEntry(
    val id: String, val title: String, val description: String, val day: Int,
    val start: String, val end: String, val course: String
)

@Composable
fun StudentTimetableScreen(accessToken: String) {
    var entries by remember { mutableStateOf<List<TimetableEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    suspend fun refresh() {
        loading = true
        try {
            val json = apiJson("https://drs-study-world-api.gyarasigujjar57.workers.dev", "/v1/timetable", accessToken)
            val array = json.optJSONArray("entries")
            entries = buildList {
                for (i in 0 until (array?.length() ?: 0)) {
                    val item = array?.optJSONObject(i) ?: continue
                    add(TimetableEntry(item.optString("id"), item.optString("title"), item.optString("description"),
                        item.optInt("day_of_week"), item.optString("start_time"), item.optString("end_time"),
                        item.optString("course_title", "General")))
                }
            }
            error = null
        } catch (e: Exception) { error = e.message ?: "Timetable load nahi hua." }
        loading = false
    }
    LaunchedEffect(accessToken) { refresh() }
    val dayNames = listOf("", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ExamBg),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("WEEKLY PLAN", color = ExamGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text("My Timetable", color = ExamText, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Institute aur course ka weekly schedule", color = ExamMuted, fontSize = 12.sp)
                }
                OutlinedButton(onClick = { scope.launch { refresh() } }) { Text("Refresh") }
            }
        }
        if (loading) item { CircularProgressIndicator(color = ExamBlue) }
        error?.let { msg -> item { Text(msg, color = Color(0xFFFF9B9B), fontSize = 12.sp) } }
        if (!loading && entries.isEmpty() && error == null) item {
            Card(colors = CardDefaults.cardColors(containerColor = ExamPanel), shape = RoundedCornerShape(18.dp)) {
                Text("Abhi timetable publish nahi hua hai.", color = ExamMuted, modifier = Modifier.padding(18.dp))
            }
        }
        entries.groupBy { it.day }.toSortedMap().forEach { (day, sessions) ->
            item {
                Text(dayNames.getOrElse(day) { "Day $day" }.uppercase(), color = ExamGold,
                    fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.3.sp)
            }
            items(sessions.size) { sessionIndex ->
                val entry = sessions[sessionIndex]
                Card(colors = CardDefaults.cardColors(containerColor = ExamPanel), shape = RoundedCornerShape(18.dp)) {
                    Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(82.dp)) {
                            Text(entry.start, color = ExamBlue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(entry.end, color = ExamMuted, fontSize = 11.sp)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(entry.title, color = ExamText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            if (entry.description.isNotBlank()) Text(entry.description, color = ExamMuted, fontSize = 12.sp)
                            Text(entry.course.ifBlank { "General" }, color = ExamGold, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}
