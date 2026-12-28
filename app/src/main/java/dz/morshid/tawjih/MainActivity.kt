package dz.morshid.tawjih

import android.os.Bundle
import android.content.Context
import android.net.Uri
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF103B55)
private val Teal = Color(0xFF087E8B)
private val Canvas = Color(0xFFF3F6F9)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MorshidApp() }
    }
}

data class Module(val title: String, val subtitle: String, val icon: ImageVector, val color: Color)
data class StudentRecord(val name: String, val level: String, val section: String, val gender: String, val repeat: Boolean, val average: Double, val hasAverage: Boolean = true, val birthDate: String = "")
data class TeacherMarkRecord(val studentId:String,val studentName:String,val level:String,val section:String,val subject:String,val continuous:Double?,val practical:Double?,val homework:Double?,val exam:Double?,val subjectAverage:Double?,val estimate:String)


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MorshidApp() {
    var selected by remember { mutableStateOf("الرئيسية") }
    val context = LocalContext.current
    val records = remember { mutableStateListOf<StudentRecord>().apply { addAll(loadRecords(context)) } }
    val teacherMarks = remember { mutableStateListOf<TeacherMarkRecord>().apply { addAll(loadTeacherMarks(context)) } }
    LaunchedEffect(records.toList()) { saveRecords(context, records) }
    val importCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: byteArrayOf()
                val isExcel = bytes.size > 2 && ((bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) || (bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte()))
                val textContent = decodeImportText(bytes).removePrefix("\uFEFF").trimStart()
                val isHtml = textContent.startsWith("<") && (textContent.contains("<table", ignoreCase = true) || textContent.contains("<html", ignoreCase = true) || textContent.contains("<!doctype", ignoreCase = true))
                val imported = when {
                    isExcel -> parseStudentExcel(bytes)
                    isHtml -> parseStudentHtml(textContent)
                    else -> parseStudentCsv(decodeImportText(bytes))
                }
                val known = records.map(::studentDuplicateKey).toMutableSet()
                val fresh = imported.filter { known.add(studentDuplicateKey(it)) }
                records.addAll(fresh)
                Toast.makeText(context, "قراءة ${imported.size} • إضافة ${fresh.size} • مكرر ${imported.size - fresh.size}", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "تعذر قراءة الملف: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    // Allow selecting many independent workbooks in one operation (100+ files supported).
    val analysisDocumentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        var totalRead = 0
        var totalAdded = 0
        val failures = mutableListOf<String>()
        uris.forEachIndexed { index, uri ->
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("تعذر فتح الملف")
                val raw = decodeImportText(bytes).removePrefix("\uFEFF").trimStart()
                val excel = bytes.size > 2 && ((bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) || (bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte()))
                val parsed = when { excel -> parseStudentExcel(bytes); raw.startsWith("<") -> parseStudentHtml(raw); else -> parseStudentCsv(raw) }
                val known = records.map(::studentDuplicateKey).toMutableSet()
                val fresh = parsed.filter { known.add(studentDuplicateKey(it)) }
                records.addAll(fresh)
                totalRead += parsed.size
                totalAdded += fresh.size
                val folder = java.io.File(context.filesDir, "imports/analysis_results").apply { mkdirs() }
                val display = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if(c.moveToFirst()) c.getString(0) else null } ?: "analysis-$index"
                java.io.File(folder, "${System.currentTimeMillis()}-$index-" + display.replace(Regex("[^\\p{L}\\p{N}._-]"), "_")).writeBytes(bytes)
            } catch (e: Exception) { failures.add("ملف ${index + 1}: ${e.message ?: "خطأ"}") }
        }
        Toast.makeText(context, "قُرئت $totalRead نتيجة، أضيف $totalAdded تلميذ، تعذر تحليل ${failures.size} ملف", Toast.LENGTH_LONG).show()
    }
    val teacherBookingLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) try {
            importTeacherBookingDocuments(context, uris)
            teacherMarks.clear()
            teacherMarks.addAll(loadTeacherMarks(context))
            Toast.makeText(context, "تم استيراد وتحليل الملفات. السجلات الحالية: ${teacherMarks.size}", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            teacherMarks.clear()
            teacherMarks.addAll(loadTeacherMarks(context))
            Toast.makeText(context, "تم حفظ ما أمكن تحليله. ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    val reportExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) try {
            val graded = records.filter { it.hasAverage }
            val passed = graded.count { it.average >= 10.0 }
            val lines = mutableListOf("\uFEFFالمؤشر;القيمة")
            lines.add("إجمالي التلاميذ;${records.size}")
            lines.add("ذوو المعدلات;${graded.size}")
            lines.add("الناجحون;$passed")
            lines.add("نسبة النجاح;${if (graded.isEmpty()) "غير متاح" else String.format("%.1f%%", passed * 100.0 / graded.size)}")
            lines.add("المعدل العام;${if (graded.isEmpty()) "غير متاح" else String.format("%.2f", graded.map { it.average }.average())}")
            lines.add("ذكور;${records.count { it.gender == "ذكر" }}")
            lines.add("إناث;${records.count { it.gender == "أنثى" }}")
            lines.add("معيدون;${records.count { it.repeat }}")
            records.groupBy { it.level + " - " + it.section }.toSortedMap().forEach { (group, students) ->
                val marks = students.filter { it.hasAverage }
                val success = marks.count { it.average >= 10.0 }
                lines.add("المجموعة: $group;${students.size}")
                lines.add("نسبة النجاح - $group;${if (marks.isEmpty()) "غير متاح" else String.format("%.1f%%", success * 100.0 / marks.size)}")
            }
            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(lines.joinToString("\r\n")) }
            Toast.makeText(context, "تم تصدير التقرير الإحصائي", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "تعذر تصدير التقرير: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(recordsToCsv(records)) }
                Toast.makeText(context, "تم تصدير البيانات بنجاح", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "تعذر حفظ الملف: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    val backupExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) try {
            val backup = JSONObject()
            val students = JSONArray()
            records.forEach { s -> students.put(JSONObject().apply {
                put("name", s.name); put("level", s.level); put("section", s.section)
                put("gender", s.gender); put("repeat", s.repeat); put("average", s.average); put("hasAverage", s.hasAverage); put("birthDate", s.birthDate)
            }) }
            backup.put("students", students)
            val followUps = context.getSharedPreferences("morshid_data", Context.MODE_PRIVATE).getString("follow_ups", "[]") ?: "[]"
            backup.put("follow_ups", JSONArray(followUps))
            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(backup.toString(2)) }
            Toast.makeText(context, "تم إنشاء النسخة الاحتياطية", Toast.LENGTH_LONG).show()
        } catch (e: Exception) { Toast.makeText(context, "تعذر إنشاء النسخة: ${e.message}", Toast.LENGTH_LONG).show() }
    }
    val backupImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) try {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: "{}"
            val backup = JSONObject(raw)
            val students = backup.optJSONArray("students") ?: JSONArray()
            val restored = buildList {
                for (i in 0 until students.length()) {
                    val item = students.getJSONObject(i)
                    add(StudentRecord(item.optString("name"), item.optString("level"), item.optString("section"),
                        item.optString("gender", "غير محدد"), item.optBoolean("repeat", false),
                        item.optDouble("average", 0.0), item.optBoolean("hasAverage", false), item.optString("birthDate", "")))
                }
            }
            records.clear(); records.addAll(restored)
            val followUps = backup.optJSONArray("follow_ups") ?: JSONArray()
            context.getSharedPreferences("morshid_data", Context.MODE_PRIVATE).edit().putString("follow_ups", followUps.toString()).apply()
            Toast.makeText(context, "تم استرجاع ${restored.size} تلميذاً والنسخة الاحتياطية", Toast.LENGTH_LONG).show()
        } catch (e: Exception) { Toast.makeText(context, "ملف النسخة غير صالح: ${e.message}", Toast.LENGTH_LONG).show() }
    }
    val modules = listOf(
        Module("تحليل النتائج", "إحصاءات حسب المستوى والشعبة والجنس", Icons.Default.BarChart, Color(0xFF087E8B)),
        Module("تحليل نقاط المواد", "متوسطات المواد والنجاح حسب القسم", Icons.Default.Assessment, Color(0xFF5B6DB1)),
        Module("استيراد الملفات", "Excel وملفات حجز النقاط", Icons.Default.FileUpload, Color(0xFF3568B8)),
        Module("المتابعة والتوجيه", "بطاقات متابعة التلاميذ", Icons.Default.AssignmentInd, Color(0xFF8A55A2)),
        Module("الإعلام المدرسي", "معلومات ومسارات التوجيه", Icons.Default.School, Color(0xFFB47724)),
        Module("التقارير", "إعداد وطباعة التقارير", Icons.Default.Description, Color(0xFF467C5A)),
        Module("OCR و OMR", "قراءة الوثائق والاستمارات", Icons.Default.DocumentScanner, Color(0xFFB34D5A))
    )
    MaterialTheme(colorScheme = lightColorScheme(primary = Navy, secondary = Teal, background = Canvas)) {
        Scaffold(containerColor = Canvas, topBar = {
            TopAppBar(title = { Column {
                Text("مرشد التوجيه", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                Text("فضاء مستشار التوجيه والإرشاد المدرسي والمهني", color = Color.White.copy(alpha = .86f), fontSize = 11.sp)
            } }, navigationIcon = { Box(Modifier.padding(start = 12.dp).size(42.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .15f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MenuBook, null, tint = Color.White, modifier = Modifier.size(25.dp))
            } }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Navy))
        }, bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(selected == "الرئيسية", { selected = "الرئيسية" }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("الرئيسية") })
                NavigationBarItem(selected == "تحليل النتائج", { selected = "تحليل النتائج" }, icon = { Icon(Icons.Default.BarChart, null) }, label = { Text("التحليل") })
                NavigationBarItem(selected == "حول التطبيق", { selected = "حول التطبيق" }, icon = { Icon(Icons.Default.Info, null) }, label = { Text("حول") })
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(14.dp))
                when {
                    selected == "حول التطبيق" -> AboutScreen()
                    selected == "تحليل نقاط المواد" -> TeacherMarksScreen(teacherMarks, onBack = { selected = "الرئيسية" })
                    selected == "تحليل النتائج" -> AnalysisScreen(records, onBack = { selected = "الرئيسية" }, onImport = { importCsvLauncher.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) }, onExport = { exportCsvLauncher.launch("morshid-students.csv") }, onBackupExport = { backupExportLauncher.launch("morshid-backup.json") }, onBackupImport = { backupImportLauncher.launch(arrayOf("application/json", "text/*")) })
                    selected == "المتابعة والتوجيه" -> FollowUpScreen(onBack = { selected = "الرئيسية" })
                    selected == "التقارير" -> ReportsScreen(records, onBack = { selected = "الرئيسية" }, onExport = { reportExportLauncher.launch("morshid-statistical-report.csv") })
                    selected == "الإعلام المدرسي" -> GuidanceInfoScreen(onBack = { selected = "الرئيسية" })
                    selected == "OCR و OMR" -> ScannerHubScreen(onBack = { selected = "الرئيسية" })
                    selected != "الرئيسية" -> ModuleScreen(
                        selected, records.size,
                        onBack = { selected = "الرئيسية" },
                        onImport = { importCsvLauncher.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) },
                        onImportAnalysis = { analysisDocumentLauncher.launch(arrayOf("*/*")) },
                        onImportTeacherBooking = { teacherBookingLauncher.launch(arrayOf("*/*")) }
                    )
                    else -> {
                        Card(
                            modifier = Modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(26.dp)),
                            shape = RoundedCornerShape(26.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
                        ) {
                            Box(Modifier.background(Brush.linearGradient(listOf(Color(0xFF103B55), Color(0xFF087E8B), Color(0xFF20A6A0))))) {
                                Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(112.dp).clip(RoundedCornerShape(40.dp)).background(Color.White.copy(alpha = .07f)))
                                Column(Modifier.fillMaxWidth().padding(22.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("فضاؤك المهني", color = Color.White.copy(alpha = .88f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.weight(1f))
                                        Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFFFFD166), modifier = Modifier.size(23.dp))
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text("مرحباً بك 👋", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 25.sp)
                                    Text("كل أدوات التوجيه في مكان واحد", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Text("تابع التلاميذ، حلّل النتائج، وأنجز تقاريرك بسهولة.", color = Color.White.copy(alpha = .9f), fontSize = 13.sp, lineHeight = 19.sp)
                                    Spacer(Modifier.height(16.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(50.dp)).background(Color.White.copy(alpha = .16f)).padding(horizontal = 12.dp, vertical = 7.dp)) {
                                        Icon(Icons.Default.Groups, null, tint = Color.White, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(7.dp))
                                        Text("${records.size} تلميذ في قاعدة العمل", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("اكتشف الخدمات", fontWeight = FontWeight.ExtraBold, color = Navy, fontSize = 20.sp)
                                Text("اختر الأداة التي تريد العمل بها", color = Color(0xFF788894), fontSize = 12.sp)
                            }
                            Spacer(Modifier.weight(1f))
                            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFFE2F3F2)).padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Text("6 خدمات", color = Teal, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(2),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            gridItems(modules) { module ->
                                Card(
                                    onClick = { selected = if (module.title == "تحليل النتائج") "تحليل النتائج" else module.title },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 154.dp).shadow(7.dp, RoundedCornerShape(22.dp)),
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp, pressedElevation = 1.dp)
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(15.dp)) {
                                        Row(verticalAlignment = Alignment.Top) {
                                            Box(
                                                Modifier.size(49.dp).shadow(5.dp, RoundedCornerShape(16.dp))
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(Brush.linearGradient(listOf(module.color.copy(alpha = .22f), module.color.copy(alpha = .08f)))),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(module.icon, null, tint = module.color, modifier = Modifier.size(27.dp))
                                            }
                                            Spacer(Modifier.weight(1f))
                                            Icon(Icons.Default.ChevronLeft, null, tint = Color(0xFFB4C0C8), modifier = Modifier.size(20.dp))
                                        }
                                        Spacer(Modifier.height(13.dp))
                                        Text(module.title, color = Navy, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                        Spacer(Modifier.height(5.dp))
                                        Text(module.subtitle, color = Color(0xFF687783), fontSize = 11.sp, lineHeight = 16.sp, minLines = 2)
                                        Spacer(Modifier.height(8.dp))
                                        Box(Modifier.width(32.dp).height(3.dp).clip(RoundedCornerShape(8.dp)).background(module.color.copy(alpha = .75f)))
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

@Composable
private fun AboutScreen() {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(20.dp)) {
            Text("مرشد التوجيه", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Navy)
            Spacer(Modifier.height(8.dp))
            Text("تطبيق مساعد لمستشاري التوجيه والإرشاد المدرسي والمهني في الجزائر.", fontSize = 16.sp)
            Spacer(Modifier.height(12.dp))
            Text("الإصدار 0.12.0 — تطوير مستمر", color = Teal, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AnalysisScreen(records: List<StudentRecord>, onBack: () -> Unit, onImport: () -> Unit, onExport: () -> Unit, onBackupExport: () -> Unit, onBackupImport: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var level by remember { mutableStateOf("الأولى ثانوي") }
    var section by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("ذكر") }
    var repeat by remember { mutableStateOf(false) }
    var average by remember { mutableStateOf("") }
    var birthDate by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    val recordsWithAverage = records.filter { it.hasAverage }
    val passed = recordsWithAverage.count { it.average >= 10.0 }
    val rate = if (recordsWithAverage.isEmpty()) 0.0 else passed * 100.0 / recordsWithAverage.size
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Analytics, null, tint = Teal, modifier = Modifier.size(25.dp))
                Spacer(Modifier.width(8.dp))
                Text("تحليل النتائج", color = Navy, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("الرئيسية") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.FileUpload, null); Spacer(Modifier.width(5.dp)); Text("استيراد Excel / CSV")
            }
            OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.FileDownload, null); Spacer(Modifier.width(5.dp)); Text("تصدير CSV")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onBackupExport, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Backup, null); Spacer(Modifier.width(5.dp)); Text("نسخ احتياطي") }
            OutlinedButton(onClick = onBackupImport, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Restore, null); Spacer(Modifier.width(5.dp)); Text("استرجاع نسخة") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard("عدد التلاميذ", records.size.toString(), Modifier.weight(1f), Icons.Default.Groups, Color(0xFF3568B8))
            StatCard("ناجحون", passed.toString(), Modifier.weight(1f), Icons.Default.CheckCircle, Color(0xFF2E8B57))
            StatCard("نسبة النجاح", String.format("%.1f%%", rate), Modifier.weight(1f), Icons.Default.TrendingUp, Color(0xFF087E8B))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PersonAddAlt1, null, tint = Teal, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(7.dp))
            Text("إضافة نتيجة تلميذ", color = Navy, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        OutlinedTextField(name, { name = it }, label = { Text("اسم التلميذ") }, leadingIcon = { Icon(Icons.Default.Person, null) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(level, { level = it }, label = { Text("المستوى") }, leadingIcon = { Icon(Icons.Default.School, null) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(section, { section = it }, label = { Text("الشعبة / القسم") }, leadingIcon = { Icon(Icons.Default.Groups, null) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = gender == "ذكر", onClick = { gender = "ذكر" }, label = { Text("ذكر") })
            FilterChip(selected = gender == "أنثى", onClick = { gender = "أنثى" }, label = { Text("أنثى") })
            FilterChip(selected = repeat, onClick = { repeat = !repeat }, label = { Text(if (repeat) "معيد" else "غير معيد") })
        }
        OutlinedTextField(birthDate, { birthDate = it }, label = { Text("تاريخ الميلاد (يوم/شهر/سنة) — مهم لتمييز المتشابهين") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(average, { average = it }, label = { Text("المعدل من 20") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        Button(onClick = {
            val mark = parseSchoolMark(average)
            if (name.isBlank() || section.isBlank() || mark == null || mark !in 0.0..20.0) {
                error = "أدخل الاسم والقسم ومعدلاً صحيحاً بين 0 و20."
            } else {
                val candidate = StudentRecord(name.trim(), level.trim(), section.trim(), gender, repeat, mark, birthDate = normalizeBirthDate(birthDate))
                val duplicate = records.any { studentDuplicateKey(it) == studentDuplicateKey(candidate) }
                if (duplicate) {
                    error = "هذا السجل مطابق للاسم وتاريخ الميلاد (أو الاسم والمستوى والقسم عند غياب التاريخ)."
                } else {
                    (records as? androidx.compose.runtime.snapshots.SnapshotStateList<StudentRecord>)?.add(
                        candidate
                    )
                    name = ""; section = ""; average = ""; birthDate = ""; repeat = false; error = ""
                }
            }
        }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("إضافة النتيجة") }
        Spacer(Modifier.height(8.dp))
        Text("تفصيل الإحصاءات", color = Navy, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        val levels = records.groupBy { it.level }.toSortedMap()
        val byGender = records.groupingBy { it.gender }.eachCount()
        val repeatCount = records.count { it.repeat }
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("حسب الجنس: ذكور " + (byGender["ذكر"] ?: 0) + " • إناث " + (byGender["أنثى"] ?: 0), color = Navy, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Text("المعيدون: " + repeatCount + " • غير المعيدين: " + (records.size - repeatCount), color = Navy, fontSize = 12.sp)
                levels.forEach { (key, value) ->
                    val graded = value.filter { it.hasAverage }
                    val success = graded.count { it.average >= 10.0 }
                    val pct = if (graded.isEmpty()) 0 else success * 100 / graded.size
                    Text(if (graded.isEmpty()) key + ": " + value.size + " تلميذ • لا توجد علامات" else key + ": " + value.size + " تلميذ • نجاح " + pct + "%", color = Color(0xFF526674), fontSize = 12.sp)
                }
                val sections = records.groupBy { it.section }.toSortedMap()
                if (sections.isNotEmpty()) {
                    Text("حسب الشعبة / القسم", color = Teal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    sections.forEach { (key, value) ->
                        val graded = value.filter { it.hasAverage }
                        val success = graded.count { it.average >= 10.0 }
                        val pct = if (graded.isEmpty()) 0 else success * 100 / graded.size
                        Text(if (graded.isEmpty()) key + ": " + value.size + " تلميذ • لا توجد علامات" else key + ": " + value.size + " تلميذ • نجاح " + pct + "%", color = Color(0xFF526674), fontSize = 12.sp)
                    }
                }
                val detailedGroups = records.groupBy { "${it.level} | ${it.section} | ${it.gender} | ${if (it.repeat) "معيد" else "غير معيد"}" }.toSortedMap()
                if (detailedGroups.isNotEmpty()) {
                    Spacer(Modifier.height(5.dp))
                    Text("تحليل مفصل حسب المستوى والشعبة والجنس والإعادة", color = Teal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    detailedGroups.forEach { (key, value) ->
                        val graded = value.filter { it.hasAverage }
                        val success = graded.count { it.average >= 10.0 }
                        val pct = if (graded.isEmpty()) 0.0 else success * 100.0 / graded.size
                        val avg = graded.map { it.average }.average()
                        Text(
                            if (graded.isEmpty()) "$key: ${value.size} • لا توجد علامات" else "$key: ${value.size} • نجاح ${String.format("%.1f", pct)}% • معدل ${String.format("%.2f", avg)}/20",
                            color = Color(0xFF526674), fontSize = 11.sp
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("النتائج المدخلة", color = Navy, fontWeight = FontWeight.Bold)
        OutlinedTextField(searchQuery, { searchQuery = it }, label = { Text("ابحث بالاسم أو القسم أو المستوى") }, modifier = Modifier.fillMaxWidth(), singleLine = true, leadingIcon = { Icon(Icons.Default.Search, null) })
        val filteredRecords = records.filter { it.name.contains(searchQuery, true) || it.section.contains(searchQuery, true) || it.level.contains(searchQuery, true) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            items(filteredRecords) { item ->
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, color = Navy, fontWeight = FontWeight.Bold)
                            Text("${item.level} • ${item.section} • ${item.gender} • ${if (item.repeat) "معيد" else "غير معيد"}", fontSize = 11.sp, color = Color.Gray)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(if (item.hasAverage) String.format("%.2f/20", item.average) else "لا توجد علامة", color = if (item.hasAverage && item.average >= 10) Teal else Color(0xFFB34D5A), fontWeight = FontWeight.ExtraBold)
                            IconButton(onClick = { (records as? androidx.compose.runtime.snapshots.SnapshotStateList<StudentRecord>)?.remove(item) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.DeleteOutline, "حذف السجل", tint = Color(0xFFB34D5A), modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportsScreen(records: List<StudentRecord>, onBack: () -> Unit, onExport: () -> Unit) {
    val graded = records.filter { it.hasAverage }
    val passed = graded.count { it.average >= 10.0 }
    val average = if (graded.isEmpty()) 0.0 else graded.map { it.average }.average()
    val boys = records.count { it.gender == "ذكر" }
    val girls = records.count { it.gender == "أنثى" }
    val repeats = records.count { it.repeat }
    val grouped = records.groupBy { it.level + " • " + it.section }.toSortedMap()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("التقرير الإحصائي", color = Navy, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ملخص قاعدة التلاميذ", color = Teal, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                Text("إجمالي التلاميذ: ${records.size}", color = Navy, fontWeight = FontWeight.Bold)
                Text("عدد التلاميذ ذوي المعدلات: ${graded.size}", color = Navy)
                Text("الناجحون (معدل 10/20 فما فوق): $passed", color = Navy)
                Text("نسبة النجاح: ${if (graded.isEmpty()) "—" else String.format("%.1f%%", passed * 100.0 / graded.size)}", color = Navy)
                Text("المعدل العام للتلاميذ ذوي العلامات: ${if (graded.isEmpty()) "—" else String.format("%.2f/20", average)}", color = Navy)
                Divider()
                Text("التوزيع حسب الجنس", color = Teal, fontWeight = FontWeight.Bold)
                Text("ذكور: $boys • إناث: $girls • غير محدد: ${records.size - boys - girls}", color = Navy)
                Text("المعيدون: $repeats • غير المعيدين: ${records.size - repeats}", color = Navy)
            }
        }
        Button(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.FileDownload, null); Spacer(Modifier.width(7.dp)); Text("تصدير التقرير إلى Excel / CSV")
        }
        Text("تفصيل حسب المستوى والقسم", color = Navy, fontWeight = FontWeight.ExtraBold)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            items(grouped.toList()) { (group, students) ->
                val withMarks = students.filter { it.hasAverage }
                val success = withMarks.count { it.average >= 10.0 }
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(group, color = Navy, fontWeight = FontWeight.Bold)
                        Text("التلاميذ: ${students.size} • ذوو المعدلات: ${withMarks.size}", color = Color(0xFF526674), fontSize = 12.sp)
                        Text(if (withMarks.isEmpty()) "لا توجد علامات للتحليل" else "نجاح: ${String.format("%.1f%%", success * 100.0 / withMarks.size)} • معدل: ${String.format("%.2f/20", withMarks.map { it.average }.average())}", color = Teal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Text("تنبيه: النتائج إحصائية وصفية، ويجب مراجعة مصدر البيانات قبل اعتماد التقرير رسمياً.", color = Color(0xFF8A5A20), fontSize = 11.sp)
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Default.Insights, accent: Color = Teal) {
    Card(modifier, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.fillMaxWidth().padding(11.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(accent.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Text(value, color = accent, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, textAlign = TextAlign.Center)
            Text(label, color = Color.Gray, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, textAlign = TextAlign.Center)
        }
    }
}


@Composable
private fun GuidanceInfoScreen(onBack: () -> Unit) {
    val topics = listOf(
        Triple("توجيه تلاميذ الرابعة متوسط", "التعرّف على الجذعين المشتركين للسنة الأولى ثانوي", "جذع مشترك آداب، وجذع مشترك علوم وتكنولوجيا. يساعد المستشار التلميذ على فهم طبيعة الدراسة، ومقارنة ميوله وقدراته ونتائجه، ومناقشة اختياراته مع الولي."),
        Triple("توجيه تلاميذ الأولى ثانوي", "الانتقال من الجذع المشترك إلى شعب السنة الثانية", "يُحضّر التلميذ لاختيار الشعبة التي تناسب استعداداته ونتائجه وميوله. يجب الرجوع إلى المنشور الوزاري وبطاقة الرغبات المعتمدين للموسم الدراسي الجاري قبل اعتماد أي شروط أو معاملات."),
        Triple("التحضير للمقابلة الإعلامية", "أسئلة تساعد التلميذ على بناء مشروعه الدراسي", "ما المواد التي أميل إليها؟ ما المواد التي أحقق فيها نتائج جيدة؟ ما طبيعة الدراسة التي تناسبني؟ ما المعلومات التي أحتاجها عن الشعبة وآفاقها؟ ناقش الإجابات دون فرض اختيار مسبق."),
        Triple("دور الولي", "شراكة الأسرة في الاختيار الدراسي", "يساعد الولي بالإنصات والحوار وتوفير المعلومات، مع احترام رغبات التلميذ وقدراته، والرجوع إلى مستشار التوجيه عند الحاجة.")
    )
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.School, null, tint = Teal, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Text("الإعلام المدرسي والتوجيه", color = Navy, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFE5F3F2)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("مكتبة إعلامية أولية", color = Teal, fontWeight = FontWeight.ExtraBold)
                Text("محتوى توعوي مساعد للمستشار، وليس بديلاً عن المناشير والوثائق الرسمية المحيّنة.", color = Navy, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(topics) { topic ->
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(topic.first, color = Navy, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        Text(topic.second, color = Teal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(topic.third, color = Color(0xFF526674), fontSize = 13.sp, lineHeight = 20.sp)
                    }
                }
            }
            item {
                Text("تنبيه مهني: نظام الجذعين المشتركين مستمر في الموسم 2026-2027 وفق التصريحات المنشورة للوزارة. أما الشعب المفتوحة، والمعاملات، وشروط التوجيه فتُراجع في الوثائق الرسمية الخاصة بالموسم والمؤسسة.", color = Color(0xFF8A5A20), fontSize = 11.sp, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
private fun ModuleScreen(
    title: String,
    studentCount: Int,
    onBack: () -> Unit,
    onImport: () -> Unit = {},
    onImportAnalysis: () -> Unit = {},
    onImportTeacherBooking: () -> Unit = {}
) {
    if (title == "استيراد الملفات") {
        ImportCenterScreen(
            studentCount = studentCount,
            onBack = onBack,
            onImportStudents = onImport,
            onImportAnalysis = onImportAnalysis,
            onImportTeacherBooking = onImportTeacherBooking
        )
        return
    }
    val details = when (title) {
        "المتابعة والتوجيه" -> "بطاقات متابعة قابلة للإضافة والتعديل والحذف، مع توثيق المقابلات والملاحظات والتوصيات محلياً."
        "الإعلام المدرسي" -> "مساحة موارد الإعلام المدرسي والمهني: الشعب، المسارات الدراسية، والتخصصات."
        "التقارير" -> "تقارير إحصائية للنجاح والمعدلات والتوزيع حسب الجنس والإعادة والمستوى والقسم، مع تصدير CSV."
        "OCR و OMR" -> "قراءة النصوص المطبوعة بالعربية والفرنسية والإنجليزية، وقراءة فقاعات نماذج OMR المعيارية مع مراجعة النتائج."
        else -> "خدمات مستشار التوجيه والإرشاد المدرسي والمهني."
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Navy, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.Construction, null, tint = Teal, modifier = Modifier.size(38.dp))
                Text(details, color = Navy, fontSize = 15.sp, lineHeight = 23.sp)
                Text("عدد التلاميذ المسجلين حالياً: " + studentCount, color = Teal, fontWeight = FontWeight.Bold)
                Text("هذه الوحدة لم تُفعّل جميع وظائفها بعد. لن تُعرض كخدمة مكتملة قبل تنفيذها واختبارها.", color = Color(0xFF8A5A20), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ImportCenterScreen(
    studentCount: Int,
    onBack: () -> Unit,
    onImportStudents: () -> Unit,
    onImportAnalysis: () -> Unit,
    onImportTeacherBooking: () -> Unit
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("مركز استيراد الوثائق", color = Navy, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                Text("اختر الوثائق ليقرأ التطبيق بياناتها ويضيف النتائج للإحصاءات", color = Color(0xFF71818D), fontSize = 12.sp)
            }
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        ImportActionCard(
            title = "استيراد التلاميذ",
            subtitle = "قائمة التلاميذ وبياناتهم من Excel أو CSV",
            detail = "عدد التلاميذ الحالي: $studentCount",
            icon = Icons.Default.Groups,
            colors = listOf(Color(0xFF176B87), Color(0xFF22A6A1)),
            onClick = onImportStudents
        )
        ImportActionCard(
            title = "استيراد وثيقة تحليل النتائج",
            subtitle = "خانة مستقلة لوثيقة تحليل النتائج الخاصة بالمؤسسة",
            detail = "Excel وCSV وHTML: قراءة أسماء التلاميذ ومعدلاتهم وإضافتها للتحليل مباشرة.",
            icon = Icons.Default.Assessment,
            colors = listOf(Color(0xFF6A4C93), Color(0xFF9B72CF)),
            onClick = onImportAnalysis
        )
        ImportActionCard(
            title = "استيراد ملف حجز نقاط الأساتذة",
            subtitle = "خانة مستقلة لملفات حجز النقاط المستلمة من الأساتذة",
            detail = "تحليل جداول حجز النقاط واستخراج علامات التلاميذ ومتوسطات المواد.",
            icon = Icons.Default.Score,
            colors = listOf(Color(0xFFB45F06), Color(0xFFE59A32)),
            onClick = onImportTeacherBooking
        )
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF2F7)), shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, null, tint = Teal)
                Spacer(Modifier.width(9.dp))
                Text("تظهر رسالة بعدد السجلات المقروءة والمضافة. أي ملف لا يتعرف التطبيق على بنيته يظهر ضمن الأخطاء.", color = Navy, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun ImportActionCard(
    title: String,
    subtitle: String,
    detail: String,
    icon: ImageVector,
    colors: List<Color>,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().shadow(5.dp, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(54.dp).clip(RoundedCornerShape(17.dp))
                    .background(Brush.linearGradient(colors)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = Navy, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, color = Color(0xFF526674), fontSize = 11.sp, lineHeight = 16.sp)
                Text(detail, color = Teal, fontSize = 10.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp)
            }
            Icon(Icons.Default.CloudUpload, null, tint = colors.last(), modifier = Modifier.size(23.dp))
        }
    }
}

 
private fun saveImportedDocuments(context: Context, uris: List<Uri>, folderName: String, label: String) {
    val folder = java.io.File(context.filesDir, "imports/$folderName")
    if (!folder.exists() && !folder.mkdirs()) {
        Toast.makeText(context, "تعذر إنشاء مجلد حفظ $label", Toast.LENGTH_LONG).show()
        return
    }
    var saved = 0
    val failures = mutableListOf<String>()
    uris.forEachIndexed { index, uri ->
        try {
            val displayName = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "$folderName-${System.currentTimeMillis()}-$index"
            val safeName = displayName.replace(Regex("[^\\p{L}\\p{N}._-]"), "_").take(100)
            val target = java.io.File(folder, "${System.currentTimeMillis()}-$index-$safeName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalArgumentException("تعذر فتح الملف")
            if (target.length() == 0L) throw IllegalArgumentException("الملف فارغ")
            saved++
        } catch (e: Exception) {
            failures.add("ملف ${index + 1}: ${e.message ?: "خطأ غير معروف"}")
        }
    }
    val message = "تم حفظ $saved من ${uris.size} ملفاً في قسم $label" +
        if (failures.isEmpty()) "" else "\nتعذر حفظ: ${failures.size}"
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}



private fun loadTeacherMarks(context: Context): List<TeacherMarkRecord> = try {
 val a=JSONArray(context.getSharedPreferences("morshid_data",Context.MODE_PRIVATE).getString("teacher_marks","[]") ?: "[]")
 buildList { for(i in 0 until a.length()){val o=a.getJSONObject(i);add(TeacherMarkRecord(o.optString("studentId"),o.optString("studentName"),o.optString("level"),o.optString("section"),o.optString("subject"),o.mark("continuous"),o.mark("practical"),o.mark("homework"),o.mark("exam"),o.mark("subjectAverage"),o.optString("estimate")))} }
} catch(_:Exception){emptyList()}
private fun JSONObject.mark(k:String):Double?=if(isNull(k)||!has(k)) null else optDouble(k).takeIf{it.isFinite()&&it in 0.0..20.0}
private fun saveTeacherMarks(context:Context,rows:List<TeacherMarkRecord>){
 val a=JSONArray(); rows.forEach{r->a.put(JSONObject().apply{put("studentId",r.studentId);put("studentName",r.studentName);put("level",r.level);put("section",r.section);put("subject",r.subject);put("continuous",r.continuous?:JSONObject.NULL);put("practical",r.practical?:JSONObject.NULL);put("homework",r.homework?:JSONObject.NULL);put("exam",r.exam?:JSONObject.NULL);put("subjectAverage",r.subjectAverage?:JSONObject.NULL);put("estimate",r.estimate)})}
 context.getSharedPreferences("morshid_data",Context.MODE_PRIVATE).edit().putString("teacher_marks",a.toString()).apply()
}
private fun importTeacherBookingDocuments(context:Context,uris:List<Uri>):List<TeacherMarkRecord>{
 val all=mutableListOf<TeacherMarkRecord>()
 val failures=mutableListOf<String>()
 uris.forEachIndexed{idx,uri->
  try{
   val bytes=context.contentResolver.openInputStream(uri)?.use{it.readBytes()}?:throw IllegalArgumentException("تعذر فتح الملف")
   val content=decodeImportText(bytes).removePrefix("\uFEFF").trimStart()
   val parsed=when{
    content.startsWith("<")->parseTeacherBookingHtml(content)
    bytes.size>2&&((bytes[0]==0x50.toByte()&&bytes[1]==0x4B.toByte())||(bytes[0]==0xD0.toByte()&&bytes[1]==0xCF.toByte()))->parseTeacherBookingExcel(bytes)
    content.isNotBlank()->parseTeacherBookingCsv(content)
    else->throw IllegalArgumentException("صيغة ملف فارغة أو غير معروفة")
   }
   all.addAll(parsed)
   val folder=java.io.File(context.filesDir,"imports/teacher_booking").apply{mkdirs()}
   val name=context.contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use{c->if(c.moveToFirst())c.getString(0) else null}?:("booking-"+idx)
   java.io.File(folder,idx.toString()+"-"+name.replace(Regex("[^\\p{L}\\p{N}._-]"),"_")).writeBytes(bytes)
  }catch(e:Exception){failures.add("ملف ${idx+1}: ${e.message?: "تعذر التحليل"}")}
 }
 if(all.isEmpty())throw IllegalArgumentException(if(failures.isEmpty())"لم يُعثر على علامات قابلة للقراءة" else failures.joinToString("؛ "))
 val old=loadTeacherMarks(context);val keys=old.map{it.studentId+"|"+it.section+"|"+it.subject}.toMutableSet()
 val fresh=all.filter{keys.add(it.studentId+"|"+it.section+"|"+it.subject)}
 saveTeacherMarks(context,old+fresh)
 if(failures.isNotEmpty())throw IllegalArgumentException("تم تحليل ${fresh.size} سجلاً، وتعذر تحليل: "+failures.joinToString("؛ "))
 return fresh
}
private fun teacherMetadata(text:String):Triple<String,String,String>{
 val clean=text.replace(Regex("\\s+")," ")
 val cls=Regex("(?:قسم|القسم|classe)\\s*[:：]?\\s*([^،,;]+)",RegexOption.IGNORE_CASE).find(clean)?.groupValues?.get(1)?.trim().orEmpty()
 val subject=Regex("(?:لمادة|المادة|mati[eè]re)\\s*[:：]?\\s*([^،,;]+)",RegexOption.IGNORE_CASE).find(clean)?.groupValues?.get(1)?.trim().orEmpty().ifBlank{"غير محددة"}
 val level=when{normalizeImportHeader(cls).contains("ثانيه")->"ثانية ثانوي";normalizeImportHeader(cls).contains("ثالثه")->"ثالثة ثانوي";normalizeImportHeader(cls).contains("اولى")->"أولى ثانوي";else->"غير محدد"}
 return Triple(level,cls.ifBlank{"غير محدد"},subject)
}
private fun parseTeacherBookingRows(rows:List<List<String>>,metadata:String):List<TeacherMarkRecord>{
 if(rows.size<2)return emptyList()
 val headerIndex=rows.take(20).indexOfFirst{r->
  val h=r.map(::normalizeImportHeader)
  val name=h.any{it in listOf("اللقب","nom","lastname","اسم ولقب","الاسم واللقب","nomprenom","nomdeleve","fullname").map(::normalizeImportHeader)}||
   (h.any{it in listOf("الاسم","prenom","firstname").map(::normalizeImportHeader)}&&h.any{it in listOf("اللقب","nom","lastname").map(::normalizeImportHeader)})
  val mark=h.any{it.contains("معدل")||it.contains("moyenne")||it.contains("اختبار")||it.contains("examen")||it.contains("فرض")||it.contains("devoir")}
  name&&mark
 }
 if(headerIndex<0)return emptyList()
 val h=rows[headerIndex].map(::normalizeImportHeader)
 fun col(vararg names:String):Int{val a=names.map(::normalizeImportHeader);val exact=h.indexOfFirst{it in a};return if(exact>=0)exact else h.indexOfFirst{x->a.any{it.length>=5&&x.contains(it)}}}
 val id=col("رقم التعريف","رقم التسجيل","رقم التلميذ","matricule","identifiant","numero")
 val full=col("الاسم واللقب","اللقب والاسم","اسم التلميذ","الاسم الكامل","nom prenom","nomprenom","nomdeleve","fullname")
 val sn=col("اللقب","nom","lastname","surname");val fn=col("الاسم","prenom","firstname")
 if(full<0&&sn<0&&fn<0)return emptyList()
 val av=col("معدل المادة","معدل المادة /20","moyenne de la matiere","moyenne matière","moyenne")
 val co=col("التقييم المستمر /20","التقييم المستمر","evaluation continue","note continue")
 val pr=col("أعمال تطبيقية أو تعبير شفوي /20","أعمال تطبيقية","travaux pratiques","tp")
 val hw=col("معدل الفروض /20","معدل الفروض","moyenne des devoirs","devoir")
 val ex=col("الاختبار /20","الاختبار","examen","composition")
 val es=col("التقديرات","التقدير","appreciation")
 if(listOf(av,co,pr,hw,ex).all{it<0})return emptyList()
 val (level,section,subject)=teacherMetadata(metadata)
 return rows.drop(headerIndex+1).mapIndexedNotNull{index,row->
  fun v(i:Int)=if(i in row.indices)row[i].trim() else ""
  val name=if(full>=0)v(full) else listOf(v(sn),v(fn)).filter{it.isNotBlank()}.joinToString(" ")
  if(name.isBlank())return@mapIndexedNotNull null
  val identity=v(id).ifBlank{"${normalizeImportHeader(name)}#${index+1}"}
  val marks=listOf(av,co,pr,hw,ex).filter{it>=0}.map{parseSchoolMark(v(it))}
  if(marks.all{it==null}&&v(es).isBlank())return@mapIndexedNotNull null
  TeacherMarkRecord(identity,name,level,section,subject,parseSchoolMark(v(co)),parseSchoolMark(v(pr)),parseSchoolMark(v(hw)),parseSchoolMark(v(ex)),parseSchoolMark(v(av)),v(es))
 }
}
private fun parseTeacherBookingHtml(html:String):List<TeacherMarkRecord>{
 val doc=org.jsoup.Jsoup.parse(html)
 // Algerian teacher booking exports put the class/subject title in a separate
 // table before the marks table. Use the whole document as metadata context.
 val metadata=doc.text()
 val out=mutableListOf<TeacherMarkRecord>()
 doc.select("table").forEach{table->
  val rows=table.select("tr").map{tr->tr.children().filter{it.tagName()=="th"||it.tagName()=="td"}.map{it.text().trim()}}.filter{it.isNotEmpty()}
  out.addAll(parseTeacherBookingRows(rows,metadata))
 }
 if(out.isEmpty())throw IllegalArgumentException("لم أتعرف على جدول حجز النقاط. تحقق من وجود أعمدة الاسم ومعدل المادة أو العلامات.")
 return out
}
private fun parseTeacherBookingExcel(bytes:ByteArray):List<TeacherMarkRecord>{
 val out=mutableListOf<TeacherMarkRecord>()
 org.apache.poi.ss.usermodel.WorkbookFactory.create(java.io.ByteArrayInputStream(bytes)).use{wb->
  val fmt=org.apache.poi.ss.usermodel.DataFormatter(java.util.Locale("ar","DZ"));val eval=wb.creationHelper.createFormulaEvaluator()
  for(si in 0 until wb.numberOfSheets){
   val sh=wb.getSheetAt(si);val rows=mutableListOf<List<String>>()
   if(sh.lastRowNum>=sh.firstRowNum)for(ri in sh.firstRowNum..sh.lastRowNum){
    val row=sh.getRow(ri)
    if(row==null){rows.add(emptyList());continue}
    val last=row.lastCellNum.toInt().coerceAtLeast(0)
    rows.add((0 until last).map{c->row.getCell(c)?.let{fmt.formatCellValue(it,eval).trim()}.orEmpty()})
   }
   out.addAll(parseTeacherBookingRows(rows,sh.sheetName+" "+rows.take(8).flatten().joinToString(" ")))
  }
 }
 if(out.isEmpty())throw IllegalArgumentException("لم أعثر على جدول علامات داخل أوراق Excel")
 return out
}
private fun parseTeacherBookingCsv(raw:String):List<TeacherMarkRecord>{
 val lines=raw.removePrefix("\uFEFF").lineSequence().filter{it.isNotBlank()}.toList()
 if(lines.isEmpty())return emptyList()
 val delim=listOf(';','\u0009',',').maxByOrNull{d->lines.first().count{it==d}}?:';'
 val rows=lines.map{parseCsvLine(it,delim)}
 val parsed=parseTeacherBookingRows(rows,rows.take(8).flatten().joinToString(" "))
 if(parsed.isEmpty())throw IllegalArgumentException("لم أتعرف على أعمدة ملف CSV")
 return parsed
}
@Composable
private fun TeacherMarksScreen(records:List<TeacherMarkRecord>,onBack:()->Unit){
 val grouped=records.groupBy{it.level+" • "+it.section+" • "+it.subject}.toSortedMap()
 Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(9.dp)){
  Row(verticalAlignment=Alignment.CenterVertically){Text("تحليل نقاط المواد",color=Navy,fontSize=20.sp,fontWeight=FontWeight.ExtraBold);Spacer(Modifier.weight(1f));TextButton(onClick=onBack){Text("رجوع")}}
  Text("السجلات المستوردة: "+records.size+" • وثائق المواد: "+grouped.size,color=Teal,fontWeight=FontWeight.Bold)
  if(records.isEmpty())Text("استورد ملفات حجز نقاط الأساتذة من مركز استيراد الملفات لعرض التحليل هنا.",color=Navy)
  LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.weight(1f)){
   items(grouped.toList()){(label,items)->
    val marks=items.mapNotNull{it.subjectAverage};val pass=marks.count{it>=10.0}
    Card(colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(16.dp)){Column(Modifier.fillMaxWidth().padding(13.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
     Text(label,color=Navy,fontWeight=FontWeight.ExtraBold);Text("عدد التلاميذ: "+items.size+" • علامات المادة: "+marks.size,color=Color.DarkGray,fontSize=12.sp)
     Text(if(marks.isEmpty())"لا توجد معدلات مادة قابلة للحساب" else "متوسط المادة: "+String.format("%.2f",marks.average())+"/20 • 10 فما فوق: "+pass+" • أقل من 10: "+(marks.size-pass),color=Teal,fontWeight=FontWeight.Bold,fontSize=12.sp)
    }}
   }
  }
  Text("هذا تحليل لمعدل المادة في وثيقة الأستاذ، وليس معدلاً فصلياً شاملاً للتلميذ.",color=Color(0xFF8A5A20),fontSize=11.sp)
 }
}

private fun loadRecords(context: Context): List<StudentRecord> {
    return try {
        val raw = context.getSharedPreferences("morshid_data", Context.MODE_PRIVATE)
            .getString("students", "[]") ?: "[]"
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                add(StudentRecord(
                    name = item.optString("name"),
                    level = item.optString("level"),
                    section = item.optString("section"),
                    gender = item.optString("gender", "ذكر"),
                    repeat = item.optBoolean("repeat", false),
                    average = item.optDouble("average", 0.0),
                    hasAverage = item.optBoolean("hasAverage", true),
                    birthDate = item.optString("birthDate", "")
                ))
            }
        }
    } catch (_: Exception) { emptyList() }
}

private fun saveRecords(context: Context, records: List<StudentRecord>) {
    try {
        val array = JSONArray()
        records.forEach { student ->
            array.put(JSONObject().apply {
                put("name", student.name)
                put("level", student.level)
                put("section", student.section)
                put("gender", student.gender)
                put("repeat", student.repeat)
                put("average", student.average)
                put("hasAverage", student.hasAverage)
                put("birthDate", student.birthDate)
            })
        }
        context.getSharedPreferences("morshid_data", Context.MODE_PRIVATE)
            .edit().putString("students", array.toString()).apply()
    } catch (_: Exception) { }
}



private fun decodeImportText(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return bytes.copyOfRange(3, bytes.size).toString(Charsets.UTF_8)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
        return bytes.copyOfRange(2, bytes.size).toString(Charsets.UTF_16LE)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
        return bytes.copyOfRange(2, bytes.size).toString(Charsets.UTF_16BE)
    }
    val utf8 = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
            .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
    } catch (_: Exception) { null }
    if (utf8 != null) return utf8
    val arabicLikelyBytes = bytes.count { (it.toInt() and 0xFF) in 0xC1..0xFA }
    val legacyCharset = if (arabicLikelyBytes >= 3) "windows-1256" else "windows-1252"
    return try {
        String(bytes, java.nio.charset.Charset.forName(legacyCharset))
    } catch (_: Exception) {
        String(bytes, Charsets.ISO_8859_1)
    }
}

private fun parseStudentHtml(html: String): List<StudentRecord> {
    val document = org.jsoup.Jsoup.parse(html)
    val result = mutableListOf<StudentRecord>()
    document.select("table").forEachIndexed { index, table ->
        val rows = table.select("tr").map { tr ->
            tr.select("th, td").map { cell -> cell.text().trim() }
        }.filter { it.isNotEmpty() }
        if (rows.isNotEmpty()) {
            try {
                result.addAll(parseStudentTable(rows, "HTML-" + (index + 1)))
            } catch (_: IllegalArgumentException) {
                // Ignore page-layout tables; continue to the next data table.
            }
        }
    }
    if (result.isEmpty()) throw IllegalArgumentException("لم أجد جدول تلاميذ داخل ملف HTML المحفوظ من منصة النتائج")
    return result
}
private fun parseStudentExcel(bytes: ByteArray): List<StudentRecord> {
    val result = mutableListOf<StudentRecord>()
    val input = java.io.ByteArrayInputStream(bytes)
    org.apache.poi.ss.usermodel.WorkbookFactory.create(input).use { workbook ->
        val formatter = org.apache.poi.ss.usermodel.DataFormatter(java.util.Locale("ar", "DZ"))
        val evaluator = workbook.creationHelper.createFormulaEvaluator()
        for (sheetIndex in 0 until workbook.numberOfSheets) {
            val sheet = workbook.getSheetAt(sheetIndex)
            val rows = mutableListOf<List<String>>()
            for (rowIndex in sheet.firstRowNum..sheet.lastRowNum) {
                val row = sheet.getRow(rowIndex)
                if (row == null) {
                    rows.add(emptyList())
                    continue
                }
                val last = row.lastCellNum.toInt().coerceAtLeast(0)
                // Keep absolute Excel column positions; otherwise rows starting in B/C
                // shift left and no longer match the header column indexes.
                rows.add((0 until last).map { col ->
                    if (col < row.firstCellNum.toInt()) "" else
                        row.getCell(col)?.let { cell -> formatter.formatCellValue(cell, evaluator).trim() }.orEmpty()
                })
            }
            result.addAll(parseStudentTable(rows, sheet.sheetName))
        }
    }
    if (result.isEmpty()) throw IllegalArgumentException("لم أجد جدول تلاميذ بعناوين معروفة داخل أوراق ملف Excel")
    return result
}

/* Distinguish students with the same name using their normalized birth date. */
private fun normalizeArabicDigits(value: String): String = value.map { ch ->
    when (ch) {
        '٠', '۰' -> '0'; '١', '۱' -> '1'; '٢', '۲' -> '2'; '٣', '۳' -> '3'
        '٤', '۴' -> '4'; '٥', '۵' -> '5'; '٦', '۶' -> '6'; '٧', '۷' -> '7'
        '٨', '۸' -> '8'; '٩', '۹' -> '9'; else -> ch
    }
}.joinToString("")

private fun normalizeBirthDate(value: String): String {
    val raw = normalizeArabicDigits(value.trim())
    if (raw.isBlank()) return ""
    val parts = raw.split(Regex("[./\\-\\s]+")).filter { it.isNotBlank() }
    if (parts.size != 3) return raw.lowercase()
    val (dayText, monthText, yearText) =
        if (parts[0].length == 4) Triple(parts[2], parts[1], parts[0])
        else Triple(parts[0], parts[1], parts[2])
    val day = dayText.toIntOrNull() ?: return raw.lowercase()
    val month = monthText.toIntOrNull() ?: return raw.lowercase()
    val year = yearText.toIntOrNull() ?: return raw.lowercase()
    return try {
        if (year !in 1900..2100) return raw.lowercase()
        val date = java.time.LocalDate.of(year, month, day)
        "%04d-%02d-%02d".format(date.year, date.monthValue, date.dayOfMonth)
    } catch (_: java.time.DateTimeException) {
        raw.lowercase()
    }
}

private fun parseSchoolMark(value: String): Double? {
    var text = normalizeArabicDigits(value).trim()
        .replace("\u00A0", "").replace("\u202F", "").replace(" ", "")
        .replace('٫', '.').replace("٬", "")
    if (text.isBlank()) return null
    val comma = text.lastIndexOf(',')
    val dot = text.lastIndexOf('.')
    text = when {
        comma >= 0 && dot >= 0 && comma > dot -> text.replace(".", "").replace(',', '.')
        comma >= 0 && dot >= 0 -> text.replace(",", "")
        comma >= 0 -> text.replace(',', '.')
        else -> text
    }
    return text.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..20.0 }
}

private fun studentDuplicateKey(student: StudentRecord): String {
    val name = normalizeImportHeader(student.name)
    val date = normalizeBirthDate(student.birthDate)
    return if (date.isNotBlank()) name + "|DOB:" + date else name + "|NO-DOB|" + normalizeImportHeader(student.level) + "|" + normalizeImportHeader(student.section)
}

/* Arabic/French headers are normalized to tolerate accents, spacing and punctuation. */
private fun normalizeImportHeader(value: String): String = java.text.Normalizer.normalize(value.trim().lowercase(), java.text.Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "")
    .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ى", "ي").replace("ة", "ه")
    .replace(Regex("[^\\p{L}\\p{N}]"), "")

private fun parseStudentCsv(raw: String): List<StudentRecord> {
    val lines = raw.removePrefix("\uFEFF").lineSequence().filter { it.isNotBlank() }.toList()
    if (lines.isEmpty()) return emptyList()
    val delimiter = listOf(';', ',', '\t').maxByOrNull { d -> lines.first().count { it == d } } ?: ';'
    return parseStudentTable(lines.map { parseCsvLine(it, delimiter) }, "CSV")
}

private fun parseStudentTable(rows: List<List<String>>, sourceName: String): List<StudentRecord> {
    if (rows.isEmpty()) return emptyList()
    fun normalizedRow(row: List<String>) = row.map(::normalizeImportHeader)
    fun isNameHeader(header: List<String>): Boolean {
        val full = header.any { it in listOf("الاسم واللقب", "اللقب والاسم", "اللقب و الاسم", "الاسم و اللقب", "اسم ولقب", "لقب واسم", "اسم التلميذ", "الاسم الكامل", "nomprenom", "nometprenom", "nomdeleve", "fullname", "studentname").map(::normalizeImportHeader) }
        val surname = header.any { it in listOf("اللقب", "nom", "nomfamille", "surname", "lastname").map(::normalizeImportHeader) }
        val first = header.any { it in listOf("الاسم", "prenom", "firstname", "givenname").map(::normalizeImportHeader) }
        return full || (surname && first)
    }
    val headerIndex = rows.take(15).indexOfFirst { isNameHeader(normalizedRow(it)) }
    if (headerIndex < 0) return emptyList()
    val header = normalizedRow(rows[headerIndex])
    fun column(vararg names: String): Int {
        val aliases = names.map(::normalizeImportHeader)
        // Prefer exact matches first. Substring matching short aliases such as
        // "nom" can incorrectly match "prenom" in French export headers.
        val exact = header.indexOfFirst { it in aliases }
        if (exact >= 0) return exact
        return header.indexOfFirst { h ->
            aliases.any { alias -> alias.length >= 5 && h.contains(alias) }
        }
    }
    val fullNameCol = header.indexOfFirst { it in listOf("الاسم واللقب", "اللقب والاسم", "اللقب و الاسم", "الاسم و اللقب", "اسم ولقب", "لقب واسم", "اسم التلميذ", "الاسم الكامل", "nomprenom", "nometprenom", "nomdeleve", "fullname", "studentname").map(::normalizeImportHeader) }
    val surnameCol = column("اللقب", "nom", "nomfamille", "surname", "lastname")
    val firstNameCol = column("الاسم", "prenom", "firstname", "givenname")
    val nameCol = if (fullNameCol >= 0) fullNameCol else if (surnameCol >= 0 && firstNameCol >= 0) -1 else column("الاسم", "اسم التلميذ", "الاسم الكامل", "nomprenom", "nometprenom", "nomdeleve", "fullname", "studentname", "nom")
    if (nameCol < 0 && !(surnameCol >= 0 && firstNameCol >= 0)) {
        throw IllegalArgumentException("لم أتعرف على عمود الاسم في الورقة: $sourceName")
    }
    val levelCol = column("المستوى", "السنة الدراسية", "niveau", "level", "annee")
    val sectionCol = column("الشعبة", "القسم", "الفوج", "الشعبة والقسم", "section", "classe", "groupe", "division", "filiere")
    val titleContext = rows.take(headerIndex).flatten().joinToString(" ").replace(Regex("\\s+"), " ")
    val inferredLevel = when {
        normalizeImportHeader(titleContext).contains("ثالثهثانوي") -> "ثالثة ثانوي"
        normalizeImportHeader(titleContext).contains("ثانيهثانوي") -> "ثانية ثانوي"
        normalizeImportHeader(titleContext).contains("اوليثانوي") -> "أولى ثانوي"
        else -> "غير محدد"
    }
    val inferredSection = listOf("جدع مشترك آداب", "جذع مشترك آداب", "جدع مشترك علوم وتكنولوجيا", "جذع مشترك علوم وتكنولوجيا", "علوم تجريبية", "آداب وفلسفة", "تقني رياضي هندسة الطرائق").firstOrNull { normalizeImportHeader(titleContext).contains(normalizeImportHeader(it)) } ?: "غير محدد"
    val genderCol = column("الجنس", "نوع الجنس", "sexe", "genre", "gender")
    val repeatCol = column("الإعادة", "حالة الإعادة", "معيد", "redoublant", "redoublement", "repeat")
    val averageCol = column("المعدل", "المعدل العام", "معدل الفصل", "معدل الثلاثي", "moyenne", "average")
    val birthDateCol = column("تاريخ الميلاد", "تاريخ الازدياد", "تاريخ الولادة", "date de naissance", "date naissance", "datenaissance", "birthdate", "dateofbirth", "dob")
    return rows.drop(headerIndex + 1).mapNotNull { cells ->
        fun value(index: Int) = if (index in cells.indices) cells[index].trim() else ""
        val name = if (nameCol >= 0) value(nameCol) else listOf(value(surnameCol), value(firstNameCol)).filter { it.isNotBlank() }.joinToString(" ")
        if (name.isBlank()) return@mapNotNull null
        val gender = normalizeImportHeader(value(genderCol))
        val repeat = normalizeImportHeader(value(repeatCol)) in listOf("true", "1", "نعم", "معيد", "oui", "yes")
        val parsedAverage = parseSchoolMark(value(averageCol))
        val average = parsedAverage ?: 0.0
        StudentRecord(
            name,
            value(levelCol).ifBlank { inferredLevel },
            value(sectionCol).ifBlank { inferredSection },
            when {
                gender.contains("انث") || gender == "f" || gender.contains("feminin") || gender == "female" || gender == "fille" -> "أنثى"
                gender.contains("ذكر") || gender == "m" || gender.contains("masculin") || gender == "male" || gender == "garcon" -> "ذكر"
                else -> "غير محدد"
            },
            repeat,
            average,
            parsedAverage != null,
            value(birthDateCol).let(::normalizeBirthDate)
        )
    }
}

private fun parseCsvLine(line: String, delimiter: Char = ';'): List<String> {
    val result = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    while (i < line.length) {
        val ch = line[i]
        when {
            ch == '"' && quoted && i + 1 < line.length && line[i + 1] == '"' -> { cell.append('"'); i++ }
            ch == '"' -> quoted = !quoted
            ch == delimiter && !quoted -> { result.add(cell.toString()); cell.setLength(0) }
            else -> cell.append(ch)
        }
        i++
    }
    result.add(cell.toString())
    return result
}

private fun recordsToCsv(records: List<StudentRecord>): String {
    fun q(value: String) = "\"" + value.replace("\"", "\"\"") + "\""
    val rows = mutableListOf("\uFEFFالاسم;المستوى;الشعبة/القسم;الجنس;معيد;المعدل;العلامة متوفرة")
    records.forEach { s ->
        rows.add(listOf(q(s.name), q(s.level), q(s.section), q(s.gender), s.repeat.toString(), s.average.toString(), s.hasAverage.toString()).joinToString(";"))
    }
    return rows.joinToString("\r\n")
}
