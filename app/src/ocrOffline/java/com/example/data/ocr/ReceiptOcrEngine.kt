package com.example.data.ocr

import android.content.Context
import android.net.Uri
import com.example.domain.service.OcrScanPhase
import com.example.domain.util.ParsedReceiptData
import com.example.domain.util.ReceiptOcrParser
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File

/**
 * Full offline OCR implementation backed by the statically bundled ML Kit model.
 */
object ReceiptOcrEngine {
  fun scanFile(
    context: Context,
    filePath: String,
    onPhase: (OcrScanPhase) -> Unit,
    onSuccess: (ParsedReceiptData) -> Unit,
    onError: (messageEn: String, messageBn: String) -> Unit,
  ) {
    onPhase(OcrScanPhase.SCANNING)
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    runCatching {
      val image = InputImage.fromFilePath(context, Uri.fromFile(File(filePath)))
      recognizer.process(image)
        .addOnSuccessListener { visionText ->
          onSuccess(ReceiptOcrParser.parse(visionText.text))
          recognizer.close()
        }
        .addOnFailureListener {
          recognizer.close()
          onError(
            "Could not scan this receipt. Please try again.",
            "রসিদটি স্ক্যান করা যায়নি। অনুগ্রহ করে আবার চেষ্টা করুন।",
          )
        }
    }.onFailure {
      runCatching { recognizer.close() }
      onError(
        "Could not open the receipt image for scanning.",
        "স্ক্যান করার জন্য রসিদের ছবিটি খোলা যায়নি।",
      )
    }
  }
}
