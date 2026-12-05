package com.user.pdfservice.ocr.utils;

import com.user.pdfservice.ocr.OcrResult;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stateless string, date, identifier, and balance fallback utilities for bank OCR parsers.
 */
public final class OcrParseHelpers {

    private OcrParseHelpers() {}

    public static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }

    public static boolean containsLabel(String line, String label) {
        return line != null && label != null && line.toLowerCase().contains(label.toLowerCase());
    }

    public static boolean isLabelLine(String line) {
        if (line == null) return false;
        String lower = line.toLowerCase();
        return lower.matches(".*\\b(branch code|branch email|branch phone|micr|ifsc|cif|account no|product|phone|email|address|date|statement|branch name).*");
    }

    public static String valueAfterLabel(String line, String label) {
        if (line == null || label == null) return null;
        int idx = line.toLowerCase().indexOf(label.toLowerCase());
        if (idx == -1) return null;
        String rest = line.substring(idx + label.length());
        rest = rest.replaceFirst("^[\\s:]+", "").trim();
        return rest.isEmpty() ? null : rest;
    }

    public static String nextNonEmptyNonLabel(String[] lines, int currentIndex) {
        for (int j = currentIndex + 1; j < lines.length; j++) {
            String next = lines[j].trim();
            if (next.isEmpty() || isLabelLine(next)) continue;
            if (next.matches("^[\\s:\\-]+$")) continue;
            return next;
        }
        return null;
    }

    public static String extractAnyMobile(String text, String accountNumber, String cif) {
        if (text == null) return null;
        String headerSection = text;
        String[] cuts = {"Account Statement from", "Txn Date", "Transaction Date", "Savings Account Transactions", "Tran Date"};
        for (String cut : cuts) {
            int idx = headerSection.indexOf(cut);
            if (idx != -1) {
                headerSection = headerSection.substring(0, idx);
                break;
            }
        }
        Matcher m = Pattern.compile("\\b[6-9]\\d{9}\\b").matcher(headerSection);
        while (m.find()) {
            String candidate = m.group();
            if (!candidate.equals(accountNumber) && !candidate.equals(cif)) return candidate;
        }
        return null;
    }

    public static String extractPan(String text) {
        if (text == null) return null;
        Matcher m = Pattern.compile("(?i)PAN\\s*:?\\s*([A-Z]{5}[0-9]{4}[A-Z])").matcher(text);
        return m.find() ? m.group(1) : null;
    }

    public static String extractCkycr(String text) {
        if (text == null) return null;
        Matcher m = Pattern.compile("(?i)ckycr\\s*(number)?\\s*[:\\-]?\\s*([0-9]{14})").matcher(text);
        return m.find() ? m.group(2) : null;
    }

    public static String extractEmail(String text) {
        if (text == null) return null;
        Matcher m = Pattern.compile("([A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})").matcher(text);
        return m.find() ? m.group(1) : null;
    }

    public static String extractCrn(String text) {
        if (text == null) return null;
        Matcher m = Pattern.compile("(?i)(customer|cust reln|cif|crn|cust)\\s*(id|no\\.?)?\\s*[:\\-]?\\s*([xX\\d]{9,11})").matcher(text);
        return m.find() ? m.group(3) : null;
    }

    public static String extractPhone(String text) {
        if (text == null) return null;
        Matcher m = Pattern.compile("(?i)(registered\\s*)?(mobile|phone)\\s*(no\\.?|number)?\\s*[:\\-]?\\s*([xX\\d]{10})").matcher(text);
        return m.find() ? m.group(4) : null;
    }

    public static String cleanPhone(String s) {
        if (s == null) return null;
        String digits = s.replaceAll("[^0-9+]", "");
        if (digits.startsWith("91") && digits.length() > 10) digits = digits.substring(digits.length() - 10);
        return digits.length() == 10 ? digits : null;
    }

    public static String extractMICR(String text) {
        if (text == null) return null;
        String normalized = text.replaceAll("[ \t]+", " ").replaceAll("\\r", "").toUpperCase();
        Matcher labeled = Pattern.compile("MICR\\s*(?:CODE|NUMBER)?\\s*[:\\-]?\\s*(\\d{9})", Pattern.CASE_INSENSITIVE).matcher(normalized);
        if (labeled.find()) return labeled.group(1);
        Matcher loose = Pattern.compile("\\b\\d{9}\\b").matcher(normalized);
        while (loose.find()) {
            String candidate = loose.group();
            if (!candidate.matches("000000000") && !candidate.matches("111111111")) return candidate;
        }
        return null;
    }

    public static String cleanAccountType(String s) {
        if (s == null) return null;
        s = s.replaceAll("\\s{2,}", " ").trim();
        if (s.matches("SAVING(S)?")) return "SAVINGS";
        if (s.contains("CURRENT")) return "CURRENT";
        if (s.contains("SALARY")) return "SALARY";
        if (s.contains("NRE")) return "NRE";
        if (s.contains("NRO")) return "NRO";
        if (s.contains("OVERDRAFT") || s.contains("OD")) return "OVERDRAFT";
        if (s.contains("CASH CREDIT")) return "CASH CREDIT";
        return s;
    }

    public static String normalizeKotakDate(String raw) {
        if (raw == null) return null;
        raw = raw.trim();
        Matcher m = Pattern.compile("(\\d{1,2})\\s+([A-Za-z]{3})\\s+(\\d{4})").matcher(raw);
        if (m.find()) {
            String day = String.format("%02d", Integer.parseInt(m.group(1)));
            String month = monthToNumber(m.group(2));
            return day + "-" + month + "-" + m.group(3);
        }
        Matcher m2 = Pattern.compile("(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4})").matcher(raw);
        if (m2.find()) {
            String day = String.format("%02d", Integer.parseInt(m2.group(1)));
            String month = String.format("%02d", Integer.parseInt(m2.group(2)));
            return day + "-" + month + "-" + m2.group(3);
        }
        return raw;
    }

    public static String normalizeDateString(String raw) {
        if (raw == null) return null;
        raw = raw.trim();
        Matcher m = Pattern.compile("(\\d{1,2})\\s+([A-Za-z]{3})\\s+(\\d{2,4})").matcher(raw);
        if (m.find()) {
            String day = String.format("%02d", Integer.parseInt(m.group(1)));
            String month = monthToNumber(m.group(2));
            String year = m.group(3);
            if (year.length() == 2) year = (Integer.parseInt(year) > 70 ? "19" : "20") + year;
            return day + "-" + month + "-" + year;
        }
        Matcher m2 = Pattern.compile("(\\d{1,2})[/-](\\d{1,2})[/-](\\d{2,4})").matcher(raw);
        if (m2.find()) {
            String day = String.format("%02d", Integer.parseInt(m2.group(1)));
            String month = String.format("%02d", Integer.parseInt(m2.group(2)));
            String year = m2.group(3);
            if (year.length() == 2) year = (Integer.parseInt(year) > 70 ? "19" : "20") + year;
            return day + "-" + month + "-" + year;
        }
        return raw;
    }

    private static String monthToNumber(String monthName) {
        switch (monthName.toLowerCase()) {
            case "jan": return "01";
            case "feb": return "02";
            case "mar": return "03";
            case "apr": return "04";
            case "may": return "05";
            case "jun": return "06";
            case "jul": return "07";
            case "aug": return "08";
            case "sep": return "09";
            case "oct": return "10";
            case "nov": return "11";
            case "dec": return "12";
            default: return "01";
        }
    }

    public static String extractCityFromAddress(String addr) {
        if (addr == null) return null;
        String u = addr.toUpperCase();
        String[] cities = {"BHOPAL", "INDORE", "MUMBAI", "SURAT", "AHMEDABAD", "VADODARA", "JAIPUR", "DEWAS", "DELHI", "PUNE", "NAGPUR", "KOLKATA", "CHENNAI", "BANGALORE", "HYDERABAD", "LUCKNOW", "GWALIOR", "JABALPUR", "UJJAIN", "RAIPUR", "MAHWA", "DAUSA"};
        for (String c : cities) {
            if (u.contains(c)) return c;
        }
        return null;
    }

    public static String extractStateFromAddress(String addr) {
        if (addr == null) return null;
        String u = addr.toUpperCase();
        if (u.contains("MADHYA PRADESH") || u.contains("M.P.")) return "MADHYA PRADESH";
        if (u.contains("MAHARASHTRA")) return "MAHARASHTRA";
        if (u.contains("GUJARAT")) return "GUJARAT";
        if (u.contains("RAJASTHAN")) return "RAJASTHAN";
        if (u.contains("UTTAR PRADESH") || u.contains("U.P.")) return "UTTAR PRADESH";
        if (u.contains("KARNATAKA")) return "KARNATAKA";
        if (u.contains("TAMIL NADU")) return "TAMIL NADU";
        if (u.contains("DELHI")) return "DELHI";
        return null;
    }

    public static void extractUniversalBalancesAndPeriods(OcrResult r, String text) {
        if (text == null) return;

        if (isEmpty(r.statementPeriodStart) || isEmpty(r.statementPeriodEnd)) {
            Matcher mPeriod = Pattern.compile(
                    "(?i)(?:Statement\\s+Period|Statement\\s+From|Period|From)\\s*[:\\-]?\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4})\\s*(?:to|-|TO)\\s*[:\\-]?\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4})"
            ).matcher(text);
            if (mPeriod.find()) {
                if (isEmpty(r.statementPeriodStart)) r.statementPeriodStart = normalizeDateString(mPeriod.group(1));
                if (isEmpty(r.statementPeriodEnd)) r.statementPeriodEnd = normalizeDateString(mPeriod.group(2));
            }
        }

        if (isEmpty(r.openingBalance)) {
            Matcher mOpen = Pattern.compile(
                    "(?i)(?:OPENING\\s+BALANCE|Brought\\s+Forward|Balance\\s+B/F|Bal\\s+as\\s+on[^:\\n]*?|Clear\\s+Balance)\\s*[:\\-]?\\s*([0-9,]+\\.\\d{2})(?:\\s*(?:CR|DR|Cr|Dr))?"
            ).matcher(text);
            if (mOpen.find()) {
                r.openingBalance = mOpen.group(1).replace(",", "").trim();
            }
        }

        if (isEmpty(r.closingBalance)) {
            Matcher mClose = Pattern.compile(
                    "(?i)(?:CLOSING\\s+BALANCE|Closing\\s+Bal|Carried\\s+Forward|Balance\\s+C/F)\\s*[:\\-]?\\s*([0-9,]+\\.\\d{2})(?:\\s*(?:CR|DR|Cr|Dr))?"
            ).matcher(text);
            if (mClose.find()) {
                r.closingBalance = mClose.group(1).replace(",", "").trim();
            }
        }

        Pattern txLinePattern = Pattern.compile(
                "(?im)^\\s*(?:\\d+\\s+)?(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{2,4})\\b.*?(?:([0-9,]+\\.\\d{2})\\s*(?:\\(?(?:Dr|Cr|DR|CR)\\)?)?\\s+)?(?:([0-9,]+\\.\\d{2})\\s*(?:\\(?(?:Dr|Cr|DR|CR)\\)?)?\\s+)?([0-9,]+\\.\\d{2})(?:\\s*\\(?(?:Dr|Cr|DR|CR)\\)?)?\\s*$"
        );
        Matcher mTx = txLinePattern.matcher(text);

        String firstTxDate = null;
        String lastTxDate = null;
        String firstBal = null;
        String firstAmt1 = null;
        String firstAmt2 = null;
        String lastBal = null;

        while (mTx.find()) {
            String date = mTx.group(1);
            String a1 = mTx.group(2);
            String a2 = mTx.group(3);
            String bal = mTx.group(4);

            if (firstTxDate == null) {
                firstTxDate = date;
                firstAmt1 = a1;
                firstAmt2 = a2;
                firstBal = bal;
            }
            lastTxDate = date;
            lastBal = bal;
        }

        if (isEmpty(r.closingBalance) && lastBal != null) {
            r.closingBalance = lastBal.replace(",", "").trim();
        }

        if (isEmpty(r.openingBalance) && firstBal != null) {
            try {
                double bVal = Double.parseDouble(firstBal.replace(",", ""));
                if (firstAmt1 != null && firstAmt2 != null) {
                    double d1 = Double.parseDouble(firstAmt1.replace(",", ""));
                    double d2 = Double.parseDouble(firstAmt2.replace(",", ""));
                    r.openingBalance = String.format(Locale.US, "%.2f", Math.max(0.0, bVal + d1 - d2));
                } else if (firstAmt1 != null) {
                    double amt = Double.parseDouble(firstAmt1.replace(",", ""));
                    double cand1 = bVal + amt;
                    double cand2 = bVal - amt;
                    r.openingBalance = String.format(Locale.US, "%.2f", cand2 >= 0 ? cand2 : cand1);
                } else {
                    r.openingBalance = String.format(Locale.US, "%.2f", bVal);
                }
            } catch (Exception ignored) {
            }
        }

        if (isEmpty(r.statementPeriodStart) && firstTxDate != null) {
            r.statementPeriodStart = normalizeDateString(firstTxDate);
        }
        if (isEmpty(r.statementPeriodEnd) && lastTxDate != null) {
            r.statementPeriodEnd = normalizeDateString(lastTxDate);
        }
    }
}
