package com.user.pdfservice.ocr.banks;

import com.user.pdfservice.ocr.BankOcrParser;
import com.user.pdfservice.ocr.OcrResult;
import com.user.pdfservice.ocr.extractors.BranchAddressExtractor;
import com.user.pdfservice.ocr.extractors.NameExtractor;
import com.user.pdfservice.ocr.utils.OcrParseHelpers;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Isolated OCR parser for State Bank of India (Classic / SBI).
 */
public class SbiClassicOcrParser implements BankOcrParser {

    @Override
    public String bankCode() {
        return "SBI";
    }

    @Override
    public void parse(OcrResult r, String text) {
        r.bankName = "SBI";
        String[] lines = text.split("\\r?\\n");

        r.name = NameExtractor.extract(text, "SBI");

        Matcher mStmtPeriod = Pattern.compile(
                "(?i)Account\\s+Statement\\s+from\\s+(\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4})\\s+to\\s+(\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4})"
        ).matcher(text);
        if (mStmtPeriod.find()) {
            r.statementPeriodStart = OcrParseHelpers.normalizeDateString(mStmtPeriod.group(1));
            r.statementPeriodEnd = OcrParseHelpers.normalizeDateString(mStmtPeriod.group(2));
        } else {
            for (String line : lines) {
                Matcher m = Pattern.compile("Statement\\s+From\\s*:\\s*(\\d{2}-\\d{2}-\\d{4})\\s+to\\s+(\\d{2}-\\d{2}-\\d{4})", Pattern.CASE_INSENSITIVE).matcher(line);
                if (m.find()) {
                    r.statementPeriodStart = m.group(1);
                    r.statementPeriodEnd = m.group(2);
                    break;
                }
            }
        }

        Matcher mBalAsOn = Pattern.compile("(?i)Balance\\s+as\\s+on[^:\n]*?[:\\-]?\\s*([0-9,]+\\.\\d{2})").matcher(text);
        if (mBalAsOn.find()) {
            r.openingBalance = mBalAsOn.group(1).replace(",", "").trim();
        }
        Matcher mSummary = Pattern.compile("(?i)Brought\\s+Forward[^\\n]*?\\n\\s*([\\d,]+\\.\\d{2})(?:CR)?\\s+\\d+\\s+\\d+\\s+[\\d,.]+\\s+[\\d,.]+\\s+([\\d,]+\\.\\d{2})(?:CR)?").matcher(text);
        if (mSummary.find()) {
            if (OcrParseHelpers.isEmpty(r.openingBalance)) r.openingBalance = mSummary.group(1).replace(",", "").trim();
            r.closingBalance = mSummary.group(2).replace(",", "").trim();
        } else {
            Matcher mClear = Pattern.compile("(?i)Clear\\s+Balance\\s*[:\\-]?\\s*([\\d,]+\\.\\d{1,2})(?:CR|DR)?").matcher(text);
            if (mClear.find()) {
                if (OcrParseHelpers.isEmpty(r.closingBalance)) r.closingBalance = mClear.group(1).replace(",", "").trim();
                if (OcrParseHelpers.isEmpty(r.openingBalance)) r.openingBalance = r.closingBalance;
            }
        }

        for (String line : lines) {
            Matcher m = Pattern.compile("Account\\s+open\\s+Date\\s*[:\\-]?\\s*(\\d{2}[/-]\\d{2}[/-]\\d{4})", Pattern.CASE_INSENSITIVE).matcher(line);
            if (m.find()) {
                r.accountOpenDate = m.group(1).replace('-', '/');
                break;
            }
        }

        // CKYCR
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].toLowerCase().contains("ckycr")) {
                String currentLine = lines[i];
                String nextLine = (i + 1 < lines.length) ? lines[i + 1] : "";
                if (currentLine.toLowerCase().contains("not available") || nextLine.toLowerCase().contains("not available")) {
                    r.ckycr = "Not Available";
                    break;
                }
                Matcher m = Pattern.compile("\\b\\d{14}\\b").matcher(currentLine);
                if (m.find()) { r.ckycr = m.group(); break; }
                if (!nextLine.isEmpty()) {
                    m = Pattern.compile("\\b\\d{14}\\b").matcher(nextLine);
                    if (m.find()) { r.ckycr = m.group(); break; }
                }
                m = Pattern.compile("\\d+").matcher(currentLine);
                if (m.find()) r.ckycr = m.group();
                break;
            }
        }

        // Nominee
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].toLowerCase().contains("nominee")) {
                String afterColon = lines[i].replaceFirst("^.*:\\s*", "").trim();
                if (!afterColon.isEmpty() && !afterColon.matches("\\d+")
                        && !afterColon.equalsIgnoreCase("Name")
                        && !afterColon.toLowerCase().contains("nominee")) {
                    r.nomineeName = afterColon;
                } else {
                    for (int j = i + 1; j < lines.length; j++) {
                        String next = lines[j].trim();
                        if (next.isEmpty() || next.matches("\\d+") || next.equalsIgnoreCase("Savings Account")
                                || next.equalsIgnoreCase("INR") || next.equalsIgnoreCase("OPEN")
                                || next.toLowerCase().contains("nominee")) continue;
                        r.nomineeName = next;
                        break;
                    }
                }
                break;
            }
        }

        // Branch Name, Code, Email, MICR
        for (int i = 0; i < lines.length; i++) {
            if (OcrParseHelpers.isEmpty(r.branch)) {
                if (OcrParseHelpers.containsLabel(lines[i], "branch name")) {
                    String val = OcrParseHelpers.valueAfterLabel(lines[i], "branch name");
                    if (OcrParseHelpers.isEmpty(val)) val = OcrParseHelpers.nextNonEmptyNonLabel(lines, i);
                    if (!OcrParseHelpers.isEmpty(val)) r.branch = val.replaceAll("^[:\\s]+", "").trim();
                } else if (lines[i].toLowerCase().matches("^\\s*branch\\s*[:\\-].*")) {
                    String val = OcrParseHelpers.valueAfterLabel(lines[i], "branch");
                    if (!OcrParseHelpers.isEmpty(val)) r.branch = val.replaceAll("^[:\\s]+", "").trim();
                }
            }
            if (OcrParseHelpers.isEmpty(r.branchCode) && OcrParseHelpers.containsLabel(lines[i], "branch code")) {
                String val = OcrParseHelpers.valueAfterLabel(lines[i], "branch code");
                if (OcrParseHelpers.isEmpty(val)) val = OcrParseHelpers.nextNonEmptyNonLabel(lines, i);
                if (!OcrParseHelpers.isEmpty(val)) r.branchCode = val.replaceAll("^[:\\s]+", "").trim();
            }
            if (OcrParseHelpers.isEmpty(r.branchEmail) && OcrParseHelpers.containsLabel(lines[i], "branch email")) {
                String val = OcrParseHelpers.valueAfterLabel(lines[i], "branch email");
                if (OcrParseHelpers.isEmpty(val)) val = OcrParseHelpers.nextNonEmptyNonLabel(lines, i);
                if (!OcrParseHelpers.isEmpty(val) && val.contains("@")) r.branchEmail = val.replaceAll("^[:\\s]+", "").trim();
            }
            if (OcrParseHelpers.isEmpty(r.micr) && OcrParseHelpers.containsLabel(lines[i], "micr")) {
                String val = OcrParseHelpers.valueAfterLabel(lines[i], "micr code");
                if (OcrParseHelpers.isEmpty(val)) val = OcrParseHelpers.valueAfterLabel(lines[i], "micr");
                if (OcrParseHelpers.isEmpty(val)) val = OcrParseHelpers.nextNonEmptyNonLabel(lines, i);
                if (!OcrParseHelpers.isEmpty(val)) r.micr = val.replaceAll("[^0-9]", "");
            }
        }

        Matcher mCif = Pattern.compile("(?i)CIF\\s*(?:Number|No\\.?)?\\s*[:\\-]?\\s*([0-9]{8,14})").matcher(text);
        if (mCif.find()) {
            r.customerRelNo = mCif.group(1).trim();
        } else {
            Matcher m = Pattern.compile("\\b80\\d{9}\\b").matcher(text);
            if (m.find()) r.customerRelNo = m.group();
        }

        Matcher mAcc = Pattern.compile("(?i)Account\\s*(?:Number|No\\.?)?\\s*[:\\-]?\\s*([0-9]{10,18})").matcher(text);
        if (mAcc.find()) r.accountNumber = mAcc.group(1).trim();

        for (int i = 0; i < lines.length; i++) {
            if (OcrParseHelpers.isEmpty(r.branchPhoneNo) && OcrParseHelpers.containsLabel(lines[i], "branch phone")) {
                for (int j = i + 1; j < lines.length && j <= i + 5; j++) {
                    String digits = lines[j].trim().replaceAll("[^0-9]", "");
                    if (digits.length() >= 10) {
                        r.branchPhoneNo = digits.substring(digits.length() - 10);
                        break;
                    }
                }
                break;
            }
        }
        if (OcrParseHelpers.isEmpty(r.branchPhoneNo)) {
            String ph = OcrParseHelpers.extractPhone(text);
            r.branchPhoneNo = ph != null ? ph : OcrParseHelpers.extractAnyMobile(text, r.accountNumber, r.customerRelNo);
        }

        for (int i = 0; i < lines.length; i++) {
            if (lines[i].toLowerCase().contains("product")) {
                for (int j = i + 1; j < Math.min(i + 8, lines.length); j++) {
                    String candidate = lines[j].trim();
                    if (candidate.toLowerCase().contains("savings account") || candidate.toLowerCase().contains("saving")) {
                        r.accountType = candidate;
                        break;
                    }
                }
                break;
            }
        }
        if (OcrParseHelpers.isEmpty(r.accountType)) r.accountType = "Savings Account";

        // Address after email
        for (int i = 0; i < lines.length; i++) {
            if (Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}").matcher(lines[i]).find()) {
                StringBuilder addr = new StringBuilder();
                for (int j = i + 1; j < lines.length; j++) {
                    String next = lines[j].trim();
                    if (next.isEmpty() || OcrParseHelpers.isLabelLine(next) || next.contains("@")) break;
                    if (addr.length() > 0) addr.append("\n");
                    addr.append(next);
                }
                r.address = addr.toString().trim();
                break;
            }
        }

        Matcher mCustEmail = Pattern.compile("([a-zA-Z0-9._%+-]+@(?!sbi\\.co\\.in)[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,})", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mCustEmail.find()) r.email = mCustEmail.group(1).trim();

        r.branchAddress = BranchAddressExtractor.extract(text, "SBI");
        if (OcrParseHelpers.isEmpty(r.branchAddress) && !OcrParseHelpers.isEmpty(r.branch)) r.branchAddress = r.branch;
        if (!OcrParseHelpers.isEmpty(r.branchAddress) && (r.branchAddress.contains("Cheque") || r.branchAddress.contains("Debit")
                || r.branchAddress.contains("Balance") || r.branchAddress.contains("STATEMENT") || r.branchAddress.contains("Date No") || r.branchAddress.contains("Welcome:"))) {
            r.branchAddress = r.branch != null ? r.branch : "";
        }
        if (!OcrParseHelpers.isEmpty(r.branch)) {
            r.branchLocation = r.branch.contains("-") ? r.branch.split("-", 2)[1].trim() : r.branch;
        }
    }
}
