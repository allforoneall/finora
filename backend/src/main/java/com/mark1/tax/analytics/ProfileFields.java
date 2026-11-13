package com.mark1.tax.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mark1.tax.engine.TaxProfile;

import java.math.BigDecimal;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Flattens a tax profile to "income.salarySection17_1" -> "219336" style pairs of plain values,
 * so the parser output and the user-confirmed profile can be compared field by field.
 */
public final class ProfileFields {

    private ProfileFields() {
    }

    public static Map<String, String> flatten(ObjectMapper json, TaxProfile profile) {
        Map<String, String> out = new LinkedHashMap<>();
        if (profile != null) {
            walk("", json.valueToTree(profile), out);
            out.remove("year");
        }
        return out;
    }

    /** Missing and zero amounts count as equal. */
    public static boolean same(String a, String b) {
        BigDecimal x = number(a);
        BigDecimal y = number(b);
        boolean amounts = (x != null || a == null) && (y != null || b == null);
        if (amounts) {
            return (x == null ? BigDecimal.ZERO : x).compareTo(y == null ? BigDecimal.ZERO : y) == 0;
        }
        return Objects.equals(a, b);
    }

    private static BigDecimal number(String value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static void walk(String prefix, JsonNode node, Map<String, String> out) {
        if (node == null || node.isNull()) {
            return;
        }
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                walk(prefix.isEmpty() ? field.getKey() : prefix + "." + field.getKey(), field.getValue(), out);
            }
        } else if (node.isNumber()) {
            out.put(prefix, node.decimalValue().stripTrailingZeros().toPlainString());
        } else if (node.isValueNode()) {
            out.put(prefix, node.asText());
        }
    }
}
