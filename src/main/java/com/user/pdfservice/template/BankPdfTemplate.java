package com.user.pdfservice.template;

import com.user.pdfservice.generator.PdfGenerator;
import com.user.pdfservice.model.Statement;

public interface BankPdfTemplate {
  byte[] generate(Statement stmt) throws Exception;

  /**
   * Whether this bank template applies its own library-specific encryption and
   * metadata (e.g. JasperReports RC4 / OpenPDF) instead of generic post-encryption.
   */
  default boolean handlesOwnEncryption() {
    return false;
  }

  /**
   * Bank-specific download filename for exported PDF statements.
   */
  default String buildDownloadFilename(Statement stmt) {
    return PdfGenerator.generateTimestampFilename();
  }
}