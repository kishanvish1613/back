package com.user.pdfservice.template.axis;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.lowagie.text.Document;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfWriter;
import com.user.pdfservice.model.Statement;
import com.user.pdfservice.model.Transaction;

public final class AxisTransactionRenderer {

    private static final float X_DATE = 38.54f;
    private static final float X_CHQ = 85.5f;
    private static final float X_PART = 132.14f;
    private static final float PART_TEXT_WIDTH = 184.28f;
    private static final float R_DEBIT = 381.18f;
    private static final float R_CREDIT = 443.94f;
    private static final float R_BAL = 532.85f;
    private static final float X_INIT = 539.17f;
    private static final float X_INIT_TEXT = 537.80f;
    private static final float X_BR = 540.93f;

    private static final float HEADER_Y = 585f;
    private static final float HEADER_TEXT_Y = 596f;
    private static final float HEADER_H = 22f;

    private static final float OPEN_Y = 565f;
    private static final float OPEN_TEXT_Y = 567f;
    private static final float OPEN_H = 20f;

    private static final float PAGE1_TXN_START_Y = 565f;
    private static final float PAGE_TXN_START_Y = 806f;
    private static final float PAGE_BOTTOM_Y = 36f;

    private static final float FOOTER_LEFT_X = 38f;
    private static final float FOOTER_FONT_SIZE = 9f;
    private static final float FOOTER_LINE_GAP = 9f;
    private static final float FOOTER_BOTTOM_MARGIN = 36f;

    private static final float LEGEND_LEFT_X = 36f;
    private static final float LEGEND_LINE_GAP = 13.5f;

    private static final String[] FOOTER_PARAGRAPHS = new String[] {
            "Unless the constituent notifies the bank immediately of any discrepancy found by him/her in this statement of Account, it will be taken that he/she has found the account correct.",
            "The closing balance as shown/displayed includes not only the credit balance and / or overdraft limit, but also funds which are under clearing. It excludes the amount marked as lien, if any. Hence the closing balance displayed may not be the effective available balance. For any further clarifications, please contact the Branch.",
            "We would like to reiterate that, as a policy, Axis Bank never asks you to share, disclose, or revalidate your login Id, password or debit card number number through emails OR phone call Further,we would like to reiterate that Axis Bank shall not be liable for any losses arising from you sharing/disclosing of your login id, password and debit card number to anyone. Please co-operate by forwarding all such suspicious/spam emails, if received by you, to customer.service@axis.bank.in",
            "With effect from 1st August 2016, the replacement charges for Debit card and ATM card applicable on Current accounts have been revised. To know more about the applicable charges,please visit www.axis.bank.in",
            "Deposit Insurance and Credit Guarantee Corporation (DICGC) insurance cover is applicable in all Banks' deposits, such as savings, current, fixed, recurring etc* up to maximum amount of Rs 5 Lakh including principal & interest both* (* or exceptions and details please refer www.dicgc.org.in )",
            "In compliance with regulatory guidelines, the non-CTS cheque books attached to the accounts would be destroyed in banks core banking System. Thus, Non CTS cheques will not be valid for CASH, Clearing and Transfer transactions",
            "To ensure you never miss any critical communication from us, it is important that your latest / correct mobile number and email ID are updated in our records. Kindly visit your nearest Axis Bank Loan Centre /Branch / Agri area office for updating your latest / correct mobile number and email ID in our records. You can also update your email ID using Internet Banking & Mobile Banking App, open",
            "REGISTERED OFFICE - AXIS BANK LTD,TRISHUL,Opp. Samartheswar Temple, Near Law Garden, Ellisbridge, Ahmedabad . 380006."
    };

    private static final String[] LEGENDS = {
            "ICONN-Transaction trough Internet Banking",
            "VMT-ICON-Visa Money Transfer through Internet Banking",
            "AUTOSWEEP-Transfer to linked fixed deposit",
            "REV SWEEP-Interest on Linked fixed Deposit",
            "SWEEP TRF-Transfer from Linked Fixed Deposit / Account",
            "VMT-Visa Money Transfer through ATM",
            "CWDR-Cash Withdrawal through ATM",
            "PUR-POS purchase",
            "TIP/ SCG-Surcharge on usage of debit card at pumps/railway ticket purchase or hotel tips",
            "RATE.DIFF-Difference in rates on usage of card internationally",
            "CLG-Cheque Clearing Transaction",
            "EDC-Credit transaction through EDC Machine",
            "SETU -Seamless electronic fund transfer through AXIS Bank",
            "Int.pd-Interest paid to customer",
            "Int.Coll-Interest collected from the customer"
    };

