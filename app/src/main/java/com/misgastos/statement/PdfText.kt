package com.misgastos.statement

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper

/** Resultado de intentar abrir un PDF. */
sealed interface PdfOpen {
    data class Ok(val text: String) : PdfOpen
    /** El PDF tiene contraseña y la que se probó no sirve (o no se dio ninguna). */
    data object NeedsPassword : PdfOpen
    data object NotPdf : PdfOpen
}

/** Abre PDF dentro del teléfono con PdfBox. El archivo nunca sale del dispositivo. */
object PdfText {
    @Volatile private var ready = false

    fun open(context: Context, bytes: ByteArray, password: String): PdfOpen {
        if (!ready) { PDFBoxResourceLoader.init(context.applicationContext); ready = true }
        return try {
            PDDocument.load(bytes, password).use { doc ->
                // Orden del contenido, no por posición: así cada renglón de la tabla sale completo.
                PdfOpen.Ok(PDFTextStripper().apply { sortByPosition = false }.getText(doc))
            }
        } catch (e: InvalidPasswordException) {
            PdfOpen.NeedsPassword
        } catch (e: Exception) {
            PdfOpen.NotPdf
        }
    }
}
