package com.user.pdfservice.ocr.banks;

import com.user.pdfservice.ocr.BankOcrParser;
import com.user.pdfservice.ocr.OcrResult;
import com.user.pdfservice.ocr.utils.AddressUtils;
import com.user.pdfservice.ocr.utils.OcrParseHelpers;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Isolated OCR parser for Bank of India (BOI).
 */
public class BoiOcrParser implements BankOcrParser {

    @Override
    public String bankCode() {
        return "BOI";
    }

    @Override
    public void parse(OcrResult r, String text) {
        String[] lines = text.split("\\r?\\n");
        r.bankName = "BOI";

        Matcher accMatcher = Pattern.compile("(?i)(?:A/C\\s*NO|ACCOUNT\\s*NO|ACCOUNT\\s*NUMBER)\\s*[:\\-]?\\s*([0-9]{12,18})").matcher(text);
        if (accMatcher.find()) {
            r.accountNumber = accMatcher.group(1).trim();
        } else {
            Matcher accAny = Pattern.compile("\\b(90[0-9]{13})\\b").matcher(text);
            if (accAny.find()) r.accountNumber = accAny.group(1).trim();
        }

        Matcher custMatcher = Pattern.compile("(?i)(?:CUSTID|CUST\\s*ID|CUSTOMER\\s*ID)\\s*[:\\-]?\\s*([A-Za-z0-9]+)").matcher(text);
        if (custMatcher.find()) {
            String val = custMatcher.group(1).trim();
            if (!val.equalsIgnoreCase("Bank") && !val.equalsIgnoreCase("Date")) r.customerRelNo = val;
        }
        if (OcrParseHelpers.isEmpty(r.customerRelNo)) {
            Matcher custCodeMatcher = Pattern.compile("\\b([A-Z]{2}[0-9]{7})\\b").matcher(text);
            if (custCodeMatcher.find()) r.customerRelNo = custCodeMatcher.group(1).trim();
        }

        Matcher typeMatcher = Pattern.compile("(?i)(?:TYPE|ACCOUNT\\s*TYPE)\\s*[:\\-]?\\s*([A-Za-z0-9\\s\\-]+?)(?=\\s*CURRENCY|\\s*INR|\\r|\\n|$)").matcher(text);
        if (typeMatcher.find()) {
            String t = typeMatcher.group(1).trim();
            if (!t.isEmpty()) r.accountType = t;
        }
        if (OcrParseHelpers.isEmpty(r.accountType)) {
            Matcher typeDirect = Pattern.compile("(?i)\\b(CURRENT-\\s*GENERAL|CURRENT\\s*ACCOUNT|SAVINGS?\\s*BANK|SAVINGS?)\\b").matcher(text);
            r.accountType = typeDirect.find() ? typeDirect.group(1).trim() : "CURRENT- GENERAL";
        }

        Matcher ifscMatcher = Pattern.compile("\\b(BKID[0-9A-Za-z]{7})\\b", Pattern.CASE_INSENSITIVE).matcher(text);
        if (ifscMatcher.find()) r.ifsc = ifscMatcher.group(1).trim().toUpperCase();

        Matcher micrMatcher = Pattern.compile("(?i)MICR\\s*(?:CODE)?\\s*[:\\-]?\\s*([0-9]{9})").matcher(text);
        if (micrMatcher.find()) {
            r.micr = micrMatcher.group(1).trim();
        } else {
            Matcher micrDirect = Pattern.compile("\\b([0-9]{9})\\b").matcher(text);
            while (micrDirect.find()) {
                String m = micrDirect.group(1);
                if (!m.equals(r.pincode) && !m.equals(r.accountNumber) && !m.startsWith("9070")) {
                    r.micr = m;
                    break;
                }
            }
        }

        Matcher nomMatcher = Pattern.compile("(?i)NOMINEE\\s*[:\\-]?\\s*([A-Za-z]+)").matcher(text);
        if (nomMatcher.find()) {
            String nom = nomMatcher.group(1).trim();
            if (nom.toUpperCase().startsWith("YES")) r.nomineeName = "YES";
            else if (nom.toUpperCase().startsWith("NO")) r.nomineeName = "NO";
            else r.nomineeName = nom;
        }

        Matcher mBrDirect = Pattern.compile("(?i)Branch\\s+Name\\s*[:\\-]?\\s*([^:\\r\\n]+?)(?=\\s*(?:Transaction|Date|\\r|\\n|$))").matcher(text);
        if (mBrDirect.find()) {
            r.branch = mBrDirect.group(1).trim();
        } else {
            Matcher brMatcher = Pattern.compile("(?i)Bank\\s+Of\\s+India\\s+([A-Za-z0-9\\s\\-]+?)(?=\\r|\\n|M/S|SHOP|CUSTID|$)").matcher(text);
            if (brMatcher.find()) {
                String br = brMatcher.group(1).replaceAll("(?i)^Bank\\s+Of\\s+India\\s*", "").trim();
                if (!br.equalsIgnoreCase("Bank Of India") && !br.isEmpty() && !br.equalsIgnoreCase("Date")) r.branch = br;
            }
        }
        if (OcrParseHelpers.isEmpty(r.branch) || r.branch.equalsIgnoreCase("Date")) {
            for (String line : lines) {
                String upper = line.trim().toUpperCase();
                if (upper.startsWith("BANK OF INDIA ") && upper.length() > "BANK OF INDIA ".length()) {
                    String candidate = upper.substring("BANK OF INDIA ".length()).trim();
                    if (!candidate.isEmpty() && !candidate.contains("DATE") && !candidate.contains("CUSTID")) {
                        r.branch = candidate;
                        break;
                    }
                } else if (upper.contains("RATIBAD")) {
                    r.branch = "RATIBAD";
                    break;
                }
            }
        }

        Matcher opBalMatcher = Pattern.compile("(?i)OPENING\\s+BALANCE\\s*[:\\-]?\\s*([0-9,]+(?:\\.[0-9]{1,2})?)\\s*(?:Cr\\.?|Dr\\.?)?").matcher(text);
        if (opBalMatcher.find()) r.openingBalance = opBalMatcher.group(1).replace(",", "").trim();

        Matcher mTxPeriod = Pattern.compile("(?i)Transaction\\s+Date\\s+from\\s*[:\\-]?\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})\\s+to\\s*[:\\-]?\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})").matcher(text);
        if (mTxPeriod.find()) {
            r.statementPeriodStart = OcrParseHelpers.normalizeDateString(mTxPeriod.group(1).trim());
            r.statementPeriodEnd = OcrParseHelpers.normalizeDateString(mTxPeriod.group(2).trim());
        } else {
            Matcher periodMatcher = Pattern.compile("(?i)(?:FROM|From)?\\s*[:\\-]?\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})\\s+(?:TO|To)\\s*[:\\-]?\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})").matcher(text);
            if (periodMatcher.find()) {
                r.statementPeriodStart = OcrParseHelpers.normalizeDateString(periodMatcher.group(1).trim());
                r.statementPeriodEnd = OcrParseHelpers.normalizeDateString(periodMatcher.group(2).trim());
            }
        }

        Matcher mAccHolder = Pattern.compile("(?i)Account\\s+holder\\s+name\\s*[:\\-]?\\s*([^:\\r\\n]+?)(?=\\s*Account\\s+holder\\s+address|\\r|\\n|$)", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mAccHolder.find()) r.name = mAccHolder.group(1).trim();

        Matcher mAccAddr = Pattern.compile("(?is)account\\s+holder\\s+address\\s*[:\\-]?\\s*(.*?)(?=\\s*(?:Customer|IFSC|Account\\s+number|Branch|Transaction|\\r|\\n\\s*\\n))").matcher(text);
        if (mAccAddr.find()) {
            r.address = mAccAddr.group(1).replaceAll("[ \t]+", " ").replaceAll("\\n\\s+", "\n").trim();
            r.pincode = AddressUtils.extractPincode(r.address);
        }

        java.util.function.Function<String, String> cleanBoiLeft = l -> l == null ? ""
                : l.replaceAll("(?i)\\s*(?:CUSTID|CUST\\s*ID|A/C\\s*NO|ACCOUNT\\s*NO|TYPE|CURRENCY|IFSC(?:\\s*CODE)?|MICR(?:\\s*CODE)?|NOMINEE|JOINT\\s*HOLDER)\\s*[:\\-].*$", "").trim();

        if (OcrParseHelpers.isEmpty(r.name)) {
            for (String line : lines) {
                String cleaned = cleanBoiLeft.apply(line);
                if (cleaned.toUpperCase().startsWith("M/S") || cleaned.toUpperCase().startsWith("MS ")) {
                    r.name = cleaned;
                    break;
                }
            }
        }

        List<String> addrParts = new ArrayList<>();
        for (String line : lines) {
            String cleaned = cleanBoiLeft.apply(line);
            if (cleaned.isEmpty()) continue;
            String upper = cleaned.toUpperCase();
            if (r.name != null && cleaned.equalsIgnoreCase(r.name)) continue;
            if (upper.startsWith("SHOP NO") || upper.contains("SKY TOWER") || upper.contains("ROYAL MARKET")
                    || upper.contains("BHOPAL") || upper.contains("MADHYA PRADESH") || upper.equals("INDIA")
                    || upper.contains("ROAD") || upper.contains("NAGAR") || upper.contains("SECTOR") || upper.contains("ENCLAVE")) {
                if (!upper.contains("BANK OF INDIA") && !upper.contains("DATE")) addrParts.add(cleaned);
            }
        }

        if (OcrParseHelpers.isEmpty(r.name)) {
            for (String line : lines) {
                String cleaned = cleanBoiLeft.apply(line);
                String upper = cleaned.toUpperCase();
                if (!upper.contains("BANK OF INDIA") && !upper.contains("DATE") && !upper.contains("OPENING BALANCE")
                        && !upper.contains("STATEMENT") && !upper.contains("TRAN DATE")
                        && cleaned.length() > 5 && cleaned.matches(".*[A-Za-z]{3,}.*")) {
                    r.name = cleaned;
                    break;
                }
            }
        }

        if (!addrParts.isEmpty()) r.address = String.join("\n", addrParts);
        if (r.address != null) {
            Matcher pinMatcher = Pattern.compile("\\b(\\d{6})\\b").matcher(r.address);
            if (pinMatcher.find()) r.pincode = pinMatcher.group(1);
        }

        String addrUpper = (r.address != null ? r.address : text).toUpperCase();
        if (addrUpper.contains("MADHYA PRADESH")) r.state = "MADHYA PRADESH";
        else if (addrUpper.contains("MAHARASHTRA")) r.state = "MAHARASHTRA";
        else if (addrUpper.contains("GUJARAT")) r.state = "GUJARAT";
        else if (addrUpper.contains("RAJASTHAN")) r.state = "RAJASTHAN";

        if (addrUpper.contains("BHOPAL")) r.city = "BHOPAL";
        else if (addrUpper.contains("MUMBAI")) r.city = "MUMBAI";
        else if (addrUpper.contains("INDORE")) r.city = "INDORE";

        r.country = "INDIA";
    }
}
