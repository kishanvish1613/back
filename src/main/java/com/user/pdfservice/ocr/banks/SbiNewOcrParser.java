package com.user.pdfservice.ocr.banks;

import com.user.pdfservice.ocr.BankOcrParser;
import com.user.pdfservice.ocr.OcrResult;
import com.user.pdfservice.ocr.extractors.BranchAddressExtractor;
import com.user.pdfservice.ocr.extractors.NameExtractor;
import com.user.pdfservice.ocr.utils.AddressUtils;
import com.user.pdfservice.ocr.utils.OcrParseHelpers;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Isolated OCR parser for State Bank of India (New Layout / SBINEW).
 */
public class SbiNewOcrParser implements BankOcrParser {

    @Override
    public String bankCode() {
        return "SBINEW";
    }

    @Override
    public void parse(OcrResult r, String text) {
        r.bankName = "SBINEW";

        String leftHeaderBlock = null;
        String rightHeaderBlock = null;
        String bodyText = text;
        if (text.contains("[SBINEW_LEFT]") && text.contains("[SBINEW_RIGHT]") && text.contains("[SBINEW_BODY]")) {
            int idxL = text.indexOf("[SBINEW_LEFT]");
            int idxR = text.indexOf("[SBINEW_RIGHT]");
            int idxB = text.indexOf("[SBINEW_BODY]");
            if (idxL >= 0 && idxR > idxL && idxB > idxR) {
                leftHeaderBlock = text.substring(idxL + "[SBINEW_LEFT]".length(), idxR).trim();
                rightHeaderBlock = text.substring(idxR + "[SBINEW_RIGHT]".length(), idxB).trim();
                bodyText = text.substring(idxB + "[SBINEW_BODY]".length()).trim();
            }
        }
        String[] lines = bodyText.split("\\r?\\n");
        String rightOrBody = rightHeaderBlock != null ? rightHeaderBlock : bodyText;
        String leftOrBody = leftHeaderBlock != null ? leftHeaderBlock : bodyText;

        if (leftHeaderBlock != null && rightHeaderBlock != null) {
            String[] leftLines = leftHeaderBlock.split("\\r?\\n");
            for (int i = 0; i < leftLines.length; i++) {
                String lt = leftLines[i].trim();
                if (lt.contains("@") && OcrParseHelpers.isEmpty(r.email)) {
                    r.email = lt;
                    if (OcrParseHelpers.isEmpty(r.name)) {
                        for (int j = i - 1; j >= 0; j--) {
                            String prev = leftLines[j].trim();
                            if (!prev.isEmpty() && !prev.toLowerCase().contains("statement") && !prev.toLowerCase().contains("summary")) {
                                r.name = prev;
                                break;
                            }
                        }
                    }
                    StringBuilder addrSb = new StringBuilder();
                    for (int j = i + 1; j < leftLines.length; j++) {
                        String nxt = leftLines[j].trim();
                        if (nxt.isEmpty() || nxt.toLowerCase().contains("date of statement")
                                || nxt.toLowerCase().contains("clear balance")
                                || nxt.toLowerCase().contains("statement from")) {
                            break;
                        }
                        if (addrSb.length() > 0) addrSb.append("\n");
                        addrSb.append(nxt);
                    }
                    if (addrSb.length() > 0) {
                        r.address = addrSb.toString().trim();
                    }
                    break;
                }
            }

            String[] rightLines = rightHeaderBlock.split("\\r?\\n");
            StringBuilder brAddrSb = new StringBuilder();
            boolean inBrAddr = false;
            for (String rl : rightLines) {
                String rt = rl.trim();
                if (rt.isEmpty()) continue;
                if (rt.equalsIgnoreCase("State Bank of India")) {
                    inBrAddr = true;
                    continue;
                }
                if (inBrAddr) {
                    if (rt.toLowerCase().startsWith("branch code") || rt.toLowerCase().startsWith("branch name")
                            || rt.toLowerCase().startsWith("cif number") || rt.toLowerCase().startsWith("account number")) {
                        break;
                    }
                    if (OcrParseHelpers.isEmpty(r.branchLocation) && brAddrSb.length() == 0 && rt.matches("^[A-Za-z][A-Za-z\\s.\\-]+-\\d{6}$")) {
                        r.branchLocation = rt;
                        continue;
                    }
                    if (brAddrSb.length() > 0) brAddrSb.append("\n");
                    brAddrSb.append(rt);
                }
            }
            if (brAddrSb.length() > 0) {
                r.branchAddress = brAddrSb.toString().trim();
            }
        }

        // Customer Name
        if (OcrParseHelpers.isEmpty(r.name)) {
            r.name = NameExtractor.extract(bodyText, "SBINEW");
        }

        // Statement Period / Date of Statement
        Matcher mStmtPeriod = Pattern.compile(
                "(?i)Account\\s+Statement\\s+from\\s+(\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4})\\s+to\\s+(\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4})"
        ).matcher(bodyText);
        if (mStmtPeriod.find()) {
            r.statementPeriodStart = OcrParseHelpers.normalizeDateString(mStmtPeriod.group(1));
            r.statementPeriodEnd = OcrParseHelpers.normalizeDateString(mStmtPeriod.group(2));
        } else {
            for (String line : lines) {
                Matcher m = Pattern.compile(
                        "Statement\\s+From\\s*:\\s*(\\d{2}-\\d{2}-\\d{4})\\s+to\\s+(\\d{2}-\\d{2}-\\d{4})",
                        Pattern.CASE_INSENSITIVE
                ).matcher(line);
                if (m.find()) {
                    r.statementPeriodStart = m.group(1);
                    r.statementPeriodEnd = m.group(2);
                    break;
                }
            }
        }
        if (OcrParseHelpers.isEmpty(r.statementPeriodEnd)) {
            Matcher mDateOfStmt = Pattern.compile("(?i)Date\\s+of\\s+Statement\\s*[:\\-]?\\s*(\\d{2}[/-]\\d{2}[/-]\\d{4})").matcher(bodyText);
            if (mDateOfStmt.find()) {
                r.statementPeriodEnd = mDateOfStmt.group(1).replace('/', '-');
                if (OcrParseHelpers.isEmpty(r.statementPeriodStart)) r.statementPeriodStart = r.statementPeriodEnd;
            }
        }

        // Balances
        Matcher mBalAsOn = Pattern.compile("(?i)Balance\\s+as\\s+on[^:\n]*?[:\\-]?\\s*([0-9,]+\\.\\d{2})").matcher(bodyText);
        if (mBalAsOn.find()) {
            r.openingBalance = mBalAsOn.group(1).replace(",", "").trim();
        }
        Matcher mSummary = Pattern.compile("(?i)Brought\\s+Forward[^\\n]*?\\n\\s*([\\d,]+\\.\\d{2})(?:CR)?\\s+\\d+\\s+\\d+\\s+[\\d,.]+\\s+[\\d,.]+\\s+([\\d,]+\\.\\d{2})(?:CR)?").matcher(bodyText);
        if (mSummary.find()) {
            if (OcrParseHelpers.isEmpty(r.openingBalance)) r.openingBalance = mSummary.group(1).replace(",", "").trim();
            r.closingBalance = mSummary.group(2).replace(",", "").trim();
        } else {
            Matcher mClear = Pattern.compile("(?i)Clear\\s+Balance\\s*[:\\-]?\\s*([\\d,]+\\.\\d{1,2})(?:CR|DR)?").matcher(bodyText);
            if (mClear.find()) {
                if (OcrParseHelpers.isEmpty(r.closingBalance)) r.closingBalance = mClear.group(1).replace(",", "").trim();
                if (OcrParseHelpers.isEmpty(r.openingBalance)) r.openingBalance = r.closingBalance;
            }
        }

        // Account Open Date (keep dd/MM/yyyy format for SBINEW)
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
                else if (!nextLine.isEmpty()) {
                    m = Pattern.compile("\\d+").matcher(nextLine);
                    if (m.find()) r.ckycr = m.group();
                }
                break;
            }
        }

        // Nominee Name
        Matcher mNomSbi = Pattern.compile("(?i)Nominee\\s+Name\\s*[:\\-]\\s*([A-Za-z0-9xX\\s.]+?)(?=\\s*(?:Statement\\s+From|Account\\s+open|\\r|\\n|$))").matcher(rightOrBody);
        if (mNomSbi.find()) {
            String candNom = mNomSbi.group(1).trim();
            if (!candNom.isEmpty() && !candNom.toLowerCase().contains("nominee")) {
                r.nomineeName = candNom;
            }
        }

        // Branch Name
        Matcher mBrNameExplicit = Pattern.compile("(?i)Branch\\s+Name\\s*[:\\-]\\s*([A-Za-z0-9\\s.\\-&/]+?)(?=\\s*(?:Branch\\s+Email|Branch\\s+Phone|CIF|Date\\s+of\\s+Statement|\\r|\\n|$))").matcher(rightOrBody);
        if (mBrNameExplicit.find()) {
            String val = mBrNameExplicit.group(1).trim();
            if (!val.isEmpty()) r.branch = val;
        }
        if (OcrParseHelpers.isEmpty(r.branch)) {
            for (int i = 0; i < lines.length; i++) {
                if (OcrParseHelpers.containsLabel(lines[i], "branch name")) {
                    String val = OcrParseHelpers.valueAfterLabel(lines[i], "branch name");
                    if (OcrParseHelpers.isEmpty(val)) val = OcrParseHelpers.nextNonEmptyNonLabel(lines, i);
                    if (!OcrParseHelpers.isEmpty(val)) {
                        r.branch = val.replaceAll("^[:\\s]+", "").trim();
                        break;
                    }
                }
            }
        }

        // Branch Code
        Matcher mBrCode = Pattern.compile("(?i)Branch\\s+Code\\s*[:\\-]\\s*(\\d{3,6})").matcher(rightOrBody);
        if (mBrCode.find()) {
            r.branchCode = mBrCode.group(1).trim();
        }

        // Branch Email
        Matcher mBrEmail = Pattern.compile("(?i)Branch\\s+Email(?:\\s*ID)?\\s*[:\\-]?\\s*([A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})").matcher(rightOrBody);
        if (mBrEmail.find()) {
            r.branchEmail = mBrEmail.group(1).trim();
        }

        // MICR
        Matcher mMicrSbi = Pattern.compile("(?i)MICR(?:\\s*Code)?\\s*[:\\-]\\s*(\\d{9})").matcher(rightOrBody);
        if (mMicrSbi.find()) {
            r.micr = mMicrSbi.group(1).trim();
        }

        // CIF Number
        Matcher mCif = Pattern.compile("(?i)CIF\\s*(?:Number|No\\.?)?\\s*[:\\-]?\\s*([0-9]{8,14})").matcher(rightOrBody);
        if (mCif.find()) {
            r.customerRelNo = mCif.group(1).trim();
        } else {
            Matcher m = Pattern.compile("\\b80\\d{9}\\b").matcher(bodyText);
            if (m.find()) r.customerRelNo = m.group();
        }

        // Account Number
        Matcher mAcc = Pattern.compile("(?i)Account\\s*(?:Number|No\\.?)?\\s*[:\\-]?\\s*([0-9]{10,18})").matcher(rightOrBody);
        if (mAcc.find()) {
            r.accountNumber = mAcc.group(1).trim();
        }

        // Left-column financial summary fields
        Matcher mInt = Pattern.compile("(?i)(?:Rate\\s+of\\s+Interest|Interest\\s+Rate)(?:\\s*\\(%\\s*p\\.a\\.\\))?\\s*[:\\-]?\\s*([0-9.]+\\s*%?(?:\\s*p\\.a\\.?)?)").matcher(leftOrBody);
        r.interestRate = mInt.find() ? mInt.group(1).trim() : "2.50 % p.a.";

        Matcher mMod = Pattern.compile("(?i)(?:\\+\\s*)?MOD\\s*Bal(?:ance)?\\s*[:\\-]?\\s*([\\d,]+\\.\\d{1,2})").matcher(leftOrBody);
        r.modBal = mMod.find() ? mMod.group(1).replace(",", "").trim() : "0.00";

        Matcher mUncl = Pattern.compile("(?i)Uncleared\\s+Amount\\s*[:\\-]?\\s*([\\d,]+\\.\\d{1,2})").matcher(leftOrBody);
        r.unclearedAmount = mUncl.find() ? mUncl.group(1).replace(",", "").trim() : "0.00";

        Matcher mLien = Pattern.compile("(?i)\\bLien\\s*(?:Amount)?\\s*[:\\-]?\\s*([\\d,]+\\.\\d{1,2})").matcher(leftOrBody);
        r.lien = mLien.find() ? mLien.group(1).replace(",", "").trim() : "0.0";

        Matcher mLimit = Pattern.compile("(?i)\\bLimit\\s*[:\\-]?\\s*([\\d,]+\\.\\d{1,2})").matcher(leftOrBody);
        r.limit = mLimit.find() ? mLimit.group(1).replace(",", "").trim() : "0.00";

        Matcher mMab = Pattern.compile("(?i)Monthly\\s+Avg\\s+Balance\\s*[:\\-]?\\s*([\\d,]+\\.\\d{1,2})").matcher(leftOrBody);
        r.monthlyAvgBalance = mMab.find() ? mMab.group(1).replace(",", "").trim() : "0.00";

        Matcher mDp = Pattern.compile("(?i)Drawing\\s+Power\\s*[:\\-]?\\s*([\\d,]+\\.\\d{1,2})").matcher(leftOrBody);
        r.drawingPower = mDp.find() ? mDp.group(1).replace(",", "").trim() : "0.00";

        // Currency & Account Status
        Matcher mCurr = Pattern.compile("(?i)\\bCurrency\\s*[:\\-]?\\s*([A-Z]{3})\\b").matcher(rightOrBody);
        r.currency = mCurr.find() ? mCurr.group(1).trim().toUpperCase() : "INR";

        Matcher mStat = Pattern.compile("(?i)Account\\s+Status\\s*[:\\-]?\\s*([A-Za-z]+)").matcher(rightOrBody);
        r.accountStatus = mStat.find() ? mStat.group(1).trim().toUpperCase() : "OPEN";

        // Branch Phone
        Matcher mBrPh = Pattern.compile("(?i)Branch\\s+Phone(?:\\s*(?:No\\.?|Number))?\\s*[:\\-]?\\s*(\\d{8,12})").matcher(rightOrBody);
        if (mBrPh.find()) {
            r.branchPhoneNo = mBrPh.group(1).trim();
        } else {
            for (int i = 0; i < lines.length; i++) {
                if (OcrParseHelpers.containsLabel(lines[i], "branch phone")) {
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
        }

        // Product (Account Type)
        Matcher mProd = Pattern.compile("(?i)\\bProduct\\s*[:\\-]\\s*([^:\\r\\n]+?)(?=\\s*(?:IFSC|Lien|Limit|Currency|Monthly|Interest|Drawing|Account\\s+Status|CKYCR|MICR|Nominee|$))").matcher(rightOrBody);
        if (mProd.find()) {
            String prod = mProd.group(1).trim();
            if (!prod.isEmpty() && !prod.equals("-") && !prod.equalsIgnoreCase("IFSC Code")) {
                r.accountType = prod;
            }
        }
        if (OcrParseHelpers.isEmpty(r.accountType)) {
            for (String line : lines) {
                if (line.toLowerCase().contains("savings account")) {
                    r.accountType = "Savings Account";
                    break;
                }
            }
        }

        // Address fallback
        if (OcrParseHelpers.isEmpty(r.address)) {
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
        }

        // Customer Email fallback (exclude @sbi.co.in, keep original case for SBINEW)
        if (OcrParseHelpers.isEmpty(r.email)) {
            Matcher mCustEmail = Pattern.compile("([a-zA-Z0-9._%+-]+@(?!sbi\\.co\\.in)[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,})", Pattern.CASE_INSENSITIVE).matcher(leftOrBody);
            if (mCustEmail.find()) r.email = mCustEmail.group(1).trim();
        }

        // Branch Address & Location
        if (OcrParseHelpers.isEmpty(r.branchAddress)) {
            r.branchAddress = BranchAddressExtractor.extract(bodyText, "SBINEW");
        }
        if (OcrParseHelpers.isEmpty(r.branchAddress) && !OcrParseHelpers.isEmpty(r.branch)) {
            r.branchAddress = r.branch;
        }
        if (!OcrParseHelpers.isEmpty(r.branchAddress)) {
            if (r.branchAddress.contains("Cheque") || r.branchAddress.contains("Debit") || r.branchAddress.contains("Balance")
                    || r.branchAddress.contains("STATEMENT") || r.branchAddress.contains("Date No") || r.branchAddress.contains("Welcome:")) {
                r.branchAddress = r.branch != null ? r.branch : "";
            }
        }
        if (OcrParseHelpers.isEmpty(r.branchLocation) && !OcrParseHelpers.isEmpty(r.branchAddress)) {
            Matcher mCityPin = Pattern.compile("([A-Z][A-Z\\s]+-\\d{6})").matcher(r.branchAddress.toUpperCase());
            if (mCityPin.find()) r.branchLocation = mCityPin.group(1).trim();
        }
        if (OcrParseHelpers.isEmpty(r.branchLocation) && !OcrParseHelpers.isEmpty(r.branch)) {
            r.branchLocation = r.branch.contains("-") ? r.branch.split("-", 2)[1].trim() : r.branch;
        }

        if (OcrParseHelpers.isEmpty(r.pincode)) {
            r.pincode = AddressUtils.extractPincode(r.address != null ? r.address : r.branchAddress);
        }
        if (OcrParseHelpers.isEmpty(r.city)) {
            r.city = OcrParseHelpers.extractCityFromAddress(r.address != null ? r.address : r.branchAddress);
        }
        if (OcrParseHelpers.isEmpty(r.state)) {
            r.state = OcrParseHelpers.extractStateFromAddress(r.address != null ? r.address : r.branchAddress);
        }
        if (OcrParseHelpers.isEmpty(r.country)) r.country = "INDIA";
    }
}