    private final Statement stmt;
    private final List<Transaction> txns;

    public AxisTransactionRenderer(Statement stmt) {
        this.stmt = stmt;
        this.txns = stmt.transactions != null ? stmt.transactions : List.of();
    }

    public void render(Document doc, PdfWriter writer, Fonts fonts) {
        PdfContentByte cb = writer.getDirectContent();
        BaseFont helvetica = fonts.helvetica.getBaseFont();
        BaseFont bold = fonts.timesBold.getBaseFont();
        BaseFont body = fonts.timesRoman.getBaseFont();

        String initBr = resolveInitBranch(stmt);

        float y = PAGE1_TXN_START_Y;

        drawHeaderGrid(cb);
        drawHeaderText(cb, bold);
        drawOpeningGrid(cb);
        drawOpeningBalance(cb, bold, stmt.details != null ? stmt.details.startingBalance : 0.0);

        double totalDebit = 0.0;
        double totalCredit = 0.0;
        double closingBalance = stmt.details != null ? stmt.details.startingBalance : 0.0;

        for (Transaction tx : txns) {
            List<String> partLines = wrapParticulars(body, 9f, PART_TEXT_WIDTH, tx.description);
            float rowHeight = rowHeightForLineCount(partLines.size());

            if (y - rowHeight < PAGE_BOTTOM_Y) {
                doc.newPage();
                cb = writer.getDirectContent();
                y = PAGE_TXN_START_Y;
            }

            float bottomY = y - rowHeight;
            drawTxnGrid(cb, bottomY, rowHeight);
            y = bottomY;

            String chqNo = cleanChqNo(tx.reference);
            drawTransactionText(
                    cb,
                    body,
                    y,
                    formatDate(tx.date),
                    chqNo,
                    partLines,
                    formatAmountOrEmpty(tx.debit),
                    formatAmountOrEmpty(tx.credit),
                    formatBalance(tx.balance),
                    initBr
            );

            totalDebit += tx.debit;
            totalCredit += tx.credit;
            closingBalance = tx.balance;
        }

        // Totals + Closing Balance rows (22f + 20f = 42f)
        if (y - 42f < PAGE_BOTTOM_Y) {
            doc.newPage();
            cb = writer.getDirectContent();
            y = PAGE_TXN_START_Y;
        }

        y -= 22f;
        drawTransactionTotalRow(cb, bold, y,
                formatBalance(totalDebit),
                formatBalance(totalCredit));

        y -= 20f;
        drawClosingBalanceRow(cb, bold, y, formatBalance(closingBalance));

        y -= 29f;
        String branchAddress = stmt.details != null ? stmt.details.branchAddress : "";
        String branchPhone = (stmt.details != null && stmt.details.branchPhoneNo != null && !stmt.details.branchPhoneNo.trim().isEmpty())
                ? stmt.details.branchPhoneNo.trim()
                : "8878800442";

        y = drawFooterAndBranchAddress(doc, writer, fonts, y, branchAddress, branchPhone);
        y = drawLegendsAndSignoff(doc, writer, fonts, y - 20f, helvetica, bold, body);
        drawEndOfStatement(doc, writer, fonts, y - 30f);
    }

    private static String resolveInitBranch(Statement stmt) {
        if (stmt != null && stmt.details != null) {
            if (stmt.details.branchCode != null && !stmt.details.branchCode.trim().isEmpty()) {
                String bc = stmt.details.branchCode.trim();
                return bc.length() > 3 ? bc.substring(bc.length() - 3) : bc;
            }
            if (stmt.details.ifsc != null && stmt.details.ifsc.trim().length() >= 3) {
                String ifsc = stmt.details.ifsc.trim();
                return ifsc.substring(ifsc.length() - 3);
            }
        }
        return "044";
    }

    private static String cleanChqNo(String ref) {
        if (ref == null) return "";
        String t = ref.trim();
        if (t.isEmpty() || "-".equals(t) || "000000".equals(t)) {
            return "";
        }
        return t;
    }

