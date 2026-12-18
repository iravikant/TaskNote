package com.tasknote

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.OutputStream

internal fun Context.save(uri: Uri?, write: (OutputStream) -> Unit) {
    if (uri == null) return
    val ok = runCatching { contentResolver.openOutputStream(uri)!!.use(write) }.isSuccess
    Toast.makeText(this, if (ok) "File saved" else "Couldn't save the file. Try another folder.", Toast.LENGTH_SHORT).show()
}

fun pdf(lines: List<List<String>>, out: OutputStream) {
    val doc = PdfDocument()
    val paint = Paint().apply { textSize = 11f }
    lines.chunked(40).forEachIndexed { n, chunk ->
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, n + 1).create())
        chunk.forEachIndexed { y, row ->
            row.forEachIndexed { x, text ->
                page.canvas.drawText(if (row.size > 1) text.take(14) else text, 40f + x * 105f, 50f + y * 19f, paint)
            }
        }
        doc.finishPage(page)
    }
    try { doc.writeTo(out) } finally { doc.close() }
}

@Composable
fun ScoreExport(g: Game, scores: List<Score>) {
    val context = LocalContext.current
    val brand = LocalBrand.current
    val style = remember(brand) { ReportStyle(brand.start.toArgb(), brand.mid.toArgb(), brand.end.toArgb()) }
    val save = rememberLauncherForActivityResult(CreateDocument("application/pdf")) { uri ->
        context.save(uri) { reportPdf(buildReport(g, scores), style, it) }
    }
    val image = rememberLauncherForActivityResult(CreateDocument("image/png")) { uri ->
        context.save(uri) { reportPng(buildReport(g, scores), style, it) }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SoftButton("Share scorecard", {
            val text = scorecard(g, scores).joinToString("\n") { it.joinToString(" | ") }
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(send, "Share scorecard"))
        })
        SoftButton("Save PDF report", { save.launch("call-break-${g.id}.pdf") })
        SoftButton("Save image", { image.launch("call-break-${g.id}.png") })
    }
}
