package com.user.pdfservice;

import com.user.pdfservice.model.*;
import com.user.pdfservice.template.kotaknew.KotakNewTemplate;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

public class KotakNewVerificationTest {

    private Statement createDummyKotakStatement(int txCount) {
        Statement stmt = new Statement();
        stmt.meta = new StatementMeta();
        stmt.meta.password = "1234";
        stmt.meta.generatedAt = "2024-01-31T12:00:00Z";
        stmt.meta.statementPeriodStart = "2024-01-01T00:00:00Z";
        stmt.meta.statementPeriodEnd = "2024-01-31T00:00:00Z";

        stmt.details = new StatementUserDetails();
        stmt.details.name = "RAJESH SHARMA";
        stmt.details.fullName = "RAJESH SHARMA";
        stmt.details.accountNumber = "9876543210";
        stmt.details.ifsc = "KKBK0000123";
        stmt.details.micr = "400485002";
        stmt.details.branch = "NARIMAN POINT";
        stmt.details.branchAddress = "GROUND FLOOR, BAKHTAWAR, NARIMAN POINT, MUMBAI 400021";
        stmt.details.branchPhoneNo = "022-66006022";
        stmt.details.address = "FLAT NO 402, PALM GROVE, ANDHERI WEST, MUMBAI 400058";
        stmt.details.email = "rajesh.sharma@example.com";
        stmt.details.phoneNumber = "9820123456";
        stmt.details.accountType = "811 Regular";
        stmt.details.crn = "123456789";
        stmt.details.nomineeName = "Registered";

        stmt.transactions = new ArrayList<>();
        for (int i = 1; i <= txCount; i++) {
            Transaction tx = new Transaction();
            tx.date = "2024-01-" + String.format("%02d", (i % 28) + 1) + "T10:30:00Z";
            tx.description = "UPI/402319876543/PAYMENT " + i + "/HDFC/user@hdfcbank";
            tx.reference = "TXN" + (100000 + i);
            tx.debit = i % 2 == 0 ? 250.00 : 0.00;
            tx.credit = i % 2 != 0 ? 500.00 : 0.00;
            tx.balance = 10000.00 + (i * 100.00);
            stmt.transactions.add(tx);
        }

        return stmt;
    }

    @Test
    void testKotakNewTemplateMultiPageGeneration() throws Exception {
        KotakNewTemplate template = new KotakNewTemplate();
        // 25 transactions will span Page 1, Page 2, Page 3 (summary), Page 4 (important info)
        Statement stmt = createDummyKotakStatement(25);

        byte[] pdfBytes = template.generate(stmt);
        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 0);

