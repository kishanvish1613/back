package com.user.pdfservice.ocr;

import com.user.pdfservice.ocr.extractors.*;
import com.user.pdfservice.ocr.utils.AddressUtils;
import com.user.pdfservice.ocr.utils.OcrParseHelpers;
import com.user.pdfservice.ocr.utils.TextNormalizer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * OCR coordinator that routes each document to its bank-specific parser in BankOcrRegistry.
 */
public class OcrProcessingService {

    public static OcrResult process(String rawText) {
        return process(rawText, null);
    }

    public static OcrResult process(String rawText, String preferredTemplate) {
        String cleaned = TextNormalizer.normalize(
                TextNormalizer.deNoise(rawText)
        );

        System.out.println("DEBUG: Raw OCR text (first 1000 chars):\n" +
                (cleaned.length() > 1000 ? cleaned.substring(0, 1000) : cleaned));

        OcrResult r = new OcrResult();
        r.rawText = cleaned;

        // 1. Detect bank & resolve target format (honoring variant preference within the same bank family)
        r.ifsc = IfscExtractor.extract(cleaned);
        String detectedBank = BankDetector.detect(r.ifsc, cleaned);
        if (detectedBank == null) {
            detectedBank = "SBINEW";
        }
        String resolvedBank = resolveVariant(detectedBank, preferredTemplate);
        r.bankName = resolvedBank;

        // 2. Delegate exclusively to that bank template's isolated parser
        BankOcrParser parser = BankOcrRegistry.get(resolvedBank);
        parser.parse(r, cleaned);

        // 3. Shared safe fallbacks for any unassigned generic fields
        if (OcrParseHelpers.isEmpty(r.name)) {
            r.name = NameExtractor.extract(cleaned, r.bankName);
        }
        if (OcrParseHelpers.isEmpty(r.accountNumber)) {
            r.accountNumber = AccountExtractor.extract(cleaned, r.bankName);
        }
        if (OcrParseHelpers.isEmpty(r.ifsc)) {
            r.ifsc = IfscExtractor.extract(cleaned);
        }
        if (OcrParseHelpers.isEmpty(r.micr)) {
            r.micr = OcrParseHelpers.extractMICR(cleaned);
        }
        if (OcrParseHelpers.isEmpty(r.branch)) {
            r.branch = BranchExtractor.extract(cleaned, r.bankName);
        }
        if (OcrParseHelpers.isEmpty(r.branchAddress)) {
            r.branchAddress = BranchAddressExtractor.extract(cleaned, r.bankName);
        }
        if (OcrParseHelpers.isEmpty(r.address)) {
            r.address = AddressExtractor.extract(cleaned, r.bankName);
        }
        if (OcrParseHelpers.isEmpty(r.pincode)) {
            r.pincode = AddressUtils.extractPincode(r.address != null ? r.address : (r.branchAddress != null ? r.branchAddress : cleaned));
        }
        if (OcrParseHelpers.isEmpty(r.city)) {
            r.city = OcrParseHelpers.extractCityFromAddress(r.address != null ? r.address : r.branchAddress);
        }
        if (OcrParseHelpers.isEmpty(r.state)) {
            r.state = OcrParseHelpers.extractStateFromAddress(r.address != null ? r.address : r.branchAddress);
        }
        if (OcrParseHelpers.isEmpty(r.country)) {
            r.country = "INDIA";
        }
        if (OcrParseHelpers.isEmpty(r.accountType)) {
            r.accountType = extractAccountType(cleaned, r.bankName);
        }
        if (OcrParseHelpers.isEmpty(r.customerRelNo)) {
            r.customerRelNo = OcrParseHelpers.extractCrn(cleaned);
        }
        if (OcrParseHelpers.isEmpty(r.email) && !r.bankName.toUpperCase().startsWith("KOTAK")) {
            r.email = OcrParseHelpers.extractEmail(cleaned);
            if (r.email != null && !"SBINEW".equalsIgnoreCase(r.bankName)) {
                r.email = r.email.toLowerCase();
            }
        }
        if (OcrParseHelpers.isEmpty(r.phoneNumber)) {
            r.phoneNumber = OcrParseHelpers.extractPhone(cleaned);
        }

        // 4. Universal transaction balance & period fallback
        OcrParseHelpers.extractUniversalBalancesAndPeriods(r, cleaned);

        return r;
    }

