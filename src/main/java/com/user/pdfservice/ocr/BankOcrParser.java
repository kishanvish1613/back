package com.user.pdfservice.ocr;

/**
 * Contract for per-bank OCR text parsers.
 * Each bank template maintains its own isolated parser implementation.
 */
public interface BankOcrParser {
    String bankCode();

    void parse(OcrResult result, String cleanedText);
}