    private void drawTxnGrid(PdfContentByte cb, float y, float h) {
        cb.setLineWidth(0.5f);
        cb.rectangle(36f, y, 47.07f, h);
        cb.rectangle(83.07f, y, 47.07f, h);
        cb.rectangle(130.14f, y, 188.28f, h);
        cb.rectangle(318.42f, y, 62.76f, h);
        cb.rectangle(381.18f, y, 62.76f, h);
        cb.rectangle(443.94f, y, 88.91f, h);
        cb.rectangle(532.85f, y, 26.15f, h);
        cb.stroke();
    }

    private void drawTransactionTotalRow(PdfContentByte cb, BaseFont f, float y, String debit, String credit) {
        float h = 22f;
        drawTxnGrid(cb, y, h);

        text(cb, f, 9, 132.14f, y + 2f, "TRANSACTION TOTAL");
        right(cb, f, 9f, R_DEBIT, y + 2f, debit);
        right(cb, f, 9f, R_CREDIT, y + 2f, credit);
    }

    private void drawClosingBalanceRow(PdfContentByte cb, BaseFont f, float y, String balance) {
        float h = 20f;
        drawTxnGrid(cb, y, h);

        text(cb, f, 9, 132.14f, y + 2f, "CLOSING BALANCE");
        right(cb, f, 9f, R_BAL, y + 2f, balance);
    }

    private void drawHeaderGrid(PdfContentByte cb) {
        cb.setLineWidth(0.5f);
        cb.rectangle(36f, HEADER_Y, 47.07f, HEADER_H);
        cb.rectangle(83.07f, HEADER_Y, 47.07f, HEADER_H);
        cb.rectangle(130.14f, HEADER_Y, 188.28f, HEADER_H);
        cb.rectangle(318.42f, HEADER_Y, 62.76f, HEADER_H);
        cb.rectangle(381.18f, HEADER_Y, 62.76f, HEADER_H);
        cb.rectangle(443.94f, HEADER_Y, 88.91f, HEADER_H);
        cb.rectangle(532.85f, HEADER_Y, 26.15f, HEADER_H);
        cb.stroke();
    }

    private void drawHeaderText(PdfContentByte cb, BaseFont f) {
        text(cb, f, 9, 39.66f, HEADER_TEXT_Y, "Tran Date");
        text(cb, f, 9, 91.73f, HEADER_TEXT_Y, "Chq No");
        text(cb, f, 9, 202.78f, HEADER_TEXT_Y, "Particulars");
        text(cb, f, 9, 339.30f, HEADER_TEXT_Y, "Debit");
        text(cb, f, 9, 400.06f, HEADER_TEXT_Y, "Credit");
        text(cb, f, 9, 473.14f, HEADER_TEXT_Y, "Balance");

        cb.beginText();
        cb.setFontAndSize(f, 9);
        cb.setTextMatrix(X_INIT_TEXT, HEADER_TEXT_Y);
        cb.showText("Init.");
        cb.setTextMatrix(X_BR, HEADER_TEXT_Y - 9f);
        cb.showText("Br");
        cb.endText();
    }

    private void drawOpeningGrid(PdfContentByte cb) {
        drawTxnGrid(cb, OPEN_Y, OPEN_H);
    }

    private void drawOpeningBalance(PdfContentByte cb, BaseFont f, double openingBalance) {
        text(cb, f, 9, 132.14f, OPEN_TEXT_Y, "OPENING BALANCE");
        right(cb, f, 9f, R_BAL, OPEN_TEXT_Y, formatBalance(openingBalance));
    }

    private void right(PdfContentByte cb, BaseFont f, float size, float rightX, float y, String v) {
        float w = f.getWidthPoint(v, size);
        text(cb, f, size, rightX - w - 2f, y, v);
    }

    private void text(PdfContentByte cb, BaseFont f, float size, float x, float y, String v) {
        cb.beginText();
        cb.setFontAndSize(f, size);
        cb.setTextMatrix(x, y);
        cb.showText(v == null ? "" : v);
        cb.endText();
    }

