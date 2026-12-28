package dz.morshid.tawjih

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.FileOutputStream
import kotlin.math.abs

@Composable
fun OmrScannerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf("ABCDABCDABCDABCDABCD") }
    var result by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("أنشئ ورقة الإجابة الخاصة بهذا النموذج، اطبعها، ثم امسحها بعد تعبئة الفقاعات بقلم داكن.") }
    var busy by remember { mutableStateOf(false) }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { imageUri = it; result = "" }
    val pdfCreator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) try {
            context.contentResolver.openOutputStream(uri)?.use { output -> createOmrPdf().writeTo(output) }
            status = "تم إنشاء ورقة OMR. اطبعها بنسبة 100% دون ملاءمة تلقائية للصفحة."
        } catch (e: Exception) { status = "تعذر إنشاء الورقة: ${e.message}" }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ماسح الاستمارات OMR", color = Color(0xFF103B55), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("تصحيح منظور • كشف الفقاعات • مفتاح إجابة", color = Color(0xFF087E8B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("1. مفتاح الإجابة", color = Color(0xFF103B55), fontWeight = FontWeight.ExtraBold)
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it.uppercase().filter { ch -> ch in "ABCD" }.take(20) },
                    label = { Text("20 إجابة بالترتيب: A أو B أو C أو D") },
                    supportingText = { Text("عدد الإجابات: ${key.length}/20") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(onClick = { pdfCreator.launch("morshid-omr-answer-sheet.pdf") }, enabled = key.length == 20 && !busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.PictureAsPdf, null); Spacer(Modifier.width(8.dp)); Text("إنشاء ورقة الإجابة PDF")
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("2. قراءة ورقة التلميذ", color = Color(0xFF103B55), fontWeight = FontWeight.ExtraBold)
                OutlinedButton(onClick = { imagePicker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
                    Icon(Icons.Default.AddPhotoAlternate, null); Spacer(Modifier.width(8.dp)); Text(if (imageUri == null) "اختيار صورة ورقة الإجابة" else "تغيير الصورة")
                }
                Button(onClick = {
                    val uri = imageUri ?: return@Button
                    if (key.length != 20) { status = "أدخل 20 إجابة صحيحة أولاً."; return@Button }
                    busy = true
                    scope.launch {
                        try {
                            val scan = withContext(Dispatchers.Default) { scanOmr(context, uri, key) }
                            result = scan
                            status = "انتهت القراءة. راجع الأسئلة غير المجابة أو متعددة العلامات قبل اعتماد النتيجة."
                        } catch (e: Exception) { status = "تعذرت قراءة الورقة: ${e.message ?: "تحقق من وضوح الصورة وظهور علامات الزوايا الأربع."}" }
                        finally { busy = false }
                    }
                }, enabled = imageUri != null && !busy && key.length == 20, modifier = Modifier.fillMaxWidth()) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp) else Icon(Icons.Default.DocumentScanner, null)
                    Spacer(Modifier.width(8.dp)); Text(if (busy) "جارٍ تحليل الورقة..." else "قراءة وتصحيح الورقة")
                }
            }
        }
        Text(status, color = Color(0xFF526674), fontSize = 12.sp, lineHeight = 18.sp)
        if (result.isNotBlank()) Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF4F1))) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("نتيجة المسح", color = Color(0xFF103B55), fontWeight = FontWeight.ExtraBold)
                Text(result, color = Color(0xFF244B43), fontSize = 13.sp, lineHeight = 20.sp)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4E5))) {
            Text("مهم: هذا الإصدار يقرأ النموذج المعياري الذي ينشئه التطبيق فقط. يجب طباعة الورقة بالحجم الأصلي، وإظهار مربعات الزوايا الأربعة كاملة. لا تعتمد العلامة النهائية قبل مراجعة الحالات الملتبسة.", modifier = Modifier.padding(12.dp), color = Color(0xFF75552E), fontSize = 11.sp, lineHeight = 17.sp)
        }
    }
}

