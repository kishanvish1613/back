package com.user.pdfservice.template.axis;

import com.lowagie.text.Document;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfName;
import com.lowagie.text.pdf.PdfString;
import com.lowagie.text.pdf.PdfWriter;
import com.user.pdfservice.model.Statement;
import com.user.pdfservice.model.StatementUserDetails;
import com.user.pdfservice.template.BankPdfTemplate;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class AxisTemplate implements BankPdfTemplate {

    private static final String AXIS_PRODUCER =
            "iText\u00ae 5.5.13.3 \u00a92000-2022 iText Group NV (AGPL-version)";
    private static final float RIGHT_MARGIN_X = 557f;

    @Override
    public boolean handlesOwnEncryption() {
        // Genuine Axis Bank statements are unencrypted (Encrypted: no)
        return true;
    }

    @Override
    public String buildDownloadFilename(Statement stmt) {
        String digits = (stmt != null && stmt.details != null && stmt.details.accountNumber != null)
                ? stmt.details.accountNumber.replaceAll("\\D", "")
                : "";
        String last4 = digits.length() >= 4
                ? digits.substring(digits.length() - 4)
                : (digits.isEmpty() ? "0000" : String.format("%4s", digits).replace(' ', '0'));
        ZonedDateTime nowIst = ZonedDateTime.now(ZoneId.of("Asia/Kolkata"));
        String datePart = nowIst.format(DateTimeFormatter.ofPattern("ddMMyyyy", Locale.ENGLISH));
        return "AcctStatement_XXX" + last4 + "_" + datePart + ".pdf";
    }

    @Override
    public byte[] generate(Statement stmt) throws Exception {
        sanitize(stmt);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
        PdfWriter writer = PdfWriter.getInstance(doc, out);
        writer.setPdfVersion(PdfWriter.VERSION_1_4);

        Date now = new Date();
        String pdfDate = toPdfDateIST(now);
        writer.getInfo().put(PdfName.PRODUCER, new PdfString(AXIS_PRODUCER));
        writer.getInfo().put(PdfName.CREATIONDATE, new PdfString(pdfDate));
        writer.getInfo().put(PdfName.MODDATE, new PdfString(pdfDate));
        writer.getInfo().remove(PdfName.CREATOR);

        Fonts fonts = new Fonts();

        doc.open();
        addAxisLogoDirectly(doc, writer);
        addAxisHeaderExact(writer, fonts, stmt);

        AxisTransactionRenderer tx = new AxisTransactionRenderer(stmt);
        tx.render(doc, writer, fonts);
        doc.close();

        return AxisPdfNormalizer.normalize(out.toByteArray());
    }

    private void addAxisLogoDirectly(Document doc, PdfWriter writer) throws Exception {
        try (InputStream is = AxisTemplate.class.getResourceAsStream("/templates/axis2.png")) {
            if (is == null) {
                throw new IllegalStateException("Header image not found: /templates/axis2.png");
            }
            byte[] pngBytes = is.readAllBytes();
            Image header = Image.getInstance(pngBytes);
            header.setTransparency(new int[]{ 0, 0 });
            header.scalePercent(70f);
            header.setAbsolutePosition(201f, 796f);
            // Adding the image first assigns it 1 0 obj cleanly matching genuine iText object ordering
            writer.getDirectContent().addImage(header);
        }
    }

    public static String toPdfDateIST(Date date) {
        TimeZone ist = TimeZone.getTimeZone("GMT+05:30");
        Calendar cal = Calendar.getInstance(ist);
        cal.setTime(date);

        return String.format(
                "D:%04d%02d%02d%02d%02d%02d+05'30'",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                cal.get(Calendar.SECOND)
        );
    }

    private void addAxisHeaderExact(PdfWriter writer, Fonts fonts, Statement stmt) {
        PdfContentByte cb = writer.getDirectContent();

        BaseFont f1 = fonts.helvetica.getBaseFont();   // /F1
        BaseFont f2 = fonts.timesBold.getBaseFont();   // /F2
        BaseFont f3 = fonts.timesRoman.getBaseFont();  // /F3

        float leftX = 38f;

        cb.beginText();
        cb.setFontAndSize(f1, 12);
        cb.setTextMatrix(36, 788);
        cb.showText(" ");
        cb.endText();

        StatementUserDetails d = stmt.details != null ? stmt.details : new StatementUserDetails();
        String nameVal = !isBlank(d.name) ? d.name.trim() : (!isBlank(d.fullName) ? d.fullName.trim() : "CUSTOMER");
        String customerId = !isBlank(d.customerRelNo) ? d.customerRelNo.trim() : "";
        String ifsc = !isBlank(d.ifsc) ? d.ifsc.trim() : "";
        String micr = !isBlank(d.micr) ? d.micr.trim() : "";
        String rawNominee = d.nomineeName != null ? d.nomineeName.trim() : "";
        boolean nomineeYes = !rawNominee.isEmpty()
                && !"N".equalsIgnoreCase(rawNominee)
                && !"NO".equalsIgnoreCase(rawNominee)
                && !"NONE".equalsIgnoreCase(rawNominee)
                && !"-".equals(rawNominee);
        String nomineeRegFlag = nomineeYes ? "Y" : "N";
        String mobile = !isBlank(d.phoneNumber) ? d.phoneNumber.trim() : "";
        String email = !isBlank(d.email) ? d.email.trim().toUpperCase(Locale.ENGLISH) : "";
        String pan = !isBlank(d.pan) ? d.pan.trim().toUpperCase(Locale.ENGLISH) : "";
        String scheme = !isBlank(d.accountType) ? d.accountType.trim().toUpperCase(Locale.ENGLISH) : "EASY ACCESS SALARY ACCOUNT";
        String ckyc = !isBlank(d.ckycr) ? d.ckycr.trim() : (!isBlank(d.cykr) ? d.cykr.trim() : "");
        String currency = !isBlank(d.currency) ? d.currency.trim().toUpperCase(Locale.ENGLISH) : "INR";
        String accNo = !isBlank(d.accountNumber) ? d.accountNumber.trim() : "";

        // ---------------- LEFT COLUMN ----------------
        writeUnderlinedText(cb, f2, 9, leftX, 777f, nameVal);
        text(cb, f3, 9, leftX, 764f, "Joint Holder:- -");
        writeAddressBlock(cb, f3, 9, leftX, 751f, d.address, 290f, 5);

        text(cb, f3, 9, leftX, 673f, "Registered Mobile No: " + mobile);
        text(cb, f3, 9, leftX, 660f, "Registered Email ID: " + email);
        text(cb, f3, 9, leftX, 647f, "Scheme: " + scheme);
        text(cb, f3, 9, leftX, 634f, "Currency: " + currency);

        // ---------------- RIGHT COLUMN (Right-Aligned to 557f) ----------------
        rightText(cb, f3, 9, RIGHT_MARGIN_X, 725f, "Customer ID: " + customerId);
        rightText(cb, f3, 9, RIGHT_MARGIN_X, 712f, "IFSC Code: " + ifsc);
        rightText(cb, f3, 9, RIGHT_MARGIN_X, 699f, "MICR Code: " + micr);
        rightText(cb, f3, 9, RIGHT_MARGIN_X, 686f, "Nominee Registered: " + nomineeRegFlag);
        if (nomineeYes) {
            rightText(cb, f3, 9, RIGHT_MARGIN_X, 673f, "Nominee Name: " + rawNominee.toUpperCase(Locale.ENGLISH));
        }
        rightText(cb, f3, 9, RIGHT_MARGIN_X, 660f, "PAN: " + pan);
        rightText(cb, f3, 9, RIGHT_MARGIN_X, 647f, "CKYC No: " + ckyc);

        // ---------------- STATEMENT TITLE ----------------
        String startStr = stmt.meta != null ? formatDate(stmt.meta.statementPeriodStart) : "";
        String endStr = stmt.meta != null ? formatDate(stmt.meta.statementPeriodEnd) : "";
        String title = "Statement of Axis Account No: " + accNo +
                " for the period (From: " + startStr + "  To: " + endStr + ")";
        float titleW = f2.getWidthPoint(title, 10f);
        float titleX = Math.max(38f, (595f - titleW) / 2f);
        text(cb, f2, 10, titleX, 617f, title);
    }

    private void text(PdfContentByte cb, BaseFont font, float size, float x, float y, String value) {
        cb.beginText();
        cb.setFontAndSize(font, size);
        cb.setTextMatrix(x, y);
        cb.showText(value == null ? "" : value);
        cb.endText();
    }

    private void rightText(PdfContentByte cb, BaseFont font, float size, float rightX, float y, String value) {
        String v = value == null ? "" : value;
        float w = font.getWidthPoint(v, size);
        text(cb, font, size, rightX - w, y, v);
    }

    private void writeUnderlinedText(PdfContentByte cb, BaseFont font, float fontSize, float x, float y, String text) {
        String v = text == null ? "" : text;
        cb.beginText();
        cb.setFontAndSize(font, fontSize);
        cb.setTextMatrix(x, y);
        cb.showText(v);
        cb.endText();

        float textWidth = font.getWidthPoint(v, fontSize);
        cb.setLineWidth(0.6f);
        cb.moveTo(x, y - 3);
        cb.lineTo(x + textWidth, y - 3);
        cb.stroke();
    }

    private void writeAddressBlock(
            PdfContentByte cb,
            BaseFont font,
            float fontSize,
            float x,
            float startY,
            String address,
            float maxWidth,
            int maxLines) {
        if (address == null || address.trim().isEmpty()) {
            return;
        }
        List<String> wrapped = new ArrayList<>();
        for (String rawLine : address.split("\\r?\\n")) {
            String trimmed = rawLine.trim();
            if (trimmed.isEmpty()) continue;
            if (font.getWidthPoint(trimmed, fontSize) <= maxWidth) {
                wrapped.add(trimmed);
            } else {
                StringBuilder cur = new StringBuilder();
                for (String token : trimmed.split("(?<=,|\\s)")) {
                    String candidate = cur.toString() + token;
                    if (font.getWidthPoint(candidate.trim(), fontSize) <= maxWidth || cur.length() == 0) {
                        cur.append(token);
                    } else {
                        wrapped.add(cur.toString().trim());
                        cur.setLength(0);
                        cur.append(token);
                    }
                }
                if (cur.length() > 0) wrapped.add(cur.toString().trim());
            }
        }
        int limit = Math.min(maxLines, wrapped.size());
        float y = startY;
        float leading = 13f;
        cb.beginText();
        cb.setFontAndSize(font, fontSize);
        for (int i = 0; i < limit; i++) {
            cb.setTextMatrix(x, y);
            cb.showText(wrapped.get(i));
            y -= leading;
        }
        cb.endText();
    }

    private static String formatDate(String rawDate) {
        if (rawDate == null || rawDate.isBlank()) return "";
        String s = rawDate.trim();
        try {
            Instant instant = Instant.parse(s);
            return DateTimeFormatter.ofPattern("dd-MM-yyyy").withZone(ZoneOffset.UTC).format(instant);
        } catch (Exception ignored) {
        }
        if (s.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return LocalDate.parse(s).format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        }
        return s.replace('/', '-');
    }

    private void sanitize(Statement stmt) {
        if (stmt == null || stmt.details == null) return;
        StatementUserDetails d = stmt.details;
        d.name = upper(!isBlank(d.name) ? d.name : d.fullName);
        d.address = formatAddress(d.address, false);
        d.branch = upper(d.branch);
        d.state = upper(d.state);
        d.branchAddress = formatAddress(d.branchAddress, true);
    }

    private String formatAddress(String address, boolean oneline) {
        if (address == null) return "";
        String[] lines = address.replace("\r", "").split("\n");
        StringBuilder result = new StringBuilder();
        for (String line : lines) {
            String cleaned = upper(line.trim());
            if (!cleaned.isEmpty()) {
                if (result.length() > 0) {
                    result.append(oneline ? ", " : "\n");
                }
                result.append(cleaned);
            }
        }
        return result.toString();
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private String upper(String value) {
        if (value == null) return "";
        return value.isEmpty() ? value : value.toUpperCase(Locale.ENGLISH);
    }
}
