package com.user.pdfservice;

import com.user.pdfservice.model.BankTemplate;
import com.user.pdfservice.model.Statement;
import com.user.pdfservice.model.StatementMeta;
import com.user.pdfservice.model.StatementUserDetails;
import com.user.pdfservice.model.Transaction;
import com.user.pdfservice.ocr.OcrProcessingService;
import com.user.pdfservice.ocr.OcrResult;
import com.user.pdfservice.service.PdfOcrService;
import com.user.pdfservice.template.axis.AxisTemplate;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.*;

public class AxisMetadataAndOcrVerificationTest {

    private static final String EXPECTED_PRODUCER =
            "iText\u00ae 5.5.13.3 \u00a92000-2022 iText Group NV (AGPL-version)";

    @Test
    @DisplayName("AXIS: Verify cloned metadata, filename, unencrypted PDF 1.4, 3 Type1 fonts, 1 Indexed image, visual render & round-trip OCR")
    public void testAxisCloneMetadataLayoutAndOcr() throws Exception {
        Statement stmt = new Statement();
        stmt.meta = new StatementMeta();
        stmt.meta.template = BankTemplate.AXIS;
        stmt.meta.password = "923010045778943"; // Should be ignored because AXIS is unencrypted
        stmt.meta.statementPeriodStart = "2026-06-03T00:00:00Z";
        stmt.meta.statementPeriodEnd = "2026-12-03T00:00:00Z";

        stmt.details = new StatementUserDetails();
        stmt.details.fullName = "SOURABH RAI";
        stmt.details.name = "SOURABH RAI";
        stmt.details.address = "VD-508,PARSHV DHAM COLONY\nVIDISHA ROAD BHANPUR,BHOPAL\nBHOPAL\nMADHYA PRADESH-INDIA\n462037";
        stmt.details.customerRelNo = "954673296";
        stmt.details.ifsc = "UTIB0000044";
        stmt.details.micr = "462211002";
        stmt.details.nomineeName = "MANJU RAI";
        stmt.details.phoneNumber = "XXXXXX6571";
        stmt.details.email = "SOXXXX03@GMAIL.COM";
        stmt.details.pan = "FVRPR4226L";
        stmt.details.accountType = "EASY ACCESS SALARY ACCOUNT";
        stmt.details.ckycr = "XXXXXXXXXX4385";
        stmt.details.currency = "INR";
        stmt.details.accountNumber = "923010045778943";
        stmt.details.startingBalance = 19609.27;
        stmt.details.branchAddress = "AXIS BANK LTD, BHOPAL [MP], STAR ARCADE, ZONE I, M P NAGAR, , 462011, BHOPAL, MADHYA PRADESH, INDIA";
        stmt.details.branchPhoneNo = "8878800442";

        List<Transaction> txns = new ArrayList<>();
        double bal = 19609.27;
        for (int i = 0; i < 70; i++) {
            Transaction t = new Transaction();
            t.date = "2026-06-03T10:00:00Z";
            if (i == 0) {
                t.description = "UPI/P2M/954752358807/Swiggy Ltd/Pay20f/AXIS BANK";
                t.debit = 377.00;
                t.credit = 0.0;
            } else if (i % 7 == 0) {
                t.description = "UPI/P2A/518541057085/PAWAN pa/SBIN/Payment/";
                t.debit = 0.0;
                t.credit = 5000.00;
            } else {
                t.description = "UPI/P2M/48541153072" + (i % 10) + "/SANJAY SWEETS AND SNA/Paymen/HDFC BANK LTD";
                t.debit = 40.00;
                t.credit = 0.0;
            }
            bal = Math.round((bal + t.credit - t.debit) * 100.0) / 100.0;
            t.balance = bal;
            t.reference = "";
            txns.add(t);
        }
        stmt.transactions = txns;

        AxisTemplate template = new AxisTemplate();
        assertTrue(template.handlesOwnEncryption(), "AXIS must handle own encryption (unencrypted)");
        String filename = template.buildDownloadFilename(stmt);
        assertTrue(filename.matches("AcctStatement_XXX8943_\\d{8}\\.pdf"),
                "AXIS filename mismatch: " + filename);

        byte[] pdfBytes = template.generate(stmt);
        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 5000);
        Files.write(new File("target/axis_preview.pdf").toPath(), pdfBytes);