private fun createOmrPdf(): PdfDocument {
    val pdf = PdfDocument()
    val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
    val canvas = page.canvas
    canvas.scale(595f / 600f, 842f / 850f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = AndroidColor.BLACK
    paint.style = Paint.Style.FILL
    listOf(Point(40.0,40.0),Point(560.0,40.0),Point(40.0,810.0),Point(560.0,810.0)).forEach { canvas.drawRect(it.x.toFloat()-12,it.y.toFloat()-12,it.x.toFloat()+12,it.y.toFloat()+12,paint) }
    paint.textSize = 22f; paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
    canvas.drawText("MORSHID TAWJIH - OMR 20", 125f, 82f, paint)
    paint.textSize = 15f; paint.typeface = android.graphics.Typeface.DEFAULT
    canvas.drawText("Student name:", 65f, 125f, paint); canvas.drawLine(180f,128f,525f,128f,paint)
    canvas.drawText("Class:", 65f, 158f, paint); canvas.drawLine(115f,161f,285f,161f,paint)
    canvas.drawText("Fill one circle for each question using a dark pen.", 65f, 190f, paint)
    val xs = floatArrayOf(225f,310f,395f,480f)
    paint.textSize = 13f; paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
    listOf("A","B","C","D").forEachIndexed { i,s -> canvas.drawText(s,xs[i]-4,218f,paint) }
    paint.typeface = android.graphics.Typeface.DEFAULT
    for (q in 0 until 20) {
        val y = 245f + q * 27f
        paint.textSize = 13f; canvas.drawText("%02d".format(q+1), 145f, y+4, paint)
        xs.forEach { x -> paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.8f; canvas.drawCircle(x,y,10f,paint); paint.style = Paint.Style.FILL }
        if (q % 5 == 4) { paint.color = 0xFF999999.toInt(); canvas.drawLine(130f,y+15f,520f,y+15f,paint); paint.color = AndroidColor.BLACK }
    }
    pdf.finishPage(page)
    return pdf
}

private fun scanOmr(context: android.content.Context, uri: Uri, answerKey: String): String {
    if (!OpenCVLoader.initLocal()) throw IllegalStateException("تعذر تحميل محرك OpenCV")
    val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        ?: throw IllegalArgumentException("تعذر فتح الصورة")
    val src = Mat()
    val gray = Mat()
    val binary = Mat()
    val hierarchy = Mat()
    val contours = ArrayList<MatOfPoint>()
    val warped = Mat()
    val transform: Mat
    try {
        Utils.bitmapToMat(bitmap, src)
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.resize(gray, gray, Size(1200.0, 1700.0))
        Imgproc.GaussianBlur(gray, gray, Size(5.0,5.0), 0.0)
        Imgproc.threshold(gray, binary, 100.0, 255.0, Imgproc.THRESH_BINARY_INV)
        Imgproc.findContours(binary, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
        data class Marker(val center: Point, val area: Double)
        val candidates = contours.mapNotNull { contour ->
            val area = Imgproc.contourArea(contour)
            if (area !in 500.0..12000.0) return@mapNotNull null
            val rect = Imgproc.boundingRect(contour)
            val ratio = rect.width.toDouble() / rect.height.coerceAtLeast(1)
            if (ratio !in 0.78..1.22) return@mapNotNull null
            val approx = MatOfPoint2f()
            val curve = MatOfPoint2f(*contour.toArray())
            Imgproc.approxPolyDP(curve, approx, Imgproc.arcLength(curve,true)*0.04, true)
            val square = approx.total() == 4L
            approx.release(); curve.release()
            if (!square) return@mapNotNull null
            Marker(Point(rect.x+rect.width/2.0,rect.y+rect.height/2.0),area)
        }
        if (candidates.size < 4) throw IllegalArgumentException("لم أجد علامات الزوايا الأربع. استخدم ورقة التطبيق كاملة.")
        val targets = listOf(Point(80.0,80.0),Point(1120.0,80.0),Point(80.0,1620.0),Point(1120.0,1620.0))
        val used = mutableSetOf<Int>()
        val chosen = targets.map { target ->
            val idx = candidates.indices.filter { it !in used }.minByOrNull { i ->
                val p = candidates[i].center
                val dx = (p.x-target.x)/1200.0; val dy = (p.y-target.y)/1700.0
                dx*dx+dy*dy
            } ?: throw IllegalArgumentException("تعذر تحديد علامات الزوايا")
            used.add(idx); candidates[idx].center
        }
        val srcPts = MatOfPoint2f(*chosen.toTypedArray())
        val dstPts = MatOfPoint2f(Point(40.0,40.0),Point(560.0,40.0),Point(40.0,810.0),Point(560.0,810.0))
        transform = Imgproc.getPerspectiveTransform(srcPts,dstPts)
        Imgproc.warpPerspective(gray,warped,transform,Size(600.0,850.0))
        Imgproc.threshold(warped, binary, 150.0, 255.0, Imgproc.THRESH_BINARY_INV)
        val options = listOf("A","B","C","D")
        val answers = mutableListOf<String>()
        var score = 0
        val review = mutableListOf<Int>()
        for (q in 0 until 20) {
            val y = 245 + q*27
            val darkness = intArrayOf(225,310,395,480).map { x ->
                var dark = 0; var total = 0
                for (dy in -5..5) for (dx in -5..5) {
                    if (dx*dx+dy*dy <= 25) {
                        total++
                        if (binary.get(y+dy,x+dx)[0] > 0) dark++
                    }
                }
                dark.toDouble()/total
            }
            val marked = darkness.indices.filter { darkness[it] >= 0.34 }
            when (marked.size) {
                0 -> { answers.add("-"); review.add(q+1) }
                1 -> { answers.add(options[marked[0]]); if (options[marked[0]] == answerKey[q].toString()) score++ }
                else -> { answers.add("متعدد"); review.add(q+1) }
            }
        }
        val details = answers.mapIndexed { i,a -> "${i+1}:$a" }.chunked(5).joinToString(" | ") { it.joinToString("  ") }
        return "النتيجة الأولية: $score / 20\nالإجابات: $details\nتحتاج مراجعة: ${if (review.isEmpty()) "لا يوجد" else review.joinToString(", ")}"
    } finally {
        bitmap.recycle()
        src.release(); gray.release(); binary.release(); hierarchy.release(); warped.release()
        contours.forEach { it.release() }
    }
}
