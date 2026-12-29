package dz.morshid.tawjih

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.graphics.pdf.PdfRenderer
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
import androidx.exifinterface.media.ExifInterface
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerHubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showOmr by remember { mutableStateOf(false) }
    if (showOmr) { OmrScannerScreen(onBack = { showOmr = false }); return }
    var extractedText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("اختر صورة لوثيقة واضحة لبدء القراءة.") }
    var confidence by remember { mutableIntStateOf(-1) }
    var busy by remember { mutableStateOf(false) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    val textExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(extractedText) }
                status = "تم حفظ النص المستخرج في ملف نصي."
            } catch (e: Exception) {
                status = "تعذر حفظ النص: ${e.message ?: "خطأ غير معروف"}"
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedUri = uri
            extractedText = ""
            confidence = -1
            status = "تم اختيار الملف. اضغط «استخراج النص»."
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("الماسح الذكي للوثائق", color = Color(0xFF103B55), fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                Text("OCR عربي • فرنسي • إنجليزي دون إنترنت", color = Color(0xFF087E8B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DocumentScanner, null, tint = Color(0xFF087E8B), modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("التعرّف الضوئي على الحروف OCR", color = Color(0xFF103B55), fontWeight = FontWeight.ExtraBold)
                }
                Text("يقرأ الصور والمستندات المطبوعة. راجع النص المستخرج وصحّح الأسماء والأرقام قبل نسخه أو اعتماده.", color = Color(0xFF526674), fontSize = 12.sp, lineHeight = 18.sp)
                OutlinedButton(onClick = { picker.launch(arrayOf("image/*", "application/pdf")) }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
                    Icon(Icons.Default.AddPhotoAlternate, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (selectedUri == null) "اختيار صورة أو ملف PDF من الهاتف" else "تغيير الملف")
                }
                Button(
                    onClick = {
                        val uri = selectedUri ?: return@Button
                        busy = true
                        status = "جارٍ تجهيز محرك القراءة..."
                        scope.launch {
                            try {
                                val result = withContext(Dispatchers.IO) { runLocalOcr(context, uri) }
                                extractedText = result.first
                                confidence = result.second
                                status = if (result.first.isBlank()) "لم يتم العثور على نص واضح. جرّب صورة أوضح وإضاءة أفضل." else "اكتملت القراءة. راجع النص يدوياً قبل استخدامه."
                            } catch (e: Exception) {
                                status = "تعذرت القراءة: ${e.message ?: "خطأ غير معروف"}"
                            } finally { busy = false }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = selectedUri != null && !busy
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    else Icon(Icons.Default.TextFields, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (busy) "جارٍ استخراج النص..." else "استخراج النص")
                }
                Text(status, color = Color(0xFF526674), fontSize = 12.sp, lineHeight = 18.sp)
                if (confidence >= 0) Text("مؤشر ثقة المحرك: $confidence/100 — ليس ضماناً لصحة النص.", color = Color(0xFF8A5A20), fontSize = 11.sp)
            }
        }
        if (extractedText.isNotEmpty()) {
            Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxSize().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("النص المستخرج (قابل للتصحيح)", color = Color(0xFF103B55), fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; clipboard.setPrimaryClip(android.content.ClipData.newPlainText("OCR", extractedText)); status = "تم نسخ النص إلى الحافظة." }) {
                            Icon(Icons.Default.ContentCopy, null); Text("نسخ")
                        }
                        TextButton(onClick = { textExport.launch("morshid-ocr-text.txt") }) {
                            Icon(Icons.Default.SaveAlt, null); Text("حفظ")
                        }
                    }
                    OutlinedTextField(
                        value = extractedText,
                        onValueChange = { extractedText = it },
                        modifier = Modifier.fillMaxSize(),
                        placeholder = { Text("سيظهر النص هنا...") },
                        minLines = 8
                    )
                }
            }
        } else {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF2F6))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("لأفضل نتيجة", color = Color(0xFF103B55), fontWeight = FontWeight.ExtraBold)
                    Text("• صوّر الورقة كاملة وبشكل مستقيم.\n• تجنّب الظلال والانعكاس والاهتزاز.\n• الخط المطبوع أوضح من الكتابة اليدوية.\n• دقّق الأسماء والتواريخ والمعدلات.", color = Color(0xFF526674), fontSize = 12.sp, lineHeight = 19.sp)
                }
            }
        }
        Card(onClick = { showOmr = true }, colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4E5))) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text("ماسح OMR", color = Color(0xFF8A5A20), fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f)); Icon(Icons.Default.ArrowForward, null, tint = Color(0xFF8A5A20)) }
                Text("افتح ماسح الاستمارات لإنشاء ورقة إجابة معيارية وقراءة الفقاعات مع تصحيح منظور الصورة.", color = Color(0xFF75552E), fontSize = 11.sp, lineHeight = 17.sp)
            }
        }
    }
}