    private static List<String> wrapParticulars(BaseFont font, float size, float maxWidth, String raw) {
        List<String> lines = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            lines.add("");
            return lines;
        }
        for (String hardLine : raw.replace("\r", "").split("\n")) {
            String trimmed = hardLine.trim();
            if (trimmed.isEmpty()) continue;

            // Split into tokens keeping spaces and delimiters ('/', '-') attached appropriately
            List<String> tokens = new ArrayList<>();
            StringBuilder tok = new StringBuilder();
            for (int i = 0; i < trimmed.length(); i++) {
                char c = trimmed.charAt(i);
                if (c == '/' || c == '-') {
                    if (tok.length() > 0) {
                        tokens.add(tok.toString());
                        tok.setLength(0);
                    }
                    tok.append(c);
                } else if (c == ' ') {
                    if (tok.length() > 0) {
                        tokens.add(tok.toString());
                        tok.setLength(0);
                    }
                    tokens.add(" ");
                } else {
                    tok.append(c);
                }
            }
            if (tok.length() > 0) tokens.add(tok.toString());

            StringBuilder cur = new StringBuilder();
            for (String t : tokens) {
                if (" ".equals(t) && cur.length() == 0) continue;
                String candidate = cur.toString() + t;
                if (font.getWidthPoint(candidate.trim(), size) <= maxWidth) {
                    cur.append(t);
                } else {
                    if (cur.length() > 0) {
                        lines.add(cur.toString().trim());
                        cur.setLength(0);
                    }
                    String tTrim = t.trim();
                    if (font.getWidthPoint(tTrim, size) <= maxWidth) {
                        cur.append(tTrim);
                    } else {
                        for (int ci = 0; ci < tTrim.length(); ci++) {
                            char ch = tTrim.charAt(ci);
                            if (font.getWidthPoint(cur.toString() + ch, size) > maxWidth && cur.length() > 0) {
                                lines.add(cur.toString());
                                cur.setLength(0);
                            }
                            cur.append(ch);
                        }
                    }
                }
            }
            if (cur.length() > 0 && !cur.toString().trim().isEmpty()) {
                lines.add(cur.toString().trim());
            }
        }
        if (lines.isEmpty()) lines.add("");
        return lines;
    }

    private static String formatDate(String d) {
        if (d == null || d.isBlank()) return "";
        String s = d.trim();
        try {
            return DateTimeFormatter.ofPattern("dd-MM-yyyy").withZone(ZoneOffset.UTC).format(Instant.parse(s));
        } catch (Exception ignored) {
        }
        if (s.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return LocalDate.parse(s).format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        }
        return s.replace('/', '-');
    }

    private static String formatAmountOrEmpty(double v) {
        return v == 0 ? "" : String.format(Locale.ENGLISH, "%.2f", v);
    }

    private static String formatBalance(double v) {
        if (Math.abs(v) < 0.005) {
            return ".00";
        }
        return String.format(Locale.ENGLISH, "%.2f", v);
    }

    private static float rowHeightForLineCount(int lines) {
        int count = Math.max(1, lines);
        return 4f + count * 9f;
    }

    private void drawTransactionText(
            PdfContentByte cb,
            BaseFont f,
            float gridY,
            String date,
            String chqNo,
            List<String> lines,
            String debit,
            String credit,
            String balance,
            String br) {

        final float fontSize = 9f;
        final float yBase = gridY + 2f;

        text(cb, f, fontSize, X_DATE, yBase, date);
        if (!chqNo.isEmpty()) {
            text(cb, f, fontSize, X_CHQ, yBase, chqNo);
        }

        cb.beginText();
        cb.setFontAndSize(f, fontSize);
        int count = lines.size();
        for (int i = 0; i < count; i++) {
            float lineY = yBase + (count - 1 - i) * 9f;
            cb.setTextMatrix(X_PART, lineY);
            cb.showText(lines.get(i));
        }
        cb.endText();

        if (!debit.isEmpty()) right(cb, f, fontSize, R_DEBIT, yBase, debit);
        if (!credit.isEmpty()) right(cb, f, fontSize, R_CREDIT, yBase, credit);
        right(cb, f, fontSize, R_BAL, yBase, balance);
        text(cb, f, fontSize, X_INIT, yBase, br);
    }

    private List<String> splitIntoLines(BaseFont font, float fontSize, float maxWidth, String text) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank()) return lines;
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String test = line.length() == 0 ? word : line + " " + word;
            if (font.getWidthPoint(test, fontSize) <= maxWidth) {
                line.setLength(0);
                line.append(test);
            } else {
                if (line.length() > 0) lines.add(line.toString());
                line.setLength(0);
                line.append(word);
            }
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }

    private float drawFooterAndBranchAddress(
            Document doc,
            PdfWriter writer,
            Fonts fonts,
            float startY,
            String branchAddress,
            String branchPhone) {

        BaseFont font = fonts.timesRoman.getBaseFont();
        PdfContentByte cb = writer.getDirectContent();
        float y = startY;

        for (String para : FOOTER_PARAGRAPHS) {
            List<String> lines = splitIntoLines(font, FOOTER_FONT_SIZE, 517f, para);
            for (String line : lines) {
                if (y < FOOTER_BOTTOM_MARGIN) {
                    doc.newPage();
                    cb = writer.getDirectContent();
                    y = PAGE_TXN_START_Y - 12f;
                }
                text(cb, font, FOOTER_FONT_SIZE, FOOTER_LEFT_X, y, line);
                y -= FOOTER_LINE_GAP;
            }
            y -= 4f;
        }

        if (branchAddress != null && !branchAddress.isBlank()) {
            String addrClean = branchAddress.trim();
            String branchText = addrClean.toUpperCase(Locale.ENGLISH).startsWith("AXIS BANK")
                    ? "BRANCH ADDRESS - " + addrClean + " TEL:" + branchPhone + " FAX:4235559"
                    : "BRANCH ADDRESS - AXIS BANK LTD, " + addrClean + " TEL:" + branchPhone + " FAX:4235559";

            List<String> addrLines = splitIntoLines(font, FOOTER_FONT_SIZE, 517f, branchText);
            for (String line : addrLines) {
                if (y < FOOTER_BOTTOM_MARGIN) {
                    doc.newPage();
                    cb = writer.getDirectContent();
                    y = PAGE_TXN_START_Y - 12f;
                }
                text(cb, font, FOOTER_FONT_SIZE, FOOTER_LEFT_X, y, line);
                y -= FOOTER_LINE_GAP;
            }
        }

        return y;
    }

    private float drawLegendsAndSignoff(
            Document doc,
            PdfWriter writer,
            Fonts fonts,
            float startY,
            BaseFont helvetica,
            BaseFont bold,
            BaseFont body) {

        PdfContentByte cb = writer.getDirectContent();
        float y = startY;

        if (y - 30f < FOOTER_BOTTOM_MARGIN) {
            doc.newPage();
            cb = writer.getDirectContent();
            y = PAGE_TXN_START_Y;
        }

        cb.beginText();
        cb.setFontAndSize(bold, 9f);
        cb.setTextMatrix(LEGEND_LEFT_X, y);
        cb.showText("Legends :");
        cb.endText();
        y -= LEGEND_LINE_GAP;

        for (String line : LEGENDS) {
            if (y < FOOTER_BOTTOM_MARGIN) {
                doc.newPage();
                cb = writer.getDirectContent();
                y = PAGE_TXN_START_Y - 13.5f;
            }
            text(cb, body, 9f, LEGEND_LEFT_X, y, line);
            y -= LEGEND_LINE_GAP;
        }

        y -= LEGEND_LINE_GAP;
        if (y - 30f < FOOTER_BOTTOM_MARGIN) {
            doc.newPage();
            cb = writer.getDirectContent();
            y = PAGE_TXN_START_Y - 13.5f;
        }

        text(cb, body, 9f, LEGEND_LEFT_X, y, "This is a system generated output and requires no signature.");
        // Preserve Helvetica font registration on the summary/signoff page
        cb.beginText();
        cb.setFontAndSize(helvetica, 12f);
        cb.setTextMatrix(LEGEND_LEFT_X, y - 18f);
        cb.showText(" ");
        cb.endText();

        return y;
    }

    private float drawEndOfStatement(Document doc, PdfWriter writer, Fonts fonts, float startY) {
        PdfContentByte cb = writer.getDirectContent();
        float y = startY;
        if (y < FOOTER_BOTTOM_MARGIN) {
            doc.newPage();
            cb = writer.getDirectContent();
            y = PAGE_TXN_START_Y;
        }
        BaseFont bold = fonts.timesBold.getBaseFont();
        String endText = "++++ End of Statement ++++";
        float w = bold.getWidthPoint(endText, 10f);
        float x = (595f - w) / 2f;
        text(cb, bold, 10f, x, y, endText);
        return y - 14f;
    }
}