    private static String resolveVariant(String detectedBank, String preferredTemplate) {
        if (preferredTemplate == null || preferredTemplate.isBlank()) {
            return detectedBank;
        }
        String pref = preferredTemplate.toUpperCase().trim();
        if (!BankOcrRegistry.supports(pref)) {
            return detectedBank;
        }
        String det = detectedBank.toUpperCase().trim();
        // Only apply preferred format variant when it belongs to the same bank family
        if (det.startsWith("SBI") && pref.startsWith("SBI")) return pref;
        if (det.startsWith("KOTAK") && pref.startsWith("KOTAK")) return pref;
        if (det.startsWith("HDFC") && pref.startsWith("HDFC")) return pref;
        return detectedBank;
    }

    // ==================== COMPATIBILITY DELEGATES ====================
    public static String extractPan(String text) { return OcrParseHelpers.extractPan(text); }
    public static String extractCkycr(String text) { return OcrParseHelpers.extractCkycr(text); }
    public static String extractEmail(String text) { return OcrParseHelpers.extractEmail(text); }
    public static String extractCrn(String text) { return OcrParseHelpers.extractCrn(text); }
    public static String extractPhone(String text) { return OcrParseHelpers.extractPhone(text); }
    public static String extractMICR(String text) { return OcrParseHelpers.extractMICR(text); }

    public static String extractBranchPhone(String text, String bank) {
        if (text == null) return null;
        String normalized = text.replaceAll("[ \t]+", " ").replaceAll("\\r", "").toUpperCase();
        if ("AXIS".equalsIgnoreCase(bank)) {
            Matcher m = Pattern.compile("TEL\\s*[:\\-]?\\s*([+0-9()\\s\\-]{8,20})", Pattern.CASE_INSENSITIVE).matcher(normalized);
            if (m.find()) return OcrParseHelpers.cleanPhone(m.group(1));
        }
        Matcher labeled = Pattern.compile("(PHONE|TEL|CONTACT|BRANCH\\h+PHONE(?:\\h+NUMBER)?)\\h*[:\\-]?\\h*([+0-9()\\s\\-]{8,20})", Pattern.CASE_INSENSITIVE).matcher(normalized);
        if (labeled.find()) return OcrParseHelpers.cleanPhone(labeled.group(2));
        return null;
    }

    public static String extractAccountType(String text, String bank) {
        if (text == null) return null;
        String normalized = text.replaceAll("[ \t]+", " ").replaceAll("\\r", "").toUpperCase();
        if ("AXIS".equals(bank)) {
            Matcher m = Pattern.compile("(SCHEME)\\s*(?:[:\\-]\\s*)?([^\\r\\n]{3,60}?)(?=\\s*CKYC|\\r|\\n|$)", Pattern.CASE_INSENSITIVE).matcher(normalized);
            if (m.find()) return OcrParseHelpers.cleanAccountType(m.group(2));
        } else if ("KOTAK".equals(bank) || "KOTAKNEW".equals(bank)) {
            Matcher m = Pattern.compile("\\bAccount\\h+Type\\h+([^\\r\\n]+)", Pattern.CASE_INSENSITIVE).matcher(text);
            if (m.find()) return m.group(1).trim();
        }
        Matcher labeled = Pattern.compile("(ACCOUNT\\s*(?:TYPE|DESCRIPTION)|A/C\\s*TYPE|SCHEME)\\s*(?:[:\\-]\\s*)?([^\\r\\n]{3,60})", Pattern.CASE_INSENSITIVE).matcher(normalized);
        if (labeled.find()) return OcrParseHelpers.cleanAccountType(labeled.group(2));
        Matcher common = Pattern.compile("\\b(SAVINGS?|CURRENT|SALARY|NRE|NRO|OD|OVERDRAFT|CASH\\s*CREDIT|LOAN)\\b", Pattern.CASE_INSENSITIVE).matcher(normalized);
        if (common.find()) return OcrParseHelpers.cleanAccountType(common.group(1));
        return null;
    }
}