private fun runLocalOcr(context: android.content.Context, uri: Uri): Pair<String, Int> {
    val dataRoot = File(context.filesDir, "tesseract")
    val tessData = File(dataRoot, "tessdata")
    if (!tessData.exists()) tessData.mkdirs()
    listOf("ara", "fra", "eng").forEach { lang ->
        val target = File(tessData, "$lang.traineddata")
        if (!target.exists() || target.length() < 100_000L) {
            context.assets.open("tessdata/$lang.traineddata").use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            }
        }
    }

    val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
    val isPdf = mime.contains("pdf") || uri.lastPathSegment.orEmpty().lowercase().endsWith(".pdf")
    var pdfFile: File? = null
    var confidenceTotal = 0
    var pagesRead = 0
    val output = StringBuilder()
    val engine = TessBaseAPI()
    try {
        if (!engine.init(dataRoot.absolutePath, "ara+fra+eng")) {
            throw IllegalStateException("تعذر تحميل بيانات العربية والفرنسية والإنجليزية. أعد تثبيت التطبيق.")
        }
        engine.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)

        fun recognize(bitmap: Bitmap, pageNumber: Int) {
            try {
                engine.setImage(bitmap)
                val pageText = engine.getUTF8Text().orEmpty().trim()
                confidenceTotal += engine.meanConfidence().coerceIn(0, 100)
                pagesRead++
                if (pageText.isNotBlank()) {
                    if (output.isNotEmpty()) output.append("\n\n")
                    if (isPdf) output.append("----- الصفحة $pageNumber -----\n")
                    output.append(pageText)
                }
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }

        if (isPdf) {
            val localPdf = File.createTempFile("morshid-ocr-", ".pdf", context.cacheDir)
            pdfFile = localPdf
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(localPdf).use { fileOutput -> input.copyTo(fileOutput) }
            } ?: throw IllegalArgumentException("تعذر فتح ملف PDF")
            ParcelFileDescriptor.open(localPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    if (renderer.pageCount == 0) throw IllegalArgumentException("ملف PDF لا يحتوي على صفحات")
                    val pageLimit = minOf(renderer.pageCount, 30)
                    for (index in 0 until pageLimit) {
                        renderer.openPage(index).use { page ->
                            val scale = minOf(2.0f, 1800f / page.width.toFloat())
                            val width = (page.width * scale).toInt().coerceAtLeast(1)
                            val height = (page.height * scale).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            recognize(bitmap, index + 1)
                        }
                    }
                    if (renderer.pageCount > pageLimit) {
                        output.append("\n\n[تمت قراءة أول $pageLimit صفحة فقط من ملف PDF]")
                    }
                }
            }
        } else {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalArgumentException("تعذر فتح الصورة")
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            var sample = 1
            while (options.outWidth / sample > 2600 || options.outHeight / sample > 3600) sample *= 2
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample })
                ?: throw IllegalArgumentException("صيغة الصورة غير مدعومة")
            val orientation = try {
                ExifInterface(bytes.inputStream()).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )
            } catch (_: Exception) { ExifInterface.ORIENTATION_NORMAL }
            val degrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            val upright = if (degrees == 0f) decoded else {
                val matrix = Matrix().apply { postRotate(degrees) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    .also { if (it !== decoded) decoded.recycle() }
            }
            recognize(upright, 1)
        }
        return output.toString().trim() to if (pagesRead == 0) 0 else confidenceTotal / pagesRead
    } finally {
        engine.recycle()
        pdfFile?.delete()
    }
}