        try (PDDocument doc = PDDocument.load(pdfBytes, "1234")) {
            System.out.println("Generated PDF Page Count: " + doc.getNumberOfPages());
            assertTrue(doc.getNumberOfPages() >= 3, "Kotak statement should have at least 3-4 pages");

            PDFTextStripper stripper = new PDFTextStripper();
            String fullText = stripper.getText(doc);

            // Verify customer details
            assertTrue(fullText.contains("RAJESH SHARMA"), "Should contain customer name");
            assertTrue(fullText.contains("9876543210"), "Should contain account number");
            assertTrue(fullText.contains("811 Regular"), "Should contain account type");
            
            // Verify Important Information is present
            assertTrue(fullText.contains("Important Information"), "Should contain Important Information header");
            assertTrue(fullText.contains("TDS"), "Should contain TDS rules in Important Information");
            assertTrue(fullText.contains("End of Statement"), "Should contain End of Statement block");
            assertTrue(fullText.contains("Account Summary"), "Should contain Account Summary section");

            // Verify Page 1 text doesn't contain the branch phone number in the top details block
            stripper.setStartPage(1);
            stripper.setEndPage(1);
            String page1Text = stripper.getText(doc);
            assertFalse(page1Text.contains("Branch Phone"), "Page 1 right column should not contain Branch Phone");

            // Verify customer details on Page 2 and Page 3 headers
            if (doc.getNumberOfPages() >= 2) {
                stripper.setStartPage(2);
                stripper.setEndPage(2);
                String page2Text = stripper.getText(doc);
                assertTrue(page2Text.contains("RAJESH SHARMA"), "Page 2 header should contain Customer Name");
                assertTrue(page2Text.contains("9876543210"), "Page 2 header should contain Account Number");
            }

            if (doc.getNumberOfPages() >= 4) {
                org.apache.pdfbox.rendering.PDFRenderer renderer = new org.apache.pdfbox.rendering.PDFRenderer(doc);
                java.awt.image.BufferedImage bim = renderer.renderImageWithDPI(3, 150); // page index 3 (page 4)
                javax.imageio.ImageIO.write(bim, "PNG", new java.io.File("target/page4_preview.png"));
                System.out.println("Page 4 rendered successfully to target/page4_preview.png");
            }
        }
    }

    @Test
    void testKotakNewCkycOcrAndPdfGeneration() throws Exception {
        String sampleKotakText = """
                Account Statement
                01 Nov 2026 - 30 Nov 2026
                Kishan Vishwakarma Account No. 9947281077
                CRN xxxxxx478 Account Type Savings
                Branch Bhopal - Hamedia Road
                118
                Semra Kala Purushottam Nagar B Account Status Active
                Purushottam Nagar Semra Kala B Nominee Registered No
                Bhopal - 462010
                Madhya Pradesh - India Currency INDIAN RUPEE
                MICR 462485007 IFSC Code KKBK0005891
                CKYC Number xxxxxxxxxx6866
                Savings Account Transactions
                """;
        com.user.pdfservice.ocr.OcrResult ocr = com.user.pdfservice.ocr.OcrProcessingService.process(sampleKotakText);
        assertEquals("KOTAKNEW", ocr.bankName);
        assertEquals("xxxxxxxxxx6866", ocr.ckycr);
        assertFalse(ocr.address != null && ocr.address.contains("CKYC"), "Address should not contain CKYC line");

        Statement stmt = createDummyKotakStatement(25);
        stmt.details.fullName = "Kishan Vishwakarma";
        stmt.details.name = "Kishan Vishwakarma";
        stmt.details.crn = "xxxxxx478";
        stmt.details.address = "118\nSemra Kala Purushottam Nagar B\nPurushottam Nagar Semra Kala B\nBhopal - 462010\nMadhya Pradesh - India";
        stmt.details.micr = "462485007";
        stmt.details.ifsc = "KKBK0005891";
        stmt.details.ckycr = ocr.ckycr;
        stmt.details.accountNumber = "9947281077";
        stmt.details.accountType = "Savings";
        stmt.details.branch = "Bhopal - Hamedia Road";
        stmt.details.nomineeName = "No";

        KotakNewTemplate template = new KotakNewTemplate();
        byte[] pdfBytes = template.generate(stmt);
        java.nio.file.Files.write(new java.io.File("target/kotak_ckyc_verified.pdf").toPath(), pdfBytes);

        try (PDDocument doc = PDDocument.load(pdfBytes, "1234")) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(1);
            stripper.setEndPage(1);
            String page1Text = stripper.getText(doc);
            assertTrue(page1Text.contains("CKYC Number xxxxxxxxxx6866"), "Page 1 must render CKYC Number");

            org.apache.pdfbox.rendering.PDFRenderer renderer = new org.apache.pdfbox.rendering.PDFRenderer(doc);
            java.awt.image.BufferedImage bim = renderer.renderImageWithDPI(0, 150);
            javax.imageio.ImageIO.write(bim, "PNG", new java.io.File("target/kotak_ckyc_p1.png"));
        }
    }

    @Test
    void testKotakNewDescriptionWrappingMatchesOriginal() throws Exception {
        com.user.pdfservice.template.kotaknew.Fonts fonts = com.user.pdfservice.template.kotaknew.Fonts.load();
        float maxW = 149.47f;
        float sz = 7.68f;

        assertEquals(
                java.util.List.of("UPI/Burger", "Singh/YESB/598461551642/Payment from"),
                KotakNewTemplate.wrapDescriptionLines("UPI/Burger Singh/YESB/598461551642/Payment from", fonts.regular, sz, maxW)
        );
        assertEquals(
                java.util.List.of("UPI/Thakur", "Sahabcy/YESB/363536327400/Payment from"),
                KotakNewTemplate.wrapDescriptionLines("UPI/Thakur Sahabcy/YESB/363536327400/Payment from", fonts.regular, sz, maxW)
        );
        assertEquals(
                java.util.List.of("UPI/Devendra/YESB/690592691394/Payment", "from"),
                KotakNewTemplate.wrapDescriptionLines("UPI/Devendra/YESB/690592691394/Payment from", fonts.regular, sz, maxW)
        );
        assertEquals(
                java.util.List.of("UPI/ZUDIO A UNIT", "O/HDFC/418019968703/Payment from"),
                KotakNewTemplate.wrapDescriptionLines("UPI/ZUDIO A UNIT O/HDFC/418019968703/Payment from", fonts.regular, sz, maxW)
        );
        assertEquals(
                java.util.List.of("UPI/MCDONALDS/HDFC/784535794359/Payme", "nt from"),
                KotakNewTemplate.wrapDescriptionLines("UPI/MCDONALDS/HDFC/784535794359/Payment from", fonts.regular, sz, maxW)
        );
        assertEquals(
                java.util.List.of("UPI/8827726901ptye/SBIN/388703213405/Pay", "ment from"),
                KotakNewTemplate.wrapDescriptionLines("UPI/8827726901ptye/SBIN/388703213405/Payment from", fonts.regular, sz, maxW)
        );
    }
}

