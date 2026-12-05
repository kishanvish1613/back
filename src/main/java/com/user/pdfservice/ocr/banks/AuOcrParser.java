package com.user.pdfservice.ocr.banks;

import com.user.pdfservice.ocr.BankOcrParser;
import com.user.pdfservice.ocr.OcrResult;
import com.user.pdfservice.ocr.utils.OcrParseHelpers;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Isolated OCR parser for AU Small Finance Bank (AU).
 */
public class AuOcrParser implements BankOcrParser {

    @Override
    public String bankCode() {
        return "AU";
    }

    @Override
    public void parse(OcrResult r, String text) {
        String[] lines = text.split("\\r?\\n");
        r.bankName = "AU";

        Matcher accMatcher = Pattern.compile("(?i)Account\\s+Number\\s*[:\\-]?\\s*(\\d{15,18})").matcher(text);
        if (accMatcher.find()) r.accountNumber = accMatcher.group(1).trim();
        if (OcrParseHelpers.isEmpty(r.accountNumber)) {
            Matcher directAcc = Pattern.compile("\\b(\\d{16})\\b").matcher(text);
            if (directAcc.find()) r.accountNumber = directAcc.group(1);
        }

        Matcher custMatcher = Pattern.compile("(?i)Customer\\s+ID\\s*[:\\-]?\\s*(\\d{7,10})").matcher(text);
        if (custMatcher.find()) r.customerRelNo = custMatcher.group(1).trim();

        Matcher typeMatcher = Pattern.compile("(?i)Account\\s+Type\\s*[:\\-]?\\s*([A-Za-z0-9\\s\\-]+?)(?=\\r|\\n|Branch|IFSC|$)").matcher(text);
        r.accountType = typeMatcher.find() ? typeMatcher.group(1).trim() : "AU Current Account-Basic";

        Matcher brMatcher = Pattern.compile("(?i)Branch\\s*[:\\-]?\\s*([A-Za-z0-9\\s\\-]+?)(?=\\r|\\n|IFSC|Nominee|$)").matcher(text);
        if (brMatcher.find()) r.branch = brMatcher.group(1).trim();

        Matcher ifscMatcher = Pattern.compile("(?i)IFSC\\s*[:\\-]?\\s*([A-Z]{4}0[A-Z0-9]{6})").matcher(text);
        if (ifscMatcher.find()) r.ifsc = ifscMatcher.group(1).trim();

        Matcher nomMatcher = Pattern.compile("(?i)Nominee\\s*[:\\-]?\\s*([A-Za-z0-9\\s\\-]+?)(?=\\r|\\n|Statement|Opening|$)").matcher(text);
        if (nomMatcher.find()) r.nomineeName = nomMatcher.group(1).trim();

        Matcher opBalMatcher = Pattern.compile("(?i)Opening\\s+Balance\\s*\\(?₹?\\)?\\s*[:\\-]?\\s*[₹\\s]*([0-9,]+(?:\\.[0-9]{1,2})?)").matcher(text);
        if (opBalMatcher.find()) r.openingBalance = opBalMatcher.group(1).replace(",", "").trim();

        Matcher periodMatcher = Pattern.compile("(?i)Statement\\s+Period\\s*[:\\-]?\\s*(\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4})\\s+to\\s+(\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4})").matcher(text);
        if (periodMatcher.find()) {
            r.statementPeriodStart = periodMatcher.group(1).trim();
            r.statementPeriodEnd = periodMatcher.group(2).trim();
        }

        Matcher nameMatcher = Pattern.compile("(?i)Name\\s*[:\\-]?\\s*([A-Za-z0-9\\s.&'\\-]+?)(?=\\s*Account\\s*Number|\\r|\\n|Customer|$)").matcher(text);
        if (nameMatcher.find()) r.name = nameMatcher.group(1).trim();

        boolean inAddr = false;
        List<String> addrParts = new ArrayList<>();
        java.util.function.Function<String, String> cleanAuLeft = l -> l == null ? ""
                : l.replaceAll("(?i)\\s*(?:Branch|IFSC|Nominee|Statement\\s*Date|Opening\\s*Balance|Closing\\s*Balance|Account\\s*Number|Account\\s*Type)\\s*[:\\-].*$", "").trim();

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            String upper = trimmed.toUpperCase();
            if (upper.startsWith("ADDRESS :") || upper.startsWith("ADDRESS:")) {
                inAddr = true;
                String rest = cleanAuLeft.apply(trimmed.replaceFirst("(?i)Address\\s*:\\s*", "").trim());
                if (!rest.isEmpty()) addrParts.add(rest);
                continue;
            }
            if (inAddr) {
                if (upper.startsWith("STATEMENT DATE") || upper.startsWith("STATEMENT PERIOD")
                        || upper.startsWith("OPENING BALANCE") || upper.startsWith("CLOSING BALANCE")
                        || upper.startsWith("TRANSACTION DATE")) {
                    break;
                }
                String cleaned = cleanAuLeft.apply(trimmed);
                if (!cleaned.isEmpty()) addrParts.add(cleaned);
            }
        }

        if (!addrParts.isEmpty()) r.address = String.join("\n", addrParts);
        if (r.address != null) {
            Matcher pinMatcher = Pattern.compile("\\b(\\d{6})\\b").matcher(r.address);
            if (pinMatcher.find()) r.pincode = pinMatcher.group(1);
        }

        String addrUpper = (r.address != null ? r.address : text).toUpperCase();
        if (addrUpper.contains("MADHYA PRADESH")) r.state = "MADHYA PRADESH";
        else if (addrUpper.contains("RAJASTHAN")) r.state = "RAJASTHAN";
        else if (addrUpper.contains("MAHARASHTRA")) r.state = "MAHARASHTRA";
        else if (addrUpper.contains("GUJARAT")) r.state = "GUJARAT";

        if (addrUpper.contains("BHOPAL")) r.city = "BHOPAL";
        else if (addrUpper.contains("JAIPUR")) r.city = "JAIPUR";
        else if (addrUpper.contains("INDORE")) r.city = "INDORE";

        r.country = "INDIA";
    }
}
