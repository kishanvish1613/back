package com.user.pdfservice.ocr.banks;

import com.user.pdfservice.ocr.BankOcrParser;
import com.user.pdfservice.ocr.OcrResult;
import com.user.pdfservice.ocr.extractors.NameExtractor;
import com.user.pdfservice.ocr.utils.AddressUtils;
import com.user.pdfservice.ocr.utils.OcrParseHelpers;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Standalone OCR parser for Kotak Mahindra Bank (Classic / KOTAK).
 */
public class KotakClassicOcrParser implements BankOcrParser {

    @Override
    public String bankCode() {
        return "KOTAK";
    }

    @Override
    public void parse(OcrResult r, String text) {
        String[] lines = text.split("\\r?\\n");
        r.bankName = "KOTAK";

        // 1. Statement Period
        Matcher mPeriodText = Pattern.compile(
                "(\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4})\\s*-\\s*(\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4})",
                Pattern.CASE_INSENSITIVE
        ).matcher(text);
        if (mPeriodText.find()) {
            r.statementPeriodStart = OcrParseHelpers.normalizeKotakDate(mPeriodText.group(1));
            r.statementPeriodEnd = OcrParseHelpers.normalizeKotakDate(mPeriodText.group(2));
        } else {
            Matcher mPeriodSlash = Pattern.compile(
                    "(?:From\\s+)?(\\d{1,2}[/-]\\d{1,2}[/-]\\d{4})\\s+(?:To\\s+)?(\\d{1,2}[/-]\\d{1,2}[/-]\\d{4})",
                    Pattern.CASE_INSENSITIVE
            ).matcher(text);
            if (mPeriodSlash.find()) {
                r.statementPeriodStart = OcrParseHelpers.normalizeKotakDate(mPeriodSlash.group(1));
                r.statementPeriodEnd = OcrParseHelpers.normalizeKotakDate(mPeriodSlash.group(2));
            }
        }

        // 2. CRN & Name
        Matcher crnMatcher = Pattern.compile("(?i)\\bCRN\\s*[:\\-]?\\s*([xX\\d]{6,12})").matcher(text);
        if (crnMatcher.find()) {
            r.customerRelNo = crnMatcher.group(1).trim();
            r.crn = r.customerRelNo;
        } else {
            Matcher reln = Pattern.compile("(?i)Cust\\.?\\s*Reln\\.?\\s*No\\.?\\s*[:\\-]?\\s*([xX\\d]{6,12})").matcher(text);
            if (reln.find()) {
                r.customerRelNo = reln.group(1).trim();
                r.crn = r.customerRelNo;
            }
        }

        r.name = NameExtractor.extractKotak(text);
        if (r.name == null || r.name.isBlank()) {
            for (int i = 0; i < lines.length; i++) {
                String l = lines[i].trim();
                if (l.matches("(?i)^CRN\\b.*") || l.matches("(?i).*Cust\\.?\\s*Reln\\.?\\s*No.*")) {
                    for (int j = i - 1; j >= 0; j--) {
                        String prev = lines[j].trim();
                        if (!prev.isEmpty() && !prev.toLowerCase().contains("statement")) {
                            String cleanedPrev = prev.replaceAll("(?i)\\s*Account\\s+No\\.?.*", "").trim();
                            if (!cleanedPrev.isEmpty() && !cleanedPrev.matches(".*\\d{4}.*")) {
                                r.name = cleanedPrev;
                                break;
                            }
                        }
                    }
                    break;
                }
            }
        }

        // 3. Account Number & Type
        Matcher mAcc = Pattern.compile("(?i)Account\\s+No\\.?\\s*[:\\-]?\\s*(\\d{9,18})").matcher(text);
        if (mAcc.find()) r.accountNumber = mAcc.group(1).trim();

        Matcher mAccType = Pattern.compile("(?i)Account\\s+Type\\s*[:\\-]?\\s*([A-Za-z0-9\\s]+?)(?=\\s*Branch|\\s*Account\\s+Status|\\r|\\n|$)").matcher(text);
        r.accountType = mAccType.find() ? mAccType.group(1).trim() : "Savings";

        // 4. Branch Name & Location
        Matcher mBranch = Pattern.compile("(?i)\\bBranch\\s*[:\\-]?\\s*([A-Za-z0-9\\s\\-]+?)(?=\\s*Account\\s+Status|\\s*Branch\\s+Phone|\\r|\\n|$)").matcher(text);
        if (mBranch.find()) {
            String br = mBranch.group(1).trim();
            if (!br.equalsIgnoreCase("Address") && !br.toLowerCase().startsWith("phone")) {
                r.branch = br;
                r.branchLocation = r.branch.contains("-") ? r.branch.split("-", 2)[1].trim() : r.branch;
            }
        }

        // 5. MICR, IFSC, CKYC
        Matcher mMicr = Pattern.compile("(?i)MICR(?:\\s*Code)?\\s*[:\\-]?\\s*(\\d{9})").matcher(text);
        if (mMicr.find()) r.micr = mMicr.group(1).trim();

        Matcher mIfsc = Pattern.compile("(?i)IFSC(?:\\s*Code)?\\s*[:\\-]?\\s*([A-Z]{4}0[A-Z0-9]{6})").matcher(text);
        if (mIfsc.find()) r.ifsc = mIfsc.group(1).trim();

        Matcher mCkyc = Pattern.compile("(?i)\\bCKYC\\s*(?:Number|No\\.?)?\\s*[:\\-]?\\s*([0-9xX*]{6,20})").matcher(text);
        if (mCkyc.find()) r.ckycr = mCkyc.group(1).trim();

        // 6. Customer Address
        boolean captureAddr = false;
        StringBuilder addr = new StringBuilder();
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.matches("(?i)^CRN\\b.*") || trimmed.matches("(?i).*Cust\\.?\\s*Reln\\.?\\s*No.*")) {
                captureAddr = true;
                continue;
            }
            if (captureAddr) {
                if (trimmed.matches("(?i).*(MICR\\s*\\d|IFSC|CKYC\\s*(?:Number|No\\.?)|Savings\\s+Account\\s+Transactions|#\\s+Date\\s+Description|Date\\s+Narration).*")) {
                    break;
                }
                if (trimmed.matches("(?i)^(Branch\\s+Phone|Branch\\s+|Account\\s+No|Account\\s+Type|Account\\s+Status|Nominee\\s+Registered|Currency).*")) {
                    continue;
                }
                String cleanedLine = trimmed
                        .replaceAll("(?i)\\s*Account\\s+Status\\s+[A-Za-z]+", "")
                        .replaceAll("(?i)\\s*Nominee\\s+Registered\\s*[:\\-]?[A-Za-z\\s]+", "")
                        .replaceAll("(?i)\\s*Currency\\s*[:\\-]?[A-Za-z\\s]+", "")
                        .replaceAll("(?i)\\s*Account\\s+Type\\s+[A-Za-z]+", "")
                        .replaceAll("(?i)\\s*Branch\\s+Phone\\s*(?:Number|No\\.?)?\\s*\\d+", "")
                        .replaceAll("(?i)\\s*Branch\\s*[:\\-]?[A-Za-z0-9\\s\\-]+", "")
                        .replaceAll("(?i)\\s*MICR(?:\\s*Code)?\\s*[:\\-]?\\s*\\d+", "")
                        .replaceAll("(?i)\\s*IFSC(?:\\s*Code)?\\s*[:\\-]?\\s*[A-Z0-9]+", "")
                        .trim();
                if (cleanedLine.toLowerCase().contains("branch address")) {
                    cleanedLine = cleanedLine.replaceAll("(?i)\\s*Branch\\s+Address\\s*:?.*", "").trim();
                }
                if (!cleanedLine.isEmpty() && (r.name == null || !cleanedLine.equalsIgnoreCase(r.name))) {
                    if (addr.length() > 0) addr.append("\n");
                    addr.append(cleanedLine);
                }
            }
        }
        if (addr.length() > 0) {
            r.address = addr.toString().trim();
            r.pincode = AddressUtils.extractPincode(r.address);
        }

        // 7. Opening & Closing Balances
        Matcher mOpen = Pattern.compile("(?i)Opening\\s+Balance[\\s\\-–]*([\\d,]+\\.\\d{2})").matcher(text);
        if (mOpen.find()) r.openingBalance = mOpen.group(1).replace(",", "").trim();

        Matcher mClose = Pattern.compile("(?i)Closing\\s+Balance[\\s\\-–:]*([\\d,]+\\.\\d{2})").matcher(text);
        if (mClose.find()) r.closingBalance = mClose.group(1).replace(",", "").trim();

        // 8. Branch Address & Phone
        Matcher mBrAddrOld = Pattern.compile("(?is)Branch\\s+Address\\s*[:\\-]\\s*([^\n]+(?:\\n[^\n]+){1,3}?)(?=\\s*Branch\\s+Phone|\\s*MICR|\\s*IFSC|\\r|\\n|$)").matcher(text);
        if (mBrAddrOld.find()) {
            String cand = mBrAddrOld.group(1).replaceAll("\\r?\\n", " ").replaceAll("\\s{2,}", " ").trim();
            if (!cand.equalsIgnoreCase("Branch Phone Number") && !cand.toLowerCase().startsWith("branch phone")) {
                r.branchAddress = cand;
            }
        }
        Matcher mBrPhone = Pattern.compile("(?i)Branch\\s+Phone(?:\\s+Number|\\s*No\\.?)?\\s*[:\\-]?\\s*([6-9]\\d{9}|[0-9]{10,12})").matcher(text);
        if (mBrPhone.find()) {
            String p = mBrPhone.group(1).trim();
            if (r.accountNumber == null || !r.accountNumber.equals(p)) r.branchPhoneNo = p;
        }

        // 9. Email (excluding Kotak domains), PAN, Nominee
        Matcher mNom = Pattern.compile("(?i)Nominee\\s*Registered\\s*[:\\-]?\\s*([A-Za-z\\s]+?)(?=\\s*Currency|\\s*Branch|\\r|\\n|$)").matcher(text);
        if (mNom.find()) r.nomineeName = mNom.group(1).trim();

        Matcher mKotakStatus = Pattern.compile("(?i)Account\\s+Status\\s*[:\\-]?\\s*([A-Za-z]+)").matcher(text);
        r.accountStatus = mKotakStatus.find() ? mKotakStatus.group(1).trim() : "Active";

        Matcher mKotakPan = Pattern.compile("(?i)PAN\\s*[:\\-]?\\s*([A-Z]{5}[0-9]{4}[A-Z])").matcher(text);
        if (mKotakPan.find()) r.pan = mKotakPan.group(1).trim();

        Matcher mKotakEmail = Pattern.compile("(?i)Email(?:\\s*ID)?\\s*[:\\-]?\\s*([A-Za-z0-9._%+-]+@(?!.*kotak)[A-Za-z0-9.-]+\\.[A-Za-z]{2,})").matcher(text);
        if (mKotakEmail.find()) {
            String em = mKotakEmail.group(1).trim().toLowerCase();
            if (!em.contains("insurance")) r.email = em;
        }
    }
}
