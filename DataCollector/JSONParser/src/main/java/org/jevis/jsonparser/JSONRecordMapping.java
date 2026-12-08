package org.jevis.jsonparser;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

final class JSONRecordMapping {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    final String arrayPath;
    final Map<String, List<JsonNode>> filter;
    final boolean parentTimestamp;
    final boolean sumAtSameTime;
    final String timeZone;

    @JsonCreator
    private JSONRecordMapping(@JsonProperty("arrayPath") String arrayPath,
                              @JsonProperty("filter") Map<String, List<JsonNode>> filter,
                              @JsonProperty("parentTimestamp") boolean parentTimestamp,
                              @JsonProperty("sumAtSameTime") boolean sumAtSameTime,
                              @JsonProperty("timeZone") String timeZone) {
        this.arrayPath = arrayPath;
        this.filter = filter == null ? Collections.emptyMap() : validateFilter(filter);
        this.parentTimestamp = parentTimestamp;
        this.sumAtSameTime = sumAtSameTime;
        this.timeZone = timeZone;
    }

    static JSONRecordMapping read(String setting) throws IOException {
        if (setting.trim().isEmpty()) {
            return new JSONRecordMapping(null, null, false, false, null);
        }
        JSONRecordMapping mapping = MAPPER.readValue(setting, JSONRecordMapping.class);
        if (mapping == null || mapping.arrayPath == null || mapping.arrayPath.trim().isEmpty()) {
            throw new IllegalArgumentException("Record Mapping requires an arrayPath");
        }
        return mapping;
    }

    static Map<String, List<JsonNode>> readFilter(String setting) throws IOException {
        Map<String, List<JsonNode>> filter = MAPPER.readValue(setting, new TypeReference<Map<String, List<JsonNode>>>() {
        });
        if (filter == null || filter.isEmpty()) {
            throw new IllegalArgumentException("Record Filter requires at least one field");
        }
        return validateFilter(filter);
    }

    private static Map<String, List<JsonNode>> validateFilter(Map<String, List<JsonNode>> filter) {
        filter.forEach((path, values) -> {
            if (path.trim().isEmpty() || values == null || values.isEmpty()
                    || values.stream().anyMatch(value -> !validCriterion(value))) {
                throw new IllegalArgumentException("Invalid allowed values for record filter field " + path);
            }
        });
        return filter;
    }

    private static boolean validCriterion(JsonNode expected) {
        if (expected == null || expected.isNull()) {
            return false;
        }
        if (!expected.isObject()) {
            return expected.isValueNode();
        }
        Iterator<Map.Entry<String, JsonNode>> fields = expected.fields();
        if (!fields.hasNext()) {
            return false;
        }
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (field.getKey().trim().isEmpty() || !validFieldCriterion(field.getValue())) {
                return false;
            }
        }
        return true;
    }

    private static boolean validFieldCriterion(JsonNode expected) {
        if (!expected.isObject()) {
            return !expected.isNull() && expected.isValueNode();
        }
        Iterator<Map.Entry<String, JsonNode>> operators = expected.fields();
        if (!operators.hasNext()) {
            return false;
        }
        while (operators.hasNext()) {
            Map.Entry<String, JsonNode> operator = operators.next();
            if (!validNumericOperator(operator.getKey(), operator.getValue())) {
                return false;
            }
        }
        return true;
    }

    private static boolean validNumericOperator(String operator, JsonNode operand) {
        switch (operator) {
            case "in":
            case "notIn":
                if (!operand.isArray() || operand.size() == 0) {
                    return false;
                }
                for (JsonNode value : operand) {
                    if (!value.isNumber()) {
                        return false;
                    }
                }
                return true;
            case "gt":
            case "gte":
            case "lt":
            case "lte":
                return operand.isNumber();
            default:
                return false;
        }
    }

    static boolean matches(JsonNode record, Map<String, List<JsonNode>> filter) {
        return filter.entrySet().stream().allMatch(entry -> {
            JsonNode actual = field(record, entry.getKey());
            return entry.getValue().stream().anyMatch(expected -> matchesCriterion(actual, expected));
        });
    }

    private static boolean matchesCriterion(JsonNode actual, JsonNode expected) {
        if (!expected.isObject()) {
            return equalValue(actual, expected);
        }
        if (!actual.isArray()) {
            return false;
        }
        // All fields of an object criterion must match the same array element.
        for (JsonNode element : actual) {
            Iterator<Map.Entry<String, JsonNode>> fields = expected.fields();
            boolean matches = true;
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                if (!matchesFieldCriterion(field(element, field.getKey()), field.getValue())) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesFieldCriterion(JsonNode actual, JsonNode expected) {
        if (!expected.isObject()) {
            return equalValue(actual, expected);
        }
        BigDecimal value = decimalValue(actual);
        if (value == null) {
            return false;
        }
        Iterator<Map.Entry<String, JsonNode>> operators = expected.fields();
        while (operators.hasNext()) {
            Map.Entry<String, JsonNode> operator = operators.next();
            if (!matchesNumericOperator(value, operator.getKey(), operator.getValue())) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesNumericOperator(BigDecimal value, String operator, JsonNode operand) {
        switch (operator) {
            case "in":
                return containsNumber(operand, value);
            case "notIn":
                return !containsNumber(operand, value);
            case "gt":
                return value.compareTo(operand.decimalValue()) > 0;
            case "gte":
                return value.compareTo(operand.decimalValue()) >= 0;
            case "lt":
                return value.compareTo(operand.decimalValue()) < 0;
            case "lte":
                return value.compareTo(operand.decimalValue()) <= 0;
            default:
                return false;
        }
    }

    private static boolean containsNumber(JsonNode numbers, BigDecimal value) {
        for (JsonNode number : numbers) {
            if (value.compareTo(number.decimalValue()) == 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean equalValue(JsonNode actual, JsonNode expected) {
        if (!expected.isNumber()) {
            return actual.equals(expected);
        }
        BigDecimal value = decimalValue(actual);
        return value != null && value.compareTo(expected.decimalValue()) == 0;
    }

    private static BigDecimal decimalValue(JsonNode value) {
        if (!value.isNumber() && !value.isTextual()) {
            return null;
        }
        try {
            return new BigDecimal(value.asText().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static JsonNode field(JsonNode record, String path) {
        for (String segment : path.split("\\.")) {
            if (!record.isObject()) {
                return MissingNode.getInstance();
            }
            JsonNode exact = record.get(segment);
            if (exact == null) {
                // fhalcon documents "kwh" while some responses use "kWh".
                Iterator<Map.Entry<String, JsonNode>> properties = record.fields();
                while (properties.hasNext()) {
                    Map.Entry<String, JsonNode> property = properties.next();
                    if (property.getKey().equalsIgnoreCase(segment)) {
                        if (exact != null) {
                            return MissingNode.getInstance();
                        }
                        exact = property.getValue();
                    }
                }
            }
            if (exact == null) {
                return MissingNode.getInstance();
            }
            record = exact;
        }
        return record;
    }
}
