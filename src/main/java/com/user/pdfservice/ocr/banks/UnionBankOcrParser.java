package com.user.pdfservice.ocr.banks;

import com.user.pdfservice.ocr.BankOcrParser;
import com.user.pdfservice.ocr.OcrResult;
import com.user.pdfservice.ocr.utils.OcrParseHelpers;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Isolated OCR parser for Union Bank of India (UNIONBANK).
 */
public class UnionBankOcrParser implements BankOcrParser {

    @Override
    public String bankCode() {
        return "UNIONBANK";
    }

    @Override
    public void parse(OcrResult r, String text) {
        String[] lines = text.split("\\r?\\n");
        r.bankName = "UNIONBANK";

        for (int i = 0; i < lines.length; i++) {
            if (lines[i].toLowerCase().contains("statement of account")) {
                for (int j = i + 1; j < lines.length; j++) {
                    String candidate = lines[j].trim();
                    if (!candidate.isEmpty() && !candidate.toLowerCase().contains("statement") && !candidate.toLowerCase().contains("union bank")) {
                        r.name = candidate;
                        break;
                    }
                }
                break;
            }
        }

        Matcher mEmail = Pattern.compile("(?i)E-?mail\\s*[:\\-]?\\s*([A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})").matcher(text);
        if (mEmail.find()) r.email = mEmail.group(1).toLowerCase();
        else {
            r.email = OcrParseHelpers.extractEmail(text);
            if (r.email != null) r.email = r.email.toLowerCase();
        }

        Matcher mPhone = Pattern.compile("(?i)Mobile(?:\\s*No\\.?)?\\s*[:\\-]?\\s*([0-9]{10,12})").matcher(text);
        r.phoneNumber = mPhone.find() ? mPhone.group(1) : OcrParseHelpers.extractPhone(text);

        Matcher mCity = Pattern.compile("(?i)\\bCity\\s*[:\\-]?\\s*([A-Za-z\\s]+?)(?=\\s*State|\\r|\\n|$)").matcher(text);
        if (mCity.find()) r.city = mCity.group(1).trim();

        Matcher mState = Pattern.compile("(?i)\\bState\\s*[:\\-]?\\s*([A-Za-z\\s]+?)(?=\\s*Country|\\r|\\n|$)").matcher(text);
        if (mState.find()) r.state = mState.group(1).trim();

        Matcher mCountry = Pattern.compile("(?i)\\bCountry\\s*[:\\-]?\\s*([A-Za-z\\s]+?)(?=\\s*Zip|\\r|\\n|$)").matcher(text);
        if (mCountry.find()) r.country = mCountry.group(1).trim();

        Matcher mPan = Pattern.compile("(?i)\\bPAN\\s*[:\\-]?\\s*([A-Z]{5}[0-9]{4}[A-Z])").matcher(text);
        if (mPan.find()) r.pan = mPan.group(1).trim();

        Matcher mZip = Pattern.compile("(?i)\\bZip\\s*[:\\-]?\\s*(\\d{6})").matcher(text);
        if (mZip.find()) r.pincode = mZip.group(1).trim();

        boolean captureAddr = false;
        StringBuilder addrBuilder = new StringBuilder();
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.toLowerCase().startsWith("c/o ") || (r.name != null && trimmed.equalsIgnoreCase(r.name))) {
                captureAddr = true;
                if (trimmed.toLowerCase().startsWith("c/o ")) addrBuilder.append(trimmed);
                continue;
            }
            if (captureAddr) {
                if (trimmed.matches("(?i)(city|state|country|zip|mobile|phone|e-mail|statement date|records from).*")) break;
                if (!trimmed.isEmpty() && !trimmed.contains("@") && !trimmed.matches("\\d{10,12}")) {
                    if (addrBuilder.length() > 0) addrBuilder.append("\n");
                    addrBuilder.append(trimmed);
                }
            }
        }
        r.address = addrBuilder.toString().trim();

        Matcher mBranch = Pattern.compile("(?i)\\bBranch\\s*[:\\-]?\\s*([A-Za-z0-9\\s\\-]+?)(?=\\s*Customer\\s+Id|\\r|\\n|$)").matcher(text);
        if (mBranch.find()) {
            r.branch = mBranch.group(1).trim();
            r.branchLocation = r.branch;
        }

        Matcher mAcc = Pattern.compile("(?i)Account\\s+No\\.?\\s*[:\\-]?\\s*(\\d{12,18})").matcher(text);
        if (mAcc.find()) r.accountNumber = mAcc.group(1).trim();

        Matcher mPeriod = Pattern.compile("Statement\\s+Period\\s+From\\s*-?\\s*(\\d{2}/\\d{2}/\\d{4})\\s+To\\s+(\\d{2}/\\d{2}/\\d{4})", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mPeriod.find()) {
            r.statementPeriodStart = mPeriod.group(1);
            r.statementPeriodEnd = mPeriod.group(2);
        }

        Matcher accTypeMatcher = Pattern.compile("(?i)Account\\s+Type\\s*[:\\-]?\\s*([A-Za-z\\s]+?)(?=\\s*MICR|\\r|\\n|$)").matcher(text);
        if (accTypeMatcher.find()) r.accountType = accTypeMatcher.group(1).trim();
        else if (text.toLowerCase().contains("current account")) r.accountType = "Current Account";
        else if (text.toLowerCase().contains("savings account")) r.accountType = "Savings Account";

        Matcher cifMatcher = Pattern.compile("(?i)Customer\\s+Id\\s*[:\\-]?\\s*(\\d+)", Pattern.CASE_INSENSITIVE).matcher(text);
        if (cifMatcher.find()) r.customerRelNo = cifMatcher.group(1);

        Matcher micrMatcher = Pattern.compile("(?i)MICR\\s*(?:Code)?\\s*[:\\-]?\\s*(\\d{9})", Pattern.CASE_INSENSITIVE).matcher(text);
        if (micrMatcher.find()) r.micr = micrMatcher.group(1);

        Matcher ifscMatcher = Pattern.compile("(?i)IFSC\\s*(?:Code)?\\s*[:\\-]?\\s*([A-Z]{4}0[A-Z0-9]{6})", Pattern.CASE_INSENSITIVE).matcher(text);
        if (ifscMatcher.find()) r.ifsc = ifscMatcher.group(1);

        Matcher ckycMatcher = Pattern.compile("(?i)CKYC\\s*(?:Number)?\\s*[:\\-]?\\s*(\\d+)", Pattern.CASE_INSENSITIVE).matcher(text);
        if (ckycMatcher.find()) r.ckycr = ckycMatcher.group(1);
    }
}
