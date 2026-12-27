package dz.morshid.tawjih

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MorshidApp() {
    var selected by remember { mutableStateOf("الرئيسية") }
    var notice by remember { mutableStateOf("") }
    val modules = listOf(
        Module("تحليل النتائج", "إحصاءات حسب المستوى والشعبة والجنس", Icons.Default.BarChart, Color(0xFF087E8B)),
        Module("استيراد الملفات", "Excel وملفات حجز النقاط", Icons.Default.FileUpload, Color(0xFF3568B8)),
        Module("المتابعة والتوجيه", "بطاقات متابعة التلاميذ", Icons.Default.AssignmentInd, Color(0xFF8A55A2)),
        Module("الإعلام المدرسي", "معلومات ومسارات التوجيه", Icons.Default.School, Color(0xFFB47724)),
        Module("التقارير", "إعداد وطباعة التقارير", Icons.Default.Description, Color(0xFF467C5A)),
        Module("OCR و OMR", "قراءة الوثائق والاستمارات", Icons.Default.DocumentScanner, Color(0xFFB34D5A))
    )
    MaterialTheme(colorScheme = lightColorScheme(primary = Navy, secondary = Teal, background = Canvas)) {
        Scaffold(containerColor = Canvas, topBar = {
            TopAppBar(title = { Column {
                Text("مرشد التوجيه", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp)
                Text("فضاء مستشار التوجيه والإرشاد المدرسي والمهني", color = Color.White.copy(alpha = .85f), fontSize = 11.sp)
            } }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Navy))
        }, bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(selected == "الرئيسية", { selected = "الرئيسية" }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("الرئيسية") })
                NavigationBarItem(selected == "الأدوات", { selected = "الأدوات" }, icon = { Icon(Icons.Default.Apps, null) }, label = { Text("الأدوات") })
                NavigationBarItem(selected == "حول التطبيق", { selected = "حول التطبيق" }, icon = { Icon(Icons.Default.Info, null) }, label = { Text("حول") })
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(16.dp))
                if (selected == "حول التطبيق") {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(20.dp)) {
                            Text("مرشد التوجيه", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Navy)
                            Spacer(Modifier.height(8.dp))
                            Text("نسخة تأسيسية مفتوحة المصدر موجهة لمستشاري التوجيه والإرشاد المدرسي والمهني في الجزائر.", fontSize = 16.sp)
                            Spacer(Modifier.height(12.dp))
                            Text("الإصدار 0.1.0 — قيد التطوير", color = Teal, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Navy)) {
                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                            Text("مرحباً بك", color = Color.White.copy(alpha = .85f), fontSize = 15.sp)
                            Text("كل أدوات التوجيه في مكان واحد", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                            Spacer(Modifier.height(8.dp))
                            Text("منصة رقمية لتنظيم المتابعة وتحليل النتائج ومرافقة التلاميذ.", color = Color.White.copy(alpha = .9f), fontSize = 13.sp)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (selected == "الأدوات") "جميع الأدوات" else "الخدمات الرئيسية", fontWeight = FontWeight.ExtraBold, color = Navy, fontSize = 19.sp)
                        Spacer(Modifier.weight(1f))
                        Text("6 خدمات", color = Teal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyVerticalGrid(columns = GridCells.Fixed(2), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                        items(modules) { module ->
                            Card(onClick = { notice = "قسم ${module.title} قيد التجهيز وسيتم تفعيله ضمن الإصدارات القادمة." }, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(2.dp)) {
                                Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.Start) {
                                    Box(Modifier.size(44.dp).background(module.color.copy(alpha = .12f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                                        Icon(module.icon, null, tint = module.color, modifier = Modifier.size(25.dp))
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Text(module.title, color = Navy, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    Spacer(Modifier.height(4.dp))
                                    Text(module.subtitle, color = Color(0xFF687783), fontSize = 11.sp, lineHeight = 15.sp, minLines = 2)
                                }
                            }
                        }
                    }
                    if (notice.isNotBlank()) {
                        Text(notice, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Teal, textAlign = TextAlign.Center, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
