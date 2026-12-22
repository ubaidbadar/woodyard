package app.woodyard.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import app.woodyard.data.AuthRepository
import app.woodyard.data.UserError
import app.woodyard.data.export.PdfLook
import app.woodyard.data.export.Report
import app.woodyard.data.model.Business
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Both export screens use the selected business's own cached or remote logo, never another workspace's. */
suspend fun renderBusinessPdf(auth: AuthRepository, business: Business, report: Report, look: PdfLook = PdfLook.Statement): ByteArray {
    val logo = business.logoPhotoId?.let { id ->
        try {
            PhotoFiles.load(id) { auth.businessLogo(business.id, it) }
                ?: throw UserError("Could not load the business logo. Try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            throw UserError("Could not load the business logo. Try again.")
        }
    }
    return withContext(Dispatchers.Default) { renderPdf(report, logo, look) }
}

/** The chosen look: a formal A5 statement or one long phone-width page. Selectable text, one small embedded logo. */
internal fun renderPdf(report: Report, logoBytes: ByteArray? = null, look: PdfLook = PdfLook.Statement): ByteArray {
    val logo = logoBytes?.let(::pdfLogo)
    return try {
        when (look) {
            PdfLook.Statement -> PdfStatementRenderer(report, logo).render()
            PdfLook.Phone -> PdfPhoneRenderer(report, logo).render()
        }
    } finally {
        logo?.recycle()
    }
}

/** A 40pt mark needs only 144px even for high-density viewing. Keep aspect ratio and white paper. */
private fun pdfLogo(bytes: ByteArray): Bitmap {
    val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        ?: throw UserError("Could not load the business logo. Try again.")
    return try {
        val scale = minOf(1f, 144f / maxOf(source.width, source.height))
        val bitmap = Bitmap.createBitmap(
            (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, null, RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat()),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        bitmap.setHasAlpha(false)
        bitmap
    } finally {
        source.recycle()
    }
}
