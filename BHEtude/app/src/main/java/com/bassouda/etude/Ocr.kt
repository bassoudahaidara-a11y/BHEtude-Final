package com.bassouda.etude

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Lecture de texte sur une image, SANS internet et sans Groq (ML Kit sur le téléphone). */
object Ocr {
    fun read(bmp: Bitmap): String {
        val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val r = Tasks.await(rec.process(InputImage.fromBitmap(bmp, 0)))
            return r.text
        } finally {
            rec.close()
        }
    }
}
