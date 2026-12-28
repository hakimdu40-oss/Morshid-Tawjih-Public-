package dz.morshid.tawjih

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class FollowUpEntry(val student: String, val date: String, val kind: String, val notes: String, val recommendation: String)

@Composable
fun FollowUpScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val entries = remember { mutableStateListOf<FollowUpEntry>().apply { addAll(loadFollowUps(context)) } }
    var student by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("مقابلة فردية") }
    var notes by remember { mutableStateOf("") }
    var recommendation by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var editingEntry by remember { mutableStateOf<FollowUpEntry?>(null) }
    var editStudent by remember { mutableStateOf("") }
    var editDate by remember { mutableStateOf("") }
    var editKind by remember { mutableStateOf("مقابلة فردية") }
    var editNotes by remember { mutableStateOf("") }
    var editRecommendation by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("بطاقات المتابعة والتوجيه", color = Color(0xFF103B55), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("الرئيسية") }
        }
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("تسجيل متابعة جديدة", color = Color(0xFF087E8B), fontWeight = FontWeight.Bold)
                OutlinedTextField(student, { student = it }, label = { Text("اسم التلميذ") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(date, { date = it }, label = { Text("التاريخ (مثال: 28/12/2026)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text("نوع المتابعة", color = Color(0xFF526674), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("مقابلة فردية", "اتصال بالولي", "متابعة دراسية").forEach { option ->
                        FilterChip(selected = kind == option, onClick = { kind = option }, label = { Text(option, fontSize = 10.sp) })
                    }
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("الملاحظات") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                OutlinedTextField(recommendation, { recommendation = it }, label = { Text("التوصيات والإجراءات") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                Button(onClick = {
                    if (student.isBlank() || date.isBlank() || notes.isBlank()) error = "أدخل اسم التلميذ والتاريخ والملاحظات."
                    else {
                        entries.add(0, FollowUpEntry(student.trim(), date.trim(), kind, notes.trim(), recommendation.trim()))
                        saveFollowUps(context, entries)
                        student = ""; date = ""; notes = ""; recommendation = ""; kind = "مقابلة فردية"; error = ""
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = "إضافة"); Spacer(Modifier.width(6.dp)); Text("حفظ بطاقة المتابعة")
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = Icons.Default.EventNote, contentDescription = "سجل المتابعات", tint = Color(0xFF087E8B), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("سجل المتابعات (${entries.size})", color = Color(0xFF103B55), fontWeight = FontWeight.ExtraBold)
        }
        if (entries.isEmpty()) Text("لا توجد بطاقات بعد. أضف أول متابعة من النموذج أعلاه.", color = Color.Gray, fontSize = 13.sp)
        else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.weight(1f)) {
                items(entries) { entry ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
                        Row(Modifier.fillMaxWidth().padding(11.dp), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(entry.student, color = Color(0xFF103B55), fontWeight = FontWeight.ExtraBold)
                                Text("${entry.date} • ${entry.kind}", color = Color(0xFF087E8B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text("الملاحظات: ${entry.notes}", color = Color(0xFF526674), fontSize = 12.sp)
                                if (entry.recommendation.isNotBlank()) Text("التوصيات: ${entry.recommendation}", color = Color(0xFF526674), fontSize = 12.sp)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(onClick = {
                                    editingEntry = entry
                                    editStudent = entry.student
                                    editDate = entry.date
                                    editKind = entry.kind
                                    editNotes = entry.notes
                                    editRecommendation = entry.recommendation
                                }) { Icon(Icons.Default.Edit, "تعديل البطاقة", tint = Color(0xFF087E8B)) }
                                IconButton(onClick = { entries.remove(entry); saveFollowUps(context, entries) }) {
                                    Icon(Icons.Default.DeleteOutline, "حذف البطاقة", tint = Color(0xFFB34D5A))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    editingEntry?.let { original ->
        AlertDialog(
            onDismissRequest = { editingEntry = null },
            title = { Text("تعديل بطاقة المتابعة", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    OutlinedTextField(editStudent, { editStudent = it }, label = { Text("اسم التلميذ") }, singleLine = true)
                    OutlinedTextField(editDate, { editDate = it }, label = { Text("التاريخ") }, singleLine = true)
                    Text("نوع المتابعة", color = Color(0xFF526674), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("مقابلة فردية", "اتصال بالولي", "متابعة دراسية").forEach { option ->
                            FilterChip(selected = editKind == option, onClick = { editKind = option }, label = { Text(option, fontSize = 9.sp) })
                        }
                    }
                    OutlinedTextField(editNotes, { editNotes = it }, label = { Text("الملاحظات") }, minLines = 2)
                    OutlinedTextField(editRecommendation, { editRecommendation = it }, label = { Text("التوصيات والإجراءات") }, minLines = 2)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (editStudent.isNotBlank() && editDate.isNotBlank() && editNotes.isNotBlank()) {
                        val index = entries.indexOf(original)
                        if (index >= 0) entries[index] = FollowUpEntry(editStudent.trim(), editDate.trim(), editKind, editNotes.trim(), editRecommendation.trim())
                        saveFollowUps(context, entries)
                        editingEntry = null
                    }
                }) { Text("حفظ التعديل") }
            },
            dismissButton = { TextButton(onClick = { editingEntry = null }) { Text("إلغاء") } }
        )
    }
}

private fun loadFollowUps(context: Context): List<FollowUpEntry> = try {
    val raw = context.getSharedPreferences("morshid_data", Context.MODE_PRIVATE).getString("follow_ups", "[]") ?: "[]"
    val array = JSONArray(raw)
    buildList {
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            add(FollowUpEntry(item.optString("student"), item.optString("date"), item.optString("kind"), item.optString("notes"), item.optString("recommendation")))
        }
    }
} catch (_: Exception) { emptyList() }

private fun saveFollowUps(context: Context, entries: List<FollowUpEntry>) {
    val array = JSONArray()
    entries.forEach { entry ->
        array.put(JSONObject().apply {
            put("student", entry.student); put("date", entry.date); put("kind", entry.kind)
            put("notes", entry.notes); put("recommendation", entry.recommendation)
        })
    }
    context.getSharedPreferences("morshid_data", Context.MODE_PRIVATE).edit().putString("follow_ups", array.toString()).apply()
}