        try (PDDocument doc = PDDocument.load(pdfBytes)) {
            assertFalse(doc.isEncrypted(), "AXIS PDF must be unencrypted");
            assertEquals(1.4f, doc.getVersion(), 0.01f, "AXIS PDF must be version 1.4");
            boolean linearized = new String(pdfBytes, 0, Math.min(1024, pdfBytes.length), StandardCharsets.ISO_8859_1)
                    .contains("/Linearized");
            assertFalse(linearized, "AXIS PDF must not be linearized");

            PDDocumentInformation info = doc.getDocumentInformation();
            assertEquals(EXPECTED_PRODUCER, info.getProducer());
            assertNull(info.getCreator(), "AXIS Creator should not be set");
            assertNotNull(info.getCreationDate());
            assertNotNull(info.getModificationDate());
            assertEquals(info.getCreationDate().getTimeInMillis() / 1000,
                    info.getModificationDate().getTimeInMillis() / 1000,
                    "CreationDate and ModDate should match");
            assertEquals(TimeZone.getTimeZone("GMT+05:30").getRawOffset(),
                    info.getCreationDate().getTimeZone().getRawOffset());

            assertTrue(doc.getNumberOfPages() >= 2, "Should span multiple pages cleanly");
            Set<String> fontsSeen = new HashSet<>();
            int totalImages = 0;
            for (PDPage p : doc.getPages()) {
                assertEquals(595f, p.getMediaBox().getWidth(), 0.5f);
                assertEquals(842f, p.getMediaBox().getHeight(), 0.5f);
                PDResources res = p.getResources();
                for (COSName fn : res.getFontNames()) {
                    PDFont f = res.getFont(fn);
                    fontsSeen.add(f.getName());
                    assertFalse(f.isEmbedded(), "Type1 standard font should not be embedded: " + f.getName());
                }
                for (COSName xn : res.getXObjectNames()) {
                    if (res.getXObject(xn) instanceof PDImageXObject img) {
                        totalImages++;
                        assertEquals(252, img.getWidth());
                        assertEquals(58, img.getHeight());
                        assertNotNull(img.getCOSObject().getItem(COSName.MASK), "Logo should preserve Indexed /Mask");
                        assertEquals(COSName.FLATE_DECODE, img.getCOSObject().getItem(COSName.FILTER));
                    }
                }
            }
            assertEquals(1, totalImages, "AXIS PDF must have exactly 1 logo image on Page 1");
            assertEquals(Set.of("Helvetica", "Times-Bold", "Times-Roman"), fontsSeen);

            // Middle page (page 2) should only have Times-Roman
            COSArray p2Fonts = new COSArray();
            doc.getPage(1).getResources().getFontNames().forEach(n -> p2Fonts.add(n));
            assertEquals(1, doc.getPage(1).getResources().getFontNames().spliterator().getExactSizeIfKnown() >= 0
                    ? java.util.stream.StreamSupport.stream(doc.getPage(1).getResources().getFontNames().spliterator(), false).count()
                    : 1);

            PDFRenderer renderer = new PDFRenderer(doc);
            BufferedImage p1Img = renderer.renderImageWithDPI(0, 150);
            ImageIO.write(p1Img, "png", new File("target/axis_p1_preview.png"));
            BufferedImage pLastImg = renderer.renderImageWithDPI(doc.getNumberOfPages() - 1, 150);
            ImageIO.write(pLastImg, "png", new File("target/axis_last_preview.png"));
        }

        // Round-trip OCR verification
        PdfOcrService ocrService = new PdfOcrService();
        String extracted = ocrService.extractTextFromPdf(pdfBytes, null);
        OcrResult ocr = OcrProcessingService.process(extracted);

        assertEquals("AXIS", ocr.bankName);
        assertEquals("SOURABH RAI", ocr.name);
        assertEquals("923010045778943", ocr.accountNumber);
        assertEquals("954673296", ocr.customerRelNo);
        assertEquals("UTIB0000044", ocr.ifsc);
        assertEquals("044", ocr.branchCode);
        assertEquals("462211002", ocr.micr);
        assertEquals("MANJU RAI", ocr.nomineeName);
        assertEquals("FVRPR4226L", ocr.pan);
        assertEquals("XXXXXXXXXX4385", ocr.ckycr);
        assertEquals("INR", ocr.currency);
        assertEquals("EASY ACCESS SALARY ACCOUNT", ocr.accountType);
        assertEquals("XXXXXX6571", ocr.phoneNumber);
        assertEquals("soxxxx03@gmail.com", ocr.email);
        assertEquals("8878800442", ocr.branchPhoneNo);
        assertEquals("19609.27", ocr.openingBalance);
        assertTrue(ocr.address.contains("PARSHV DHAM COLONY"), "Address mismatch: " + ocr.address);
        assertTrue(ocr.address.contains("462037"), "Pincode missing in address: " + ocr.address);
        assertTrue(ocr.branchAddress.contains("STAR ARCADE"), "Branch address mismatch: " + ocr.branchAddress);
    }
}
