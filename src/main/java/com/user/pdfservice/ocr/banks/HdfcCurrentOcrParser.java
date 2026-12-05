package com.user.pdfservice.ocr.banks;

import com.user.pdfservice.ocr.BankOcrParser;
import com.user.pdfservice.ocr.OcrResult;
import com.user.pdfservice.ocr.extractors.AccountExtractor;
import com.user.pdfservice.ocr.extractors.AddressExtractor;
import com.user.pdfservice.ocr.extractors.BranchAddressExtractor;
import com.user.pdfservice.ocr.extractors.IfscExtractor;
import com.user.pdfservice.ocr.extractors.NameExtractor;
import com.user.pdfservice.ocr.utils.AddressUtils;
import com.user.pdfservice.ocr.utils.OcrParseHelpers;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Isolated OCR parser for HDFC Bank (Current / Biz Pro Plus / HDFCCURRENT).
 */
public class HdfcCurrentOcrParser implements BankOcrParser {

    @Override
    public String bankCode() {
        return "HDFCCURRENT";
    }

    @Override
    public void parse(OcrResult r, String text) {
        String[] lines = text.split("\\r?\\n");
        r.bankName = "HDFCCURRENT";

        Matcher accTypeMatcher = Pattern.compile("(?i)Account\\s+Type\\s*[:\\-]?\\s*([A-Za-z0-9\\s\\-()./]+?)(?=\\s*HDFC\\s+BANK|\\r|\\n|$)", Pattern.CASE_INSENSITIVE).matcher(text);
        if (accTypeMatcher.find()) {
            r.accountType = accTypeMatcher.group(1).trim();
        } else if (text.toLowerCase().contains("biz pro plus")) {
            r.accountType = "BIZ PRO PLUS ACCOUNT(1482)";
        } else if (text.toLowerCase().contains("current - residents")) {
            r.accountType = "CURRENT - RESIDENTS (202)";
        } else {
            r.accountType = "Current Account";
        }

        r.name = NameExtractor.extractHdfc(text);
        if (OcrParseHelpers.isEmpty(r.name)) {
            Matcher mEntity = Pattern.compile("(?im)^\\s*(M/S\\.?\\s+[A-Za-z0-9\\s.&'-]+?)(?=\\s*(?:City|State|Address|Account|Phone|Cust|A/C|RTGS|IFSC|MICR|OD|Currency|Email|\\d{6}|\\r|\\n|$))").matcher(text);
            if (mEntity.find()) r.name = mEntity.group(1).trim();
        }

        r.address = AddressExtractor.extractHdfc(text);
        if (OcrParseHelpers.isEmpty(r.address) && r.name != null && !r.name.isBlank()) {
            boolean captureAddr = false;
            StringBuilder addrBuilder = new StringBuilder();
            for (String line : lines) {
                String trimmed = line.trim();
                if (!captureAddr && (trimmed.equalsIgnoreCase(r.name) || trimmed.startsWith(r.name))) {
                    captureAddr = true;
                    continue;
                }
                if (captureAddr) {
                    if (trimmed.matches("(?i)(?:JOINT\\s+HOLDERS|Nomination|Statement\\s+From|From\\s*:|Account\\s+Status|RTGS|IFSC|MICR|Date\\s+Narration).*")) break;
                    String left = trimmed
                            .replaceAll("(?i)\\s*(?:Phone\\s*no\\.?|OD\\s*Limit|Currency|Email|Cust\\s*ID|Customer\\s*ID|Account\\s*No\\.?|PRIME\\s+POTENTIAL|A/C\\s*Open\\s*Date|Account\\s*Status|RTGS|IFSC|MICR|Branch\\s*Code).*$", "")
                            .replaceAll("(?i)\\s*\\b(City|State)\\s*:\\s*[A-Za-z\\s]+$", "")
                            .trim();
                    if (!left.isEmpty() && !left.equals(".")) {
                        if (addrBuilder.length() > 0) addrBuilder.append("\n");
                        addrBuilder.append(left);
                    }
                }
            }
            if (addrBuilder.length() > 0) r.address = addrBuilder.toString().trim();
        }
        if (r.address != null) r.pincode = AddressUtils.extractPincode(r.address);

        Matcher mNom = Pattern.compile("(?i)Nomination\\s*[:\\-]?\\s*([A-Za-z\\s]+?)(?=\\s*Account|\\s*Statement|\\s*From|\\r|\\n|$)", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mNom.find()) r.nomineeName = mNom.group(1).trim();

        Matcher mPeriod = Pattern.compile("(?:Statement\\s+)?From\\s*[:\\-]?\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})\\s+(?:To|to)\\s*[:\\-]?\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mPeriod.find()) {
            r.statementPeriodStart = mPeriod.group(1).trim();
            r.statementPeriodEnd = mPeriod.group(2).trim();
        }

        Matcher mBranch = Pattern.compile("(?i)Account\\s+Branch\\s*[:\\-]?\\s*([A-Za-z0-9\\s\\-]+?)(?=\\s*Address|\\r|\\n|$)", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mBranch.find()) {
            r.branch = mBranch.group(1).trim();
            r.branchLocation = r.branch;
        }

        Matcher mCity = Pattern.compile("(?i)\\bCity\\s*[:\\-]?\\s*([A-Za-z0-9\\s]+?)(?=\\s*State|\\r|\\n|$)", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mCity.find()) {
            r.city = mCity.group(1).trim();
            Matcher mCityPin = Pattern.compile("^(.*?)\\s*(\\d{6})$").matcher(r.city);
            if (mCityPin.find()) {
                r.city = mCityPin.group(1).trim();
                if (OcrParseHelpers.isEmpty(r.pincode)) r.pincode = mCityPin.group(2).trim();
            }
        }

        Matcher mState = Pattern.compile("(?i)\\bState\\b\\s*[:\\-]?\\s*([A-Za-z\\s]+?)(?=\\s*Phone|\\s*OD|\\r|\\n|$)", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mState.find()) r.state = mState.group(1).trim();

        boolean captureBranchAddr = false;
        StringBuilder branchAddrBuilder = new StringBuilder();
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.toLowerCase().startsWith("address :") || trimmed.toLowerCase().startsWith("address:")) {
                captureBranchAddr = true;
                String rest = trimmed.replaceFirst("(?i)address\\s*:\\s*", "").trim();
                if (!rest.isEmpty()) branchAddrBuilder.append(rest);
                continue;
            }
            if (captureBranchAddr) {
                if (trimmed.matches("(?i)(city\\s*:|state\\s*:|phone\\s*no|od\\s+limit|currency).*")) break;
                if (!trimmed.isEmpty()) {
                    if (branchAddrBuilder.length() > 0) branchAddrBuilder.append("\n");
                    branchAddrBuilder.append(trimmed);
                }
            }
        }
        r.branchAddress = BranchAddressExtractor.extract(text, "HDFCCURRENT");
        if (OcrParseHelpers.isEmpty(r.branchAddress) && branchAddrBuilder.length() > 0) r.branchAddress = branchAddrBuilder.toString().trim();
        if (r.branchAddress != null && r.city != null && !r.branchAddress.toLowerCase().contains(r.city.toLowerCase())) {
            r.branchAddress = r.branchAddress + ", " + r.city;
        }

        Matcher mBranchPhone = Pattern.compile("(?i)Phone\\s*(?:no\\.?)?\\s*[:\\-]?\\s*([0-9/\\-\\s]+?)(?=\\s*OD\\s+Limit|\\s*Currency|\\r|\\n|$)", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mBranchPhone.find()) r.branchPhoneNo = mBranchPhone.group(1).trim();

        Matcher mEmail = Pattern.compile("(?i)Email\\s*[:\\-]?\\s*([A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})", Pattern.CASE_INSENSITIVE).matcher(text);
        r.email = mEmail.find() ? mEmail.group(1).trim().toLowerCase() : OcrParseHelpers.extractEmail(text);

        Matcher mCustId = Pattern.compile("(?i)Cust(?:omer)?\\s*ID\\s*[:\\-]?\\s*(\\d+)", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mCustId.find()) {
            r.customerRelNo = mCustId.group(1).trim();
            r.crn = r.customerRelNo;
        }

        Matcher mAcc = Pattern.compile("(?i)Account\\s+No\\.?\\s*[:\\-]?\\s*(\\d{12,16})", Pattern.CASE_INSENSITIVE).matcher(text);
        r.accountNumber = mAcc.find() ? mAcc.group(1).trim() : AccountExtractor.extract(text, "HDFC");

        Matcher mOpenDate = Pattern.compile("(?i)A/C\\s+Open\\s+Date\\s*[:\\-]?\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mOpenDate.find()) r.accountOpenDate = mOpenDate.group(1).trim();

        Matcher mStatus = Pattern.compile("(?i)Account\\s+Status\\s*[:\\-]?\\s*([A-Za-z]+)", Pattern.CASE_INSENSITIVE).matcher(text);
        r.accountStatus = mStatus.find() ? mStatus.group(1).trim() : "Regular";

        Matcher mIfsc = Pattern.compile("(?i)(?:RTGS/NEFT\\s*)?IFSC\\s*[:\\-]?\\s*([A-Z]{4}0[A-Z0-9]{6})", Pattern.CASE_INSENSITIVE).matcher(text);
        r.ifsc = mIfsc.find() ? mIfsc.group(1).trim() : IfscExtractor.extract(text);

        Matcher mMicr = Pattern.compile("(?i)MICR\\s*(?:Code)?\\s*[:\\-]?\\s*(\\d{9})", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mMicr.find()) r.micr = mMicr.group(1).trim();

        Matcher mBrCode = Pattern.compile("(?i)Branch\\s+Code\\s*[:\\-]?\\s*(\\d+)", Pattern.CASE_INSENSITIVE).matcher(text);
        if (mBrCode.find()) r.branchCode = mBrCode.group(1).trim();

        Matcher mCustPhone = Pattern.compile("(?:^|\\s)(?:\\+91|91)?([6-9]\\d{9})(?:\\s|$|@)").matcher(text);
        if (mCustPhone.find()) r.phoneNumber = mCustPhone.group(1).trim();

        Matcher mSummaryTable = Pattern.compile(
                "(?is)STATEMENT\\s+SUMMARY[^\n]*\\n(?:[^\n]*Opening[^\n]*\\n)?\\s*([0-9,]+\\.\\d{2})\\s+\\d+\\s+\\d+\\s+[0-9,.]+\\s+[0-9,.]+\\s+([0-9,]+\\.\\d{2})"
        ).matcher(text);
        if (mSummaryTable.find()) {
            r.openingBalance = mSummaryTable.group(1).replaceAll(",", "").trim();
            r.closingBalance = mSummaryTable.group(2).replaceAll(",", "").trim();
        }
        if (r.openingBalance == null) {
            Matcher mSummaryOpen = Pattern.compile("(?i)Opening\\s+Balance\\s*[:\\-]?\\s*([0-9,]+\\.\\d{2})").matcher(text);
            if (mSummaryOpen.find()) r.openingBalance = mSummaryOpen.group(1).replaceAll(",", "").trim();
        }
        if (r.closingBalance == null) {
            Matcher mSummaryClose = Pattern.compile("(?i)Closing\\s+Bal(?:ance)?\\s*[:\\-]?\\s*([0-9,]+\\.\\d{2})").matcher(text);
            if (mSummaryClose.find()) r.closingBalance = mSummaryClose.group(1).replaceAll(",", "").trim();
        }
    }
}
