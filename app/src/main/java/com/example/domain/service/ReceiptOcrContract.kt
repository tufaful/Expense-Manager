package com.example.domain.service

/**
 * High-level status phases reported by the active receipt OCR engine implementation
 * (bundled offline ML Kit vs. Play Services on-demand ML Kit).
 */
enum class OcrScanPhase {
  DOWNLOADING_MODULE,
  SCANNING,
}
