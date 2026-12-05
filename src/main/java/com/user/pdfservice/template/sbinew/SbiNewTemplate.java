package com.user.pdfservice.template.sbinew;

import com.lowagie.text.Document;
import com.lowagie.text.Image;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PRStream;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfDate;
import com.lowagie.text.pdf.PdfDictionary;
import com.lowagie.text.pdf.PdfName;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.PdfString;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfTransparencyGroup;
import com.lowagie.text.pdf.PdfWriter;
import com.user.pdfservice.model.Statement;
import com.user.pdfservice.model.Transaction;
import com.user.pdfservice.template.BankPdfTemplate;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class SbiNewTemplate implements BankPdfTemplate {

    @Override
    public boolean handlesOwnEncryption() {
        return true;
    }

    @Override
    public String buildDownloadFilename(Statement stmt) {
        java.time.ZonedDateTime nowIst = java.time.ZonedDateTime.now(ZoneId.of("Asia/Kolkata"));
        return "AccountStatement_" + nowIst.format(DateTimeFormatter.ofPattern("ddMMyyyy_HHmmss", Locale.ENGLISH)) + ".pdf";
    }

    private static final float LINE_GAP = 9.31f;
    private static final float TEXT_TOP_PADDING = 10.5f;

    private static final float X_DATE = 27.48f;
    private static final float X_POST_DATE = 82.48f;
    private static final float X_DETAILS = 138f;

    static final float X_REF_COL = 280f;
    static final float W_REF_COL = 50f;

    private static final float X_DEBIT_COL = 330f;
    private static final float W_DEBIT_COL = 80f;

    private static final float X_CREDIT_COL = 410f;
    static final float W_CREDIT_COL = 80f;

    private static final float X_BALANCE_COL = 490f;
    private static final float W_BALANCE_COL = 85f;

    private static final float PAGE_TXN_Y = 785f;

    private static final int MAX_NARRATION_LINES = 6;
    private static final int MAX_ADDRESS_LINE_LENGTH = 35;   // characters per line before wrapping

    private static final Pattern ASSIGNED_XOBJECT_PATTERN = Pattern.compile("(/Xf\\d+|/img\\d+)\\s+Do");

    private static List<String> wrapAddress(String address, int maxChars) {
        if (address == null) address = "";
        List<String> finalLines = new ArrayList<>();
        String[] rawLines = address.split("\n");
        for (String line : rawLines) {
            line = line.trim();
            if (line.isEmpty()) continue;
            if (line.length() <= maxChars) {
                finalLines.add(line);
            } else {
                String[] parts = line.split(",");
                StringBuilder current = new StringBuilder();
                for (String part : parts) {
                    String candidate = current.length() > 0 ? current + "," + part : part;
                    if (candidate.length() > maxChars && current.length() > 0) {
                        finalLines.add(current.toString().trim());
                        current.setLength(0);
                        current.append(part.trim());
                    } else {
                        if (current.length() > 0) current.append(",");
                        current.append(part.trim());
                    }
                }
                if (current.length() > 0) finalLines.add(current.toString().trim());
            }
        }
        return finalLines.stream().filter(l -> !l.isBlank()).collect(Collectors.toList());
    }

    private Statement stmt;
    private Document doc;
    private PdfWriter writer;
    private PdfContentByte cb;
    private BaseFont font;
    private final Map<String, PdfTemplate> sharedForms = new HashMap<>();
    private final Map<String, String> sharedFormNames = new HashMap<>();

    @Override
    public byte[] generate(Statement statement) {
        this.stmt = statement;
        this.sharedForms.clear();
        this.sharedFormNames.clear();
        final int[] pageNo = {1};

        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            this.doc = new Document(new Rectangle(595f, 842f), 0f, 0f, 0f, 0f);
            this.writer = PdfWriter.getInstance(doc, out);

            writer.setPdfVersion(PdfWriter.VERSION_1_5);
            writer.setDefaultColorspace(PdfName.CS, PdfName.DEVICERGB);

            String userPassword = (stmt.meta != null && stmt.meta.password != null && !stmt.meta.password.trim().isEmpty())
                    ? stmt.meta.password.trim()
                    : (stmt.details != null && stmt.details.accountNumber != null && !stmt.details.accountNumber.trim().isEmpty())
                            ? stmt.details.accountNumber.trim()
                            : (stmt.details != null && stmt.details.customerRelNo != null && !stmt.details.customerRelNo.trim().isEmpty())
                                    ? stmt.details.customerRelNo.trim()
                                    : "1234";

            byte[] pwdBytes = userPassword.getBytes(StandardCharsets.UTF_8);
            // Enforce strict 40-bit RC4 (Algorithm 1, Revision 2) with <owner, user> matching JasperReports / OpenPDF
            int permissions = PdfWriter.AllowPrinting | PdfWriter.AllowCopy | PdfWriter.AllowModifyAnnotations;
            writer.setEncryption(pwdBytes, pwdBytes, permissions, PdfWriter.STANDARD_ENCRYPTION_40);
            writer.addViewerPreference(PdfName.PRINTSCALING, PdfName.APPDEFAULT);

            doc.open();
            writer.setPageEmpty(false);
            applyTransparencyGroup();

            PdfDictionary info = writer.getInfo();
            info.put(PdfName.PRODUCER, new PdfString("OpenPDF 1.3.43"));
            info.put(PdfName.CREATOR, new PdfString("JasperReports Library version 7.0.7-072738a8"));
            Calendar now = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"));
            info.put(PdfName.CREATIONDATE, new PdfDate(now));
            info.remove(PdfName.MODDATE);

            this.font = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
            this.cb = writer.getDirectContent();
            registerHelveticaOnCurrentPage();

            Map<String, String> p1XObjMap = attachPage1FormXObjects();

            String template = remapXObjectNames(load("/sbinewstreams/sbinew_headerinfo.pdfops"), p1XObjMap);
            String displayName = !isBlank(stmt.details.name)
                    ? stmt.details.name.trim()
                    : (!isBlank(stmt.details.fullName) ? stmt.details.fullName.trim() : "");
            String ifscVal = stmt.details.ifsc != null ? stmt.details.ifsc.trim() : "";
            String branchCode = !isBlank(stmt.details.branchCode)
                    ? stmt.details.branchCode.trim()
                    : (ifscVal.length() > 6 ? ifscVal.substring(6).replaceFirst("^0+", "") : "");
            if (branchCode.isEmpty() && ifscVal.length() > 6) {
                branchCode = ifscVal.substring(6);
            }
            String branchEmail = !isBlank(stmt.details.branchEmail)
                    ? stmt.details.branchEmail.trim()
                    : (!branchCode.isEmpty()
                        ? "sbi." + (branchCode.length() < 5 ? "0".repeat(5 - branchCode.length()) + branchCode : branchCode) + "@sbi.co.in"
                        : "");
            String branchName = !isBlank(stmt.details.branch) ? stmt.details.branch.trim() : "";
            String branchSubtitle = !isBlank(stmt.details.branchLocation) ? stmt.details.branchLocation.trim() : branchName;
            String accountTypeVal = !isBlank(stmt.details.accountType) ? stmt.details.accountType.trim() : "Savings Account";
            float productWidth = safeStringWidth(font, accountTypeVal, 10f);
            String productFont = productWidth > 135f
                    ? String.format(Locale.ROOT, "%.2f", Math.max(6.5f, 10f * (135f / productWidth)))
                    : "10";
            String accountOpenDateVal = formatOpenDate(stmt.details.accountOpenDate);

            float name_right_edge = 485.18f + font.getWidthPoint("Ved Prakash Patel", 10f);
            float name_x = AlignXtoRight(displayName, font, name_right_edge, 10f);

            // ----- Branch address wrapped to max 35 chars per line (first 3 lines used) -----
            String branchAddressRaw = stmt.details.branchAddress != null
                    ? stmt.details.branchAddress.toUpperCase()
                    : "";
            List<String> baddrWrapped = wrapAddress(branchAddressRaw, MAX_ADDRESS_LINE_LENGTH);
            String baddr1 = baddrWrapped.size() > 0 ? baddrWrapped.get(0) : "";
            String baddr2 = baddrWrapped.size() > 1 ? baddrWrapped.get(1) : "";
            String baddr3 = baddrWrapped.size() > 2 ? baddrWrapped.get(2) : "";

            // ----- Customer address wrapped to max 35 chars per line -----
            String customerAddressRaw = stmt.details.address != null ? stmt.details.address : "";
            List<String> addrWrapped = wrapAddress(customerAddressRaw, MAX_ADDRESS_LINE_LENGTH);
            String addrfont = addrWrapped.size() == 3 ? "9" : "10";
            StringBuilder sb = new StringBuilder(
                    "1 0 0 1 67 680.65 Tm\n" +
                            "/F1 " + addrfont + " Tf\n" +
                            "0 0 0 rg\n" +
                            "(" + pdfEscapeLiteral(addrWrapped.size() > 0 ? addrWrapped.get(0) : "") + ")Tj\n" +
                            "0 g\n");
            float addr_y = 670.17f;
            for (int i = 1; i < addrWrapped.size(); i++) {
                sb.append(String.format(Locale.ROOT,
                        "1 0 0 1 67 %.2f Tm\n0 0 0 rg\n(%s)Tj\n0 g\n",
                        addr_y, pdfEscapeLiteral(addrWrapped.get(i))));
                addr_y -= 10.48f;
            }

            double closingBal = stmt.details.startingBalance;
            if (stmt.transactions != null && !stmt.transactions.isEmpty()) {
                Transaction first = stmt.transactions.get(0);
                double computedStarting = first.balance - (first.credit - first.debit);
                stmt.details.startingBalance = Math.round(computedStarting * 100.0) / 100.0;
                closingBal = Math.max(0.0, stmt.transactions.get(stmt.transactions.size() - 1).balance);
            }

            Map<String, Object> fields = Map.ofEntries(
                    Map.entry("NAME", displayName),
                    Map.entry("NAME_X", name_x),
                    Map.entry("ACCOUNT_NO", valOrDefault(stmt.details.accountNumber, "")),
                    Map.entry("IFSC", ifscVal),
                    Map.entry("MICR", valOrDefault(stmt.details.micr, "")),
                    Map.entry("CIF", valOrDefault(stmt.details.customerRelNo, "")),
                    Map.entry("BRANCH_NAME", branchName),
                    Map.entry("BRANCH_SUBTITLE", branchSubtitle),
                    Map.entry("BRANCH_PHONE", valOrDefault(stmt.details.branchPhoneNo, "")),
                    Map.entry("BRANCH_CODE", branchCode),
                    Map.entry("BRANCH_EMAIL", branchEmail),
                    Map.entry("OPENING_BAL", formatIndianAmount(closingBal) + "CR"),
                    Map.entry("UNCLEARED_AMOUNT", valOrDefault(stmt.details.unclearedAmount, "0.00")),
                    Map.entry("MOD_BAL", valOrDefault(stmt.details.modBal, "0.00")),
                    Map.entry("LIEN", valOrDefault(stmt.details.lien, "0.0")),
                    Map.entry("LIMIT", valOrDefault(stmt.details.limit, "0.00")),
                    Map.entry("MONTHLY_AVG_BAL", valOrDefault(stmt.details.monthlyAvgBalance, "0.00")),
                    Map.entry("INTEREST_RATE", valOrDefault(stmt.details.interestRate, "2.50 % p.a.")),
                    Map.entry("DRAWING_POWER", valOrDefault(stmt.details.drawingPower, "0.00")),
                    Map.entry("ACCOUNT_OPEN_DATE", accountOpenDateVal),
                    Map.entry("BADDRFONT", baddrWrapped.size() == 3 ? "8.5" : "10"),
                    Map.entry("EMAIL", !isBlank(stmt.details.email) ? stmt.details.email.trim() : "test@gmail.com"),
                    Map.entry("ADDRSTREAM", sb.toString()),
                    Map.entry("BADDRL1", baddr1),
                    Map.entry("BADDRL2", baddr2),
                    Map.entry("BADDRL3", baddr3),
                    Map.entry("END_DATE", formatIsoInstantDate(stmt.meta.statementPeriodEnd)),
                    Map.entry("START_DATE", formatIsoInstantDate(stmt.meta.statementPeriodStart)),
                    Map.entry("CKYCR", valOrDefault(stmt.details.ckycr, "Not Available")),
                    Map.entry("ACCOUNT_TYPE", accountTypeVal),
                    Map.entry("PRODUCT_FONT", productFont),
                    Map.entry("CURRENCY", valOrDefault(stmt.details.currency, "INR")),
                    Map.entry("ACCOUNT_STATUS", valOrDefault(stmt.details.accountStatus, "OPEN")),
                    Map.entry("NOMINEE_NAME", valOrDefault(stmt.details.nomineeName, "XXXXXXXXXXXX")),
                    Map.entry("GEN_DATE", formatCurrentDate())
            );

            String rendered = renderPdfOps(template, fields);
            appendRaw(rendered + "\n");

            drawTableHeader(true, p1XObjMap);

            float y = 315f;
            for (Transaction tx : stmt.transactions) {
                String dr = tx.debit == 0 ? "-" : formatIndianAmount(tx.debit);
                String cr = tx.credit == 0 ? "-" : formatIndianAmount(tx.credit);
                double safeBalance = Math.max(0.0, tx.balance);
                y = drawTransactionRow(
                        y,
                        formatIsoInstantDate2(tx.date),
                        buildNarrationLines(tx.description),
                        tx.reference,
                        dr,
                        cr,
                        formatIndianAmount(safeBalance),
                        pageNo
                );
            }
            y = drawTableFooterAt(y);
            y -= 47f;
            drawStatementSummaryAt(y, pageNo);
            drawPageNo(pageNo);

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("PDF generation failed", e);
        }
    }

    private void applyTransparencyGroup() {
        PdfTransparencyGroup transparencyGroup = new PdfTransparencyGroup();
        transparencyGroup.put(PdfName.TYPE, PdfName.GROUP);
        transparencyGroup.put(PdfName.CS, PdfName.DEVICERGB);
        writer.setGroup(transparencyGroup);
    }

    private void registerHelveticaOnCurrentPage() {
        int savedLen = cb.getInternalBuffer().size();
        cb.setFontAndSize(font, 10f);
        cb.getInternalBuffer().setSize(savedLen);
    }

    private void appendRaw(String rawOps) {
        cb.getInternalBuffer().append(rawOps.getBytes(StandardCharsets.US_ASCII));
    }

    private void startNewPage() {
        doc.newPage();
        writer.setPageEmpty(false);
        applyTransparencyGroup();
        this.cb = writer.getDirectContent();
        registerHelveticaOnCurrentPage();
    }

    private String attachTemplateViaPublicApi(PdfContentByte target, PdfTemplate tpl) {
        int savedLen = target.getInternalBuffer().size();
        target.addTemplate(tpl, 0f, 0f);
        byte[] full = target.getInternalBuffer().toByteArray();
        String addedSlice = new String(full, savedLen, full.length - savedLen, StandardCharsets.US_ASCII);
        target.getInternalBuffer().setSize(savedLen);
        Matcher m = ASSIGNED_XOBJECT_PATTERN.matcher(addedSlice);
        if (!m.find()) {
            throw new IllegalStateException("Could not determine iText template name from: " + addedSlice);
        }
        return m.group(1);
    }

    private String attachImageViaPublicApi(PdfContentByte target, Image img) throws Exception {
        int savedLen = target.getInternalBuffer().size();
        target.addImage(img, 1f, 0f, 0f, 1f, 0f, 0f);
        byte[] full = target.getInternalBuffer().toByteArray();
        String addedSlice = new String(full, savedLen, full.length - savedLen, StandardCharsets.US_ASCII);
        target.getInternalBuffer().setSize(savedLen);
        Matcher m = ASSIGNED_XOBJECT_PATTERN.matcher(addedSlice);
        if (!m.find()) {
            throw new IllegalStateException("Could not determine iText image name from: " + addedSlice);
        }
        return m.group(1);
    }

    private static String remapXObjectNames(String rawOps, Map<String, String> mapping) {
        if (mapping.isEmpty()) return rawOps;
        Matcher m = Pattern.compile("/(Xf\\d+|img\\d+)\\b").matcher(rawOps);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String key = m.group(1);
            String replacement = mapping.getOrDefault(key, "/" + key);
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private void drawPageNo(int[] pageNo) {
        String stream = """
                1 0 0 1 0 0 cm
                BT
                1 0 0 1 313 78.72 Tm
                /F1 10 Tf
                0 0 0 rg
                (%d)Tj
                0 g
                ET
                1 0 0 1 0 0 cm
                [] 0 d
                2 J
                1 0 0 1 0 0 cm
                BT
                1 0 0 1 269 78.72 Tm
                /F1 10 Tf
                0 0 0 rg
                (Page no.)Tj
                0 g
                ET
                1 0 0 1 0 0 cm
                [] 0 d
                2 J
                """;
        appendRaw(String.format(Locale.ROOT, stream, pageNo[0]++) + "\n");
    }

    private float drawTransactionRow(float rowTopY, String date, List<String> narrationLines,
                                     String ref, String debit, String credit, String balance,
                                     int[] pageNo) throws Exception {
        int lineCount = Math.min(narrationLines.size(), 6);
        float rowHeight = rowHeightForLines(lineCount);
        float rowBottomY = rowTopY - rowHeight;

        if (rowBottomY < 124f) {
            drawTableFooterAt(rowTopY);
            drawPageNo(pageNo);
            startNewPage();
            appendRaw("""
                    q
                    BT
                    36 806 Td
                    ET
                    Q
                    2 J
                    BT
                    1 0 0 1 0 842 Tm
                    /F1 10 Tf
                    ()Tj
                    ET
                    """);
            drawTableHeader(false, Map.of());
            rowTopY = PAGE_TXN_Y;
            rowBottomY = rowTopY - rowHeight;
        }

        drawCell(20f, rowTopY, 55f, rowHeight, true);
        drawText(X_DATE, rowTopY - 18f, date);
        drawCell(75f, rowTopY, 55f, rowHeight, true);
        drawText(X_POST_DATE, rowTopY - 18f, date);
        drawCell(130f, rowTopY, 150f, rowHeight, true);

        float firstLineY;
        if (lineCount <= 2) {
            float textBlockHeight = (lineCount - 1) * LINE_GAP;
            float centerY = rowTopY - (rowHeight / 2f);
            firstLineY = centerY + (textBlockHeight / 2f) - 3.6f;
        } else {
            firstLineY = rowTopY - TEXT_TOP_PADDING;
        }
        for (int i = 0; i < lineCount; i++) {
            drawText(X_DETAILS, firstLineY - (i * LINE_GAP), narrationLines.get(i));
        }

        drawCell(X_REF_COL, rowTopY, W_REF_COL, rowHeight, true);
        String refText = (ref != null && !ref.isBlank()) ? ref.trim() : "-";
        float refFontSize = 8f;
        float refWidth = safeStringWidth(font, refText, refFontSize);
        if (refWidth > W_REF_COL - 4f) {
            refFontSize = Math.max(5.5f, 8f * ((W_REF_COL - 4f) / refWidth));
        }
        float refX = centerAlignedX(refText, X_REF_COL, W_REF_COL, refFontSize);
        drawText(refX, rowTopY - 17f, refText, refFontSize);

        drawCell(X_DEBIT_COL, rowTopY, W_DEBIT_COL, rowHeight, true);
        String debitText = (debit == null || debit.isBlank()) ? "-" : debit;
        drawText(centerAlignedX(debitText, X_DEBIT_COL, W_DEBIT_COL, 8f), rowTopY - 17f, debitText);

        drawCell(X_CREDIT_COL, rowTopY, W_CREDIT_COL, rowHeight, true);
        String creditText = (credit == null || credit.isBlank()) ? "-" : credit;
        drawText(centerAlignedX(creditText, X_CREDIT_COL, W_CREDIT_COL, 8f), rowTopY - 17f, creditText);

        drawCell(X_BALANCE_COL, rowTopY, W_BALANCE_COL, rowHeight, true);
        drawText(centerAlignedX(balance, X_BALANCE_COL, W_BALANCE_COL, 8f), rowTopY - 17f, balance);

        return rowBottomY;
    }

    private float drawStatementSummaryAt(float topY, int[] pageNo) throws Exception {
        float summaryHeight = 136.43f;
        if (topY - summaryHeight < 124f) {
            drawPageNo(pageNo);
            startNewPage();
            topY = 822f;
        }

        String assignedImgName;
        PdfReader srcReader = new PdfReader(new File("sbinew.pdf").getAbsolutePath());
        try {
            PdfDictionary pageDict = srcReader.getPageN(3);
            PdfDictionary xobjs = pageDict.getAsDict(PdfName.RESOURCES).getAsDict(PdfName.XOBJECT);
            PRStream imgStream = (PRStream) PdfReader.getPdfObject(xobjs.get(new PdfName("img32")));
            byte[] rawFlate = PdfReader.getStreamBytesRaw(imgStream);
            int imgW = imgStream.getAsNumber(PdfName.WIDTH).intValue();
            int imgH = imgStream.getAsNumber(PdfName.HEIGHT).intValue();
            Image rawImg = Image.getInstance(imgW, imgH, 3, 8, rawFlate);
            rawImg.setDeflated(true);
            assignedImgName = attachImageViaPublicApi(cb, rawImg);
        } finally {
            srcReader.close();
        }

        final float BASE_Y = 348f;
        final float BLOCK_HEIGHT = 87f;
        float deltaY = topY - BASE_Y;
        float bottomY = topY - BLOCK_HEIGHT;

        float BF_X_COL = 20f, BF_W_COL = 99.5f;
        float DR_X_COL = 119.5f, DR_W_COL = 58f;
        float CR_X_COL = 177.5f, CR_W_COL = 52f;
        float TD_X_COL = 229.5f, TD_W_COL = 101f;
        float TC_X_COL = 330.5f, TC_W_COL = 100f;
        float CB_X_COL = 430.5f, CB_W_COL = 144.5f;

        int drCount = 0, crCount = 0;
        double totalDebits = 0.0, totalCredits = 0.0;
        for (Transaction tx : stmt.transactions) {
            if (tx.debit > 0) { drCount++; totalDebits += tx.debit; }
            if (tx.credit > 0) { crCount++; totalCredits += tx.credit; }
        }

        String bfText = formatIndianAmount(stmt.details.startingBalance) + "CR";
        String drText = String.valueOf(drCount);
        String crText = String.valueOf(crCount);
        String tdText = formatIndianAmount(totalDebits);
        String tcText = formatIndianAmount(totalCredits);
        Transaction lastTx = stmt.transactions.get(stmt.transactions.size() - 1);
        String closingText = formatIndianAmount(Math.max(0.0, lastTx.balance)) + "CR";

        Map<String, Object> sumFields = Map.ofEntries(
                Map.entry("BROUGHT_FORWARD", bfText),
                Map.entry("BF_X", centerAlignedX(bfText, BF_X_COL, BF_W_COL, 10f)),
                Map.entry("DR_COUNT", drText),
                Map.entry("DR_X", centerAlignedX(drText, DR_X_COL, DR_W_COL, 10f)),
                Map.entry("CR_COUNT", crText),
                Map.entry("CR_X", centerAlignedX(crText, CR_X_COL, CR_W_COL, 10f)),
                Map.entry("TOTAL_DEBITS", tdText),
                Map.entry("TD_X", centerAlignedX(tdText, TD_X_COL, TD_W_COL, 10f)),
                Map.entry("TOTAL_CREDITS", tcText),
                Map.entry("TC_X", centerAlignedX(tcText, TC_X_COL, TC_W_COL, 10f)),
                Map.entry("CLOSING_BAL", closingText),
                Map.entry("CB_X", centerAlignedX(closingText, CB_X_COL, CB_W_COL, 10f)),
                Map.entry("SUMMARY_RANGE",
                        formatIsoInstantDate(stmt.meta.statementPeriodStart) +
                                " To " + formatIsoInstantDate(stmt.meta.statementPeriodEnd))
        );

        String summaryTemplate = remapXObjectNames(load("/sbinewstreams/summary.pdfops"), Map.of("img32", assignedImgName));
        String rendered = renderPdfOps(summaryTemplate, sumFields);
        appendRaw(String.format(Locale.ROOT,
                "q\n1 0 0 1 0 %.2f cm\n%s\nQ\n", deltaY, rendered));
        return bottomY;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static String valOrDefault(String s, String def) {
        return isBlank(s) ? def : s.trim();
    }

    private static String formatOpenDate(String raw) {
        if (isBlank(raw)) return "09/05/2022";
        String s = raw.trim();
        if (s.matches("\\d{2}/\\d{2}/\\d{4}")) return s;
        if (s.matches("\\d{2}-\\d{2}-\\d{4}")) return s.replace('-', '/');
        if (s.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
            try {
                LocalDate d = LocalDate.parse(s.substring(0, 10));
                return d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT));
            } catch (Exception ignored) {
            }
        }
        return s;
    }

    private static String formatCurrentDate() {
        return DateTimeFormatter.ofPattern("dd-MM-yyyy")
                .withZone(ZoneId.of("Asia/Kolkata"))
                .format(Instant.now());
    }

    private float drawTableFooterAt(float rowTopY) throws IOException {
        float baseY = 124f;
        float deltaY = rowTopY - baseY;
        float footerHeight = 30.25f;
        float footerBottomY = rowTopY - footerHeight;
        appendRaw(String.format(Locale.ROOT,
                "q\n1 0 0 1 0 %.2f cm\n%s\nQ\n",
                deltaY, load("/sbinewstreams/tablefooter.pdfops")));
        return footerBottomY;
    }

    private List<String> buildNarrationLines(String narration) {
        if (narration == null || narration.isBlank()) return List.of();
        List<String> lines = new ArrayList<>();
        String[] hardLines = narration.strip().split("\\r?\\n");
        for (String hardLine : hardLines) {
            hardLine = hardLine.trim().replaceAll("[ \\t]+", " ");
            List<String> wrapped;
            try {
                wrapped = wrapTextToWidth(hardLine, font, 8f, 118f);
            } catch (Exception e) {
                wrapped = List.of(hardLine);
            }
            for (String line : wrapped) {
                if (lines.size() >= MAX_NARRATION_LINES) break;
                lines.add(line);
            }
        }
        while (lines.size() > MAX_NARRATION_LINES) lines.remove(lines.size() - 1);
        return lines;
    }

    private static List<String> wrapTextToWidth(String text, BaseFont font, float fontSize, float maxWidth) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank()) return result;

        List<String> tokens = new ArrayList<>();
        StringBuilder currentToken = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            currentToken.append(c);
            if (c == ' ' || c == '/' || c == '-' || c == '@' || c == ':' || c == '*' || c == '.' || c == ',' || c == '_') {
                tokens.add(currentToken.toString());
                currentToken.setLength(0);
            }
        }
        if (currentToken.length() > 0) {
            tokens.add(currentToken.toString());
        }

        StringBuilder currentLine = new StringBuilder();
        for (String tok : tokens) {
            String candidate = currentLine.length() == 0 ? tok : currentLine.toString() + tok;
            float candidateWidth = safeStringWidth(font, candidate.trim(), fontSize);

            if (candidateWidth <= maxWidth) {
                currentLine.append(tok);
            } else {
                if (currentLine.length() > 0) {
                    result.add(currentLine.toString().trim());
                    currentLine.setLength(0);
                }

                float tokWidth = safeStringWidth(font, tok.trim(), fontSize);
                if (tokWidth <= maxWidth) {
                    currentLine.append(tok);
                } else {
                    for (int ci = 0; ci < tok.length(); ci++) {
                        char ch = tok.charAt(ci);
                        String testChunk = currentLine.toString() + ch;
                        float chunkWidth = safeStringWidth(font, testChunk.trim(), fontSize);
                        if (chunkWidth > maxWidth && currentLine.length() > 0) {
                            result.add(currentLine.toString().trim());
                            currentLine.setLength(0);
                        }
                        currentLine.append(ch);
                    }
                }
            }
        }
        if (currentLine.length() > 0 && !currentLine.toString().trim().isEmpty()) {
            result.add(currentLine.toString().trim());
        }
        return result;
    }

    private void drawCell(float x, float topY, float width, float height, boolean drawBottom) {
        float bottomY = topY - height;
        appendRaw(String.format(Locale.ROOT,
                "1 1 1 rg\n%.2f %.2f %.2f -%.2f re\nf\n", x, topY, width, height));
        appendRaw(String.format(Locale.ROOT,
                """
                0.5 w 0 J 0.72157 0.72157 0.72157 RG [] 0 d
                %.2f %.2f m %.2f %.2f l S
                %.2f %.2f m %.2f %.2f l S
                %s
                %.2f %.2f m %.2f %.2f l S
                """,
                x - 0.25f, topY, x + width + 0.25f, topY,
                x, topY + 0.25f, x, bottomY - 0.25f,
                drawBottom ? String.format(Locale.ROOT,
                        "%.2f %.2f m %.2f %.2f l S\n",
                        x - 0.25f, bottomY, x + width + 0.25f, bottomY) : "",
                x + width, topY + 0.25f, x + width, bottomY - 0.25f));
    }

    private void drawText(float x, float y, String text) {
        drawText(x, y, text, 8f);
    }

    private void drawText(float x, float y, String text, float fontSize) {
        appendRaw(String.format(Locale.ROOT,
                "BT\n1 0 0 1 %.2f %.2f Tm\n/F1 %.2f Tf\n0 0 0 rg\n(%s)Tj\nET\n",
                x, y, fontSize, pdfEscapeLiteral(text)));
    }

    private void drawTableHeader(boolean firstPage, Map<String, String> page1Mapping) throws IOException {
        if (firstPage) {
            String template = remapXObjectNames(load("/sbinewstreams/tableheader1.pdfops"), page1Mapping);
            appendRaw(template + "\n");
        } else {
            ensureSharedFormsCreated();
            Map<String, String> pNMap = new LinkedHashMap<>();
            pNMap.put("Xf24", createWrapperFormOnPage(43f, 8f, "/sbinewstreams/xf24.pdfops", "Xf14"));
            pNMap.put("Xf23", createWrapperFormOnPage(49f, 8f, "/sbinewstreams/xf23.pdfops", "Xf12"));
            pNMap.put("Xf18", attachTemplateViaPublicApi(cb, sharedForms.get("Xf18")));
            pNMap.put("Xf27", createWrapperFormOnPage(35f, 8f, "/sbinewstreams/xf27.pdfops", "Xf21"));
            pNMap.put("Xf26", createWrapperFormOnPage(32f, 8f, "/sbinewstreams/xf26.pdfops", "Xf19"));
            pNMap.put("Xf25", createWrapperFormOnPage(31f, 8f, "/sbinewstreams/xf25.pdfops", "Xf16"));

            String template = remapXObjectNames(load("/sbinewstreams/tableheader2.pdfops"), pNMap);
            appendRaw(template + "\n");
        }
    }

    private static float AlignXtoRight(String text, BaseFont font, float rightEdge, float fontSize) {
        float textWidth = safeStringWidth(font, text, fontSize);
        return rightEdge - textWidth;
    }

    private float centerAlignedX(String text, float colX, float colWidth, float fontSize) {
        float textWidth = safeStringWidth(font, text, fontSize);
        return colX + (colWidth - textWidth) / 2f;
    }

    private static String formatIndianAmount(double value) {
        boolean negative = value < 0;
        value = Math.abs(value);
        String s = String.format(Locale.ROOT, "%.2f", value);
        int dot = s.indexOf('.');
        String intPart = dot >= 0 ? s.substring(0, dot) : s;
        String fracPart = dot >= 0 ? s.substring(dot) : ".00";
        String grouped = groupIndian(intPart);
        return (negative ? "-" : "") + grouped + fracPart;
    }

    private static String groupIndian(String digits) {
        int len = digits.length();
        if (len <= 3) return digits;
        String last3 = digits.substring(len - 3);
        String rest = digits.substring(0, len - 3);
        StringBuilder sb = new StringBuilder();
        int i = rest.length();
        while (i > 0) {
            int start = Math.max(0, i - 2);
            if (sb.length() > 0) sb.insert(0, ',');
            sb.insert(0, rest.substring(start, i));
            i = start;
        }
        sb.append(',').append(last3);
        return sb.toString();
    }

    private static String formatIsoInstantDate(String isoInstant) {
        if (isBlank(isoInstant)) return "";
        String s = isoInstant.trim();
        try {
            return DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ROOT).withZone(ZoneOffset.UTC).format(Instant.parse(s));
        } catch (Exception ignored) {
        }
        if (s.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return LocalDate.parse(s).format(DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ROOT));
        }
        return s.replace('/', '-');
    }

    private static String formatIsoInstantDate2(String isoInstant) {
        if (isBlank(isoInstant)) return "";
        String s = isoInstant.trim();
        try {
            return DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT).withZone(ZoneOffset.UTC).format(Instant.parse(s));
        } catch (Exception ignored) {
        }
        if (s.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return LocalDate.parse(s).format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT));
        }
        return s.replace('-', '/');
    }

    private static String renderPdfOps(String template, Map<String, ?> values) {
        String result = template;
        for (var e : values.entrySet()) {
            String key = "{{" + e.getKey() + "}}";
            Object v = e.getValue();
            if (!result.contains(key)) throw new IllegalArgumentException("Placeholder not found: " + key);
            String replacement;
            if (v instanceof Number n) {
                replacement = String.format(Locale.ROOT, "%.2f", n.doubleValue());
            } else if ("ADDRSTREAM".equals(e.getKey())) {
                replacement = v.toString();
            } else {
                replacement = pdfEscapeLiteral(v.toString());
            }
            result = result.replace(key, replacement);
        }
        if (result.contains("{{")) throw new IllegalStateException("Unresolved placeholders in PDF ops");
        return result;
    }

    private static String pdfEscapeLiteral(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '(' -> sb.append("\\(");
                case ')' -> sb.append("\\)");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String load(String path) throws IOException {
        try (var is = SbiNewTemplate.class.getResourceAsStream(path)) {
            if (is == null) throw new IOException("Resource not found: " + path);
            return new String(is.readAllBytes(), StandardCharsets.US_ASCII);
        }
    }

    private PdfTemplate createLeafTemplate(float w, float h, String resourcePath) throws IOException {
        PdfTemplate tpl = cb.createTemplate(w, h);
        tpl.setMatrix(1f, 0f, 0f, 1f, 0f, 0f);
        tpl.getInternalBuffer().append(load(resourcePath).getBytes(StandardCharsets.US_ASCII));
        return tpl;
    }

    private String createLeafFormOnPage(float w, float h, String resourcePath) throws IOException {
        return attachTemplateViaPublicApi(cb, createLeafTemplate(w, h, resourcePath));
    }

    private String createWrapperFormOnPage(float w, float h, String resourcePath, String childLogicalName) throws IOException {
        PdfTemplate wrapper = cb.createTemplate(w, h);
        wrapper.setMatrix(1f, 0f, 0f, 1f, 0f, 0f);
        String assignedChildName = attachTemplateViaPublicApi(wrapper, sharedForms.get(childLogicalName));
        String remapped = remapXObjectNames(load(resourcePath), Map.of(childLogicalName, assignedChildName));
        wrapper.getInternalBuffer().append(remapped.getBytes(StandardCharsets.US_ASCII));
        return attachTemplateViaPublicApi(cb, wrapper);
    }

    private void ensureSharedFormsCreated() throws IOException {
        if (sharedForms.isEmpty()) {
            sharedForms.put("Xf12", createLeafTemplate(49f, 8f, "/sbinewstreams/xf12.pdfops"));
            sharedForms.put("Xf14", createLeafTemplate(43f, 8f, "/sbinewstreams/xf14.pdfops"));
            sharedForms.put("Xf16", createLeafTemplate(31f, 8f, "/sbinewstreams/xf16.pdfops"));
            sharedForms.put("Xf18", createLeafTemplate(34f, 37f, "/sbinewstreams/xf18.pdfops"));
            sharedForms.put("Xf19", createLeafTemplate(32f, 8f, "/sbinewstreams/xf19.pdfops"));
            sharedForms.put("Xf21", createLeafTemplate(35f, 8f, "/sbinewstreams/xf21.pdfops"));
        }
    }

    private Map<String, String> attachPage1FormXObjects() throws IOException {
        ensureSharedFormsCreated();
        Map<String, String> mapping = new LinkedHashMap<>();

        mapping.put("Xf3", createLeafFormOnPage(16f, 19f, "/sbinewstreams/xf3.pdfops"));
        mapping.put("Xf13", createWrapperFormOnPage(49f, 8f, "/sbinewstreams/xf13.pdfops", "Xf12"));
        mapping.put("Xf4", createLeafFormOnPage(16f, 16f, "/sbinewstreams/xf4.pdfops"));
        mapping.put("Xf1", createLeafFormOnPage(20f, 20f, "/sbinewstreams/xf1.pdfops"));
        mapping.put("Xf11", createLeafFormOnPage(93f, 32f, "/sbinewstreams/xf11.pdfops"));
        mapping.put("Xf22", createWrapperFormOnPage(35f, 8f, "/sbinewstreams/xf22.pdfops", "Xf21"));
        mapping.put("Xf2", createLeafFormOnPage(20f, 20f, "/sbinewstreams/xf2.pdfops"));
        mapping.put("Xf10", createLeafFormOnPage(20f, 20f, "/sbinewstreams/xf10.pdfops"));
        mapping.put("Xf20", createWrapperFormOnPage(32f, 8f, "/sbinewstreams/xf20.pdfops", "Xf19"));
        mapping.put("Xf9", createLeafFormOnPage(13f, 15f, "/sbinewstreams/xf9.pdfops"));
        mapping.put("Xf7", createLeafFormOnPage(18f, 13f, "/sbinewstreams/xf7.pdfops"));
        mapping.put("Xf8", createLeafFormOnPage(117f, 23f, "/sbinewstreams/xf8.pdfops"));
        mapping.put("Xf5", createLeafFormOnPage(16f, 16f, "/sbinewstreams/xf5.pdfops"));
        mapping.put("Xf6", createLeafFormOnPage(14f, 14f, "/sbinewstreams/xf6.pdfops"));
        mapping.put("Xf18", attachTemplateViaPublicApi(cb, sharedForms.get("Xf18")));
        mapping.put("Xf17", createWrapperFormOnPage(31f, 8f, "/sbinewstreams/xf17.pdfops", "Xf16"));
        mapping.put("Xf15", createWrapperFormOnPage(43f, 8f, "/sbinewstreams/xf15.pdfops", "Xf14"));

        return mapping;
    }

    private static float rowHeightForLines(int lines) {
        return switch (lines) {
            case 1, 2 -> 30f;
            case 3 -> 31f;
            case 4 -> 41f;
            case 5 -> 50f;
            default -> 59f;
        };
    }

    private static float safeStringWidth(BaseFont font, String text, float fontSize) {
        if (text == null || text.isEmpty()) return 0f;
        try {
            return font.getWidthPoint(text, fontSize);
        } catch (Exception e) {
            return text.length() * fontSize * 0.55f;
        }
    }
}
