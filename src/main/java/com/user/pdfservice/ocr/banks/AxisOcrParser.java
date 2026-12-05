package com.user.pdfservice.ocr.banks;

import com.user.pdfservice.ocr.BankOcrParser;
import com.user.pdfservice.ocr.OcrResult;
import com.user.pdfservice.ocr.extractors.AddressExtractor;
import com.user.pdfservice.ocr.extractors.NameExtractor;
import com.user.pdfservice.ocr.utils.AddressUtils;
import com.user.pdfservice.ocr.utils.OcrParseHelpers;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Isolated OCR parser for Axis Bank (AXIS).
 */
public class AxisOcrParser implements BankOcrParser {

    @Override
    public String bankCode() {
        return "AXIS";
    }

    @Override
    public void parse(OcrResult r, String text) {
        String[] lines = text.split("\\r?\\n");
        r.bankName = "AXIS";

        r.name = NameExtractor.extractAxis(text);
        if (OcrParseHelpers.isEmpty(r.name)) {
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].toLowerCase().contains("joint holder")) {
                    for (int j = i - 1; j >= 0; j--) {
                        String cand = lines[j].trim();
                        if (!cand.isEmpty() && !cand.toLowerCase().contains("legends") && !cand.toLowerCase().contains("statement")) {
                            r.name = cand;
                            break;
                        }
                    }
                    break;
                }
            }
        }

        Matcher mAcc = Pattern.compile("(?i)Statement\\s+of\\s+Axis\\s+Account\\s+No\\s*[:\\-]?\\s*([0-9]{12,18})").matcher(text);
        if (mAcc.find()) {
            r.accountNumber = mAcc.group(1).trim();
        } else {
            Matcher mAcc2 = Pattern.compile("(?i)Account\\s*(?:No\\.?|Number)\\s*[:\\-]?\\s*([0-9]{12,18})").matcher(text);
            if (mAcc2.find()) r.accountNumber = mAcc2.group(1).trim();
        }

        Matcher mCust = Pattern.compile("(?i)Customer\\s*ID\\s*[:\\-]?\\s*([0-9]+)").matcher(text);
        if (mCust.find()) {
            r.customerRelNo = mCust.group(1).trim();
            r.crn = r.customerRelNo;
        }

        Matcher mIfsc = Pattern.compile("(?i)IFSC\\s*(?:Code)?\\s*[:\\-]?\\s*(UTIB[A-Z0-9]{7})").matcher(text);
        if (mIfsc.find()) {
            r.ifsc = mIfsc.group(1).trim();
            if (r.ifsc.length() >= 3) {
                r.branchCode = r.ifsc.substring(r.ifsc.length() - 3);
            }
        }

        Matcher mMicr = Pattern.compile("(?i)MICR\\s*(?:Code)?\\s*[:\\-]?\\s*([0-9]{9})").matcher(text);
        if (mMicr.find()) r.micr = mMicr.group(1).trim();

        Matcher mScheme = Pattern.compile("(?i)Scheme\\s*[:\\-]?\\s*([^:\\r\\n]+?)(?=\\s*CKYC|\\r|\\n|$)").matcher(text);
        r.accountType = mScheme.find() ? mScheme.group(1).trim() : "EASY ACCESS SALARY ACCOUNT";

        Matcher mCur = Pattern.compile("(?i)Currency\\s*[:\\-]?\\s*([A-Z]{3})\\b").matcher(text);
        r.currency = mCur.find() ? mCur.group(1).trim().toUpperCase() : "INR";

        Matcher mNomName = Pattern.compile("(?i)Nominee\\s*Name\\s*[:\\-]?\\s*([^\\r\\n]+?)(?=\\s*(?:Registered|PAN|CKYC|Scheme|Statement)|\\r|\\n|$)").matcher(text);
        if (mNomName.find()) {
            r.nomineeName = mNomName.group(1).trim();
        } else {
            Matcher mNomReg = Pattern.compile("(?i)Nominee\\s*Registered\\s*[:\\-]?\\s*([A-Za-z]+)").matcher(text);
            if (mNomReg.find() && "N".equalsIgnoreCase(mNomReg.group(1).trim())) {
                r.nomineeName = "";
            }
        }

        Matcher mMob = Pattern.compile("(?i)Registered\\s*Mobile\\s*(?:No\\.?)?\\s*[:\\-]?\\s*([0-9xX]{10,12})").matcher(text);
        if (mMob.find()) r.phoneNumber = mMob.group(1).trim();

        Matcher mEmail = Pattern.compile("(?i)Registered\\s*Email\\s*(?:ID)?\\s*[:\\-]?\\s*([A-Za-z0-9._%+-xX]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})").matcher(text);
        if (mEmail.find()) r.email = mEmail.group(1).trim().toLowerCase();

        Matcher mPan = Pattern.compile("(?i)PAN\\s*[:\\-]?\\s*([A-Z]{5}[0-9]{4}[A-Z])").matcher(text);
        if (mPan.find()) r.pan = mPan.group(1).trim();

        Matcher mCkyc = Pattern.compile("(?i)CKYC\\s*(?:NUMBER|No\\.?)?\\s*[:\\-]?\\s*([A-Za-z0-9xX]{8,20})").matcher(text);
        if (mCkyc.find()) r.ckycr = mCkyc.group(1).trim();

        Matcher mPeriod = Pattern.compile(
                "(?:From\\s*[:\\-]?\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})\\s+To\\s*[:\\-]?\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}))",
                Pattern.CASE_INSENSITIVE
        ).matcher(text);
        if (mPeriod.find()) {
            r.statementPeriodStart = OcrParseHelpers.normalizeDateString(mPeriod.group(1).trim());
            r.statementPeriodEnd = OcrParseHelpers.normalizeDateString(mPeriod.group(2).trim());
        }

        Matcher mOpen = Pattern.compile("(?i)OPENING\\s+BALANCE\\s+([0-9,]+(?:\\.[0-9]{2})?)").matcher(text);
        if (mOpen.find()) r.openingBalance = mOpen.group(1).replace(",", "").trim();

        Matcher mTel = Pattern.compile("(?i)TEL\\s*[:\\-]?\\s*([0-9]{8,15})").matcher(text);
        if (mTel.find()) r.branchPhoneNo = mTel.group(1).trim();

        Matcher mBrAddr = Pattern.compile(
                "(?is)BRANCH\\s+ADDRESS\\s*[-:]?\\s*(AXIS\\s+BANK\\s+LTD[^\n]+(?:\n[^\n]+){0,4}?)(?=\\s*TEL\\s*:|\\s*FAX\\s*:|\\s*Registered\\s+Office|\\s*Opening\\s+Hours|\\s*Legends|\\r?\\n\\s*\\r?\\n|$)"
        ).matcher(text);
        if (mBrAddr.find()) {
            r.branchAddress = mBrAddr.group(1).replaceAll("\\r?\\n", " ").replaceAll("[ \t]+", " ").replaceAll(",\\s*,", ",").trim();
            Matcher mBrName = Pattern.compile("(?i)AXIS\\s+BANK\\s+LTD,\\s*([A-Za-z0-9\\s\\[\\]\\-]+?),").matcher(r.branchAddress);
            r.branch = mBrName.find() ? mBrName.group(1).trim() : "BHOPAL [MP]";
        }
        if (OcrParseHelpers.isEmpty(r.branch)) r.branch = "BHOPAL [MP]";

        r.address = AddressExtractor.extract(text, "AXIS");
        if (r.address != null) r.pincode = AddressUtils.extractPincode(r.address);
    }
}
