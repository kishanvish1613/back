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
 * Standalone OCR parser for HDFC Bank (Classic Savings / HDFC).
 */
public class HdfcClassicOcrParser implements BankOcrParser {

    @Override
    public String bankCode() {
        return "HDFC";
    }

    @Override
    public void parse(OcrResult r, String text) {
        String[] lines = text.split("\\r?\\n");
        r.bankName = "HDFC";

        Matcher accTypeMatcher = Pattern.compile("(?i)Account\\s+Type\\s*[:\\-]?\\s*([A-Za-z0-9\\s\\-()./]+?)(?=\\s*HDFC\\s+BANK|\\r|\\n|$)", Pattern.CASE_INSENSITIVE).matcher(text);
        r.accountType = accTypeMatcher.find() ? accTypeMatcher.group(1).trim() : "Savings Account";

        r.name = NameExtractor.extractHdfc(text);
        if (OcrParseHelpers.isEmpty(r.name)) {
            Matcher mEntity = Pattern.compile("(?im)^\\s*(M/S\\.?\\s+[A-Za-z0-9\\s.&'-]+?)(?=\\s*(?:City|State|Address|Account|Phone|Cust|A/C|RTGS|IFSC|MICR|OD|Currency|Email|\\d{6}|\\r|\\n|$))").matcher(text);
            if (mEntity.find()) r.name = mEntity.group(1).trim();
        }

        r.address = AddressExtractor.extractHdfc(text);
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
        r.branchAddress = BranchAddressExtractor.extract(text, "HDFC");
        if (OcrParseHelpers.isEmpty(r.branchAddress) && branchAddrBuilder.length() > 0) r.branchAddress = branchAddrBuilder.toString().trim();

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
    }
}
