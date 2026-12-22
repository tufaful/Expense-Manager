package com.example.data.ocr

import android.content.Context
import android.net.Uri
import com.example.domain.service.OcrScanPhase
import com.example.domain.util.ParsedReceiptData
import com.example.domain.util.ReceiptOcrParser
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState.STATE_CANCELED
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState.STATE_FAILED
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight Play Services OCR implementation. Delegates optional module download to Google Play
 * Services via ModuleInstallClient without requiring the INTERNET permission in the app manifest.
 */
object ReceiptOcrEngine {
  private const val ERR_SETUP_EN =
    "Internet & Google Play Services are required for first-time OCR setup. Your receipt photo is saved."
  private const val ERR_SETUP_BN =
    "প্রথমবার OCR চালুর জন্য ইন্টারনেট ও Google Play Services প্রয়োজন। রসিদের ছবিটি নিরাপদে সংরক্ষিত আছে।"

  fun scanFile(
    context: Context,
    filePath: String,
    onPhase: (OcrScanPhase) -> Unit,
    onSuccess: (ParsedReceiptData) -> Unit,
    onError: (messageEn: String, messageBn: String) -> Unit,
  ) {
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    val closed = AtomicBoolean(false)
    val safeClose = {
      if (closed.compareAndSet(false, true)) {
        runCatching { recognizer.close() }
      }
    }

    val moduleInstallClient = ModuleInstall.getClient(context)
    moduleInstallClient.areModulesAvailable(recognizer)
      .addOnSuccessListener { response ->
        if (response.areModulesAvailable()) {
          processImage(context, filePath, recognizer, safeClose, onPhase, onSuccess, onError)
        } else {
          onPhase(OcrScanPhase.DOWNLOADING_MODULE)
          val handled = AtomicBoolean(false)
          lateinit var statusListener: InstallStatusListener
          val finishDownloadError = {
            if (handled.compareAndSet(false, true)) {
              runCatching { moduleInstallClient.unregisterListener(statusListener) }
              safeClose()
              onError(ERR_SETUP_EN, ERR_SETUP_BN)
            }
          }
          statusListener = InstallStatusListener { update: ModuleInstallStatusUpdate ->
            when (update.installState) {
              STATE_COMPLETED -> {
                if (handled.compareAndSet(false, true)) {
                  runCatching { moduleInstallClient.unregisterListener(statusListener) }
                  processImage(context, filePath, recognizer, safeClose, onPhase, onSuccess, onError)
                }
              }
              STATE_FAILED, STATE_CANCELED -> finishDownloadError()
              else -> Unit
            }
          }

          val request = ModuleInstallRequest.newBuilder()
            .addApi(recognizer)
            .setListener(statusListener)
            .build()

          moduleInstallClient.installModules(request)
            .addOnSuccessListener { installResponse ->
              if (installResponse.areModulesAlreadyInstalled() && handled.compareAndSet(false, true)) {
                runCatching { moduleInstallClient.unregisterListener(statusListener) }
                processImage(context, filePath, recognizer, safeClose, onPhase, onSuccess, onError)
              }
            }
            .addOnFailureListener {
              finishDownloadError()
            }
        }
      }
      .addOnFailureListener {
        // Fallback: try direct processing if Play Services availability API fails on a device
        processImage(context, filePath, recognizer, safeClose, onPhase, onSuccess) { _, _ ->
          onError(ERR_SETUP_EN, ERR_SETUP_BN)
        }
      }
  }

  private fun processImage(
    context: Context,
    filePath: String,
    recognizer: TextRecognizer,
    safeClose: () -> Unit,
    onPhase: (OcrScanPhase) -> Unit,
    onSuccess: (ParsedReceiptData) -> Unit,
    onError: (messageEn: String, messageBn: String) -> Unit,
  ) {
    onPhase(OcrScanPhase.SCANNING)
    runCatching {
      val image = InputImage.fromFilePath(context, Uri.fromFile(File(filePath)))
      recognizer.process(image)
        .addOnSuccessListener { visionText ->
          onSuccess(ReceiptOcrParser.parse(visionText.text))
          safeClose()
        }
        .addOnFailureListener {
          safeClose()
          onError(
            "Could not scan this receipt. Please try again.",
            "রসিদটি স্ক্যান করা যায়নি। অনুগ্রহ করে আবার চেষ্টা করুন।",
          )
        }
    }.onFailure {
      safeClose()
      onError(
        "Could not open the receipt image for scanning.",
        "স্ক্যান করার জন্য রসিদের ছবিটি খোলা যায়নি।",
      )
    }
  }
}
