package com.user.pdfservice.ocr;

import com.user.pdfservice.ocr.banks.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Registry mapping each bank template code to its isolated OCR parser.
 */
public final class BankOcrRegistry {

    private static final Map<String, BankOcrParser> PARSERS = new LinkedHashMap<>();

    static {
        register(new SbiNewOcrParser());
        register(new SbiClassicOcrParser());
        register(new SbiAltOcrParser());
        register(new KotakNewOcrParser());
        register(new KotakClassicOcrParser());
        register(new HdfcClassicOcrParser());
        register(new HdfcCurrentOcrParser());
        register(new AxisOcrParser());
        register(new BoiOcrParser());
        register(new AuOcrParser());
        register(new UnionBankOcrParser());
    }

    private BankOcrRegistry() {}

    private static void register(BankOcrParser parser) {
        PARSERS.put(parser.bankCode().toUpperCase(), parser);
    }

    public static BankOcrParser get(String bankCode) {
        if (bankCode == null) return PARSERS.get("SBINEW");
        return PARSERS.getOrDefault(bankCode.toUpperCase().trim(), PARSERS.get("SBINEW"));
    }

    public static boolean supports(String bankCode) {
        return bankCode != null && PARSERS.containsKey(bankCode.toUpperCase().trim());
    }
}
