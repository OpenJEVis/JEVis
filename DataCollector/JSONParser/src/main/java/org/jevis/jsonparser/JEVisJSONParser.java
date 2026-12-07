package org.jevis.jsonparser;

import com.fasterxml.jackson.databind.JsonNode;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jevis.api.*;
import org.jevis.commons.DatabaseHelper;
import org.jevis.commons.classes.JC;
import org.jevis.commons.driver.DataCollectorTypes;
import org.jevis.commons.driver.Parser;
import org.jevis.commons.driver.ParserReport;
import org.jevis.commons.driver.Result;
import org.joda.time.DateTime;
import org.joda.time.DateTimeZone;
import org.joda.time.format.DateTimeFormat;
import org.joda.time.format.DateTimeFormatter;
import org.joda.time.format.DateTimeFormatterBuilder;
import org.joda.time.format.ISODateTimeFormat;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class JEVisJSONParser implements Parser {
    private static final Logger logger = LogManager.getLogger(JEVisJSONParser.class);
    List<JEVisObject> jsonChannels = new ArrayList<>();
    JEVisObject parserObject;
    List<Result> results = new ArrayList<>();
    private DateTimeZone timeZone;
    private boolean readoutWindowConfirmed;

    private static String getStatusOkCondition(JEVisObject jsonChannel, String stausValueOk) throws JEVisException {
        String statusOK = null;
        if (jsonChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.STAUS_VALUE_OK).hasSample()) {
            statusOK = jsonChannel.getAttribute(stausValueOk).getLatestSample().getValueAsString();
        }
        return statusOK;
    }

    private static List<String> getStatusList(JSONParser jsonParser, JEVisObject jsonChannel) throws JEVisException {
        String statusPath;
        List<String> statusValues = null;
        if (jsonChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.STATUS_PATH).hasSample()) {
            statusPath = jsonChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.STATUS_PATH).getLatestSample().getValueAsString();
            statusValues = jsonParser.parse(statusPath).stream().map(JsonNode::asText).collect(Collectors.toList());
        }
        return statusValues;
    }

    private static List<Result> getResults(String targetString, Map<DateTime, ?> map) {
        List<Result> resultList = map.entrySet().stream().map(dateTimeStringEntry -> new Result(targetString, dateTimeStringEntry.getValue(), dateTimeStringEntry.getKey())).collect(Collectors.toList());
        return resultList;
    }

    private static String getRegex(JEVisObject jsonChannel) throws JEVisException {
        String regex = getStatusOkCondition(jsonChannel, DataCollectorTypes.Channel.JSONChannel.REGEX);
        return regex;
    }

    private static Map<DateTime, ?> getDateValueMap(List<DateTime> finalDateTimeList, List<?> valueList, List<String> statusList, String OK) {
        Map<DateTime, Object> map = new HashMap<>();
        if (statusList == null) {
            int bound = finalDateTimeList.size();
            for (int i = 0; i < bound; i++) {
                if (i < valueList.size()) {
                    DateTime dateTime = finalDateTimeList.get(i);
                    if (dateTime == null) continue;
                    Object o = valueList.get(i);
                    if (map.put(dateTime, o) != null) {
                        logger.error("Duplicate key");
                    }
                }
            }

        } else {
            int bound = finalDateTimeList.size();
            for (int i = 0; i < bound; i++) {
                if (i < statusList.size() && statusList.get(i).equals(OK)) {
                    DateTime dateTime = finalDateTimeList.get(i);
                    if (dateTime == null) continue;
                    if (map.put(dateTime, valueList.get(i)) != null) {
                        logger.error("Duplicate key");
                    }
                }
            }
        }

        /* remove null values */
        return map.entrySet()
                .stream()
                .filter(entry -> entry.getValue() != null)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Override
    public void initialize(JEVisObject parserObject) {

        this.parserObject = parserObject;
        try {
            jsonChannels.addAll(getChannels(parserObject));
        } catch (Exception e) {
            logger.error("Could not initialize parser object", e);
        }

    }

    private static String getSetting(JEVisObject object, String attributeName, String fallback) throws JEVisException {
        JEVisAttribute attribute = object.getAttribute(attributeName);
        return attribute != null && attribute.hasSample()
                ? Objects.toString(attribute.getLatestSample().getValueAsString(), fallback) : fallback;
    }

    @Override
    public void parse(List<InputStream> input, DateTimeZone timezone) {
        readoutWindowConfirmed = false;
        try {
            this.timeZone = timezone;
            String recordFilter = getSetting(parserObject, JC.Parser.JSONParser.a_recordFilter, "");
            if (!recordFilter.trim().isEmpty()) {
                parseFilteredRecords(input, JSONRecordMapping.readFilter(recordFilter));
                return;
            }
            String dateTimePath = parserObject.getAttribute(JC.Parser.JSONParser.a_dateTimePath).hasSample() ?
                    parserObject.getAttribute(JC.Parser.JSONParser.a_dateTimePath).getLatestSample().getValueAsString() :
                    "";
            input.forEach(inputStream -> {
                JSONParser jsonParser = new JSONParser(inputStream);

                jsonChannels.forEach(jsonChannel -> {
                    try {
                        if (!jsonChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATA_POINT_PATH).hasSample())
                            return;

                        String valuePath = jsonChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATA_POINT_PATH).getLatestSample().getValueAsString();

                        String effectiveDateTimePath;
                        if (jsonChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATE_TIME_PATH).hasSample()) {
                            effectiveDateTimePath = jsonChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATE_TIME_PATH).getLatestSample().getValueAsString();
                        } else {
                            StringBuilder newDatePath = new StringBuilder(dateTimePath);
                            if (dateTimePath.contains(".") && valuePath.contains(".")) {
                                String[] splitDate = dateTimePath.split("\\.");
                                String[] splitValue = valuePath.split("\\.");
                                newDatePath = new StringBuilder(splitValue[0]);
                                for (int i = 1; i < splitDate.length; i++) {
                                    String sd = splitDate[i];
                                    newDatePath.append(".").append(sd);
                                }
                            }
                            effectiveDateTimePath = newDatePath.toString();
                        }

                        String effectiveDateTimeFormat = jsonChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATE_TIME_FORMAT).hasSample() ?
                                jsonChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATE_TIME_FORMAT).getLatestSample().getValueAsString() :
                                null;

                        List<DateTime> dateTimes = getDateTimes(effectiveDateTimePath, jsonParser, effectiveDateTimeFormat);
                        List<Result> resultList = getResults(valuePath, jsonParser, dateTimes, jsonChannel);
                        results.addAll(resultList);
                    } catch (Exception e) {
                        logger.error("Could not get results ", e);
                    }
                });
            });
        } catch (Exception e) {
            logger.error("Could not parse object ", e);
        }


    }

    private void parseFilteredRecords(List<InputStream> input, Map<String, List<JsonNode>> filter) {
        List<JsonNode> records = new ArrayList<>();
        List<String> rootFields = filter.keySet().stream()
                .map(path -> path.split("\\.", 2)[0])
                .distinct()
                .collect(Collectors.toList());
        boolean validResponse = !input.isEmpty();
        for (InputStream stream : input) {
            JsonNode root = new JSONParser(stream, true).getRootObject().orElse(null);
            if (root == null || !root.isArray()) {
                logger.warn("Record Filter expects a JSON array at the root");
                validResponse = false;
                continue;
            }
            for (JsonNode record : root) {
                if (!record.isObject() || rootFields.stream().noneMatch(field -> !JSONRecordMapping.field(record, field).isMissingNode())) {
                    validResponse = false;
                } else if (JSONRecordMapping.matches(record, filter)) {
                    records.add(record);
                }
            }
        }
        readoutWindowConfirmed = validResponse && !jsonChannels.isEmpty();
        if (records.isEmpty()) {
            return;
        }

        int previousResultCount = results.size();
        for (JEVisObject channel : jsonChannels) {
            try {
                results.addAll(parseFilteredChannel(channel, records));
            } catch (Exception e) {
                readoutWindowConfirmed = false;
                logger.error("Could not map filtered JSON records for {}", channel, e);
            }
        }
        readoutWindowConfirmed &= results.size() > previousResultCount;
    }

    private List<Result> parseFilteredChannel(JEVisObject channel, List<JsonNode> records) throws IOException, JEVisException {
        String valuePath = getSetting(channel, DataCollectorTypes.Channel.JSONChannel.DATA_POINT_PATH, "");
        if (valuePath.trim().isEmpty()) {
            return Collections.emptyList();
        }
        JSONRecordMapping mapping = JSONRecordMapping.read(
                getSetting(channel, DataCollectorTypes.Channel.JSONChannel.RECORD_MAPPING, ""));
        String defaultDatePath = getSetting(parserObject, JC.Parser.JSONParser.a_dateTimePath, "");
        String datePath = getSetting(channel, DataCollectorTypes.Channel.JSONChannel.DATE_TIME_PATH, defaultDatePath);
        if (datePath.trim().isEmpty()) {
            throw new IllegalArgumentException("Filtered JSON data points require a Date Time Path");
        }
        String defaultDateFormat = getSetting(parserObject, JC.Parser.JSONParser.a_dateTimeFormat, "");
        String dateFormat = getSetting(channel, DataCollectorTypes.Channel.JSONChannel.DATE_TIME_FORMAT, defaultDateFormat);
        String valueFormat = getSetting(channel, DataCollectorTypes.Channel.JSONChannel.VALUE_FORMAT, "String");
        if (mapping.sumAtSameTime && !valueFormat.equals("Double")) {
            throw new IllegalArgumentException("sumAtSameTime requires Double values");
        }
        boolean epochMillis = dateFormat.equalsIgnoreCase("EPOCHMILLISECONDS");
        DateTimeZone sampleZone = mapping.timeZone == null ? timeZone : DateTimeZone.forID(mapping.timeZone);
        DateTimeFormatter formatter = epochMillis ? null : getDateTimeFormatter(dateFormat).withZone(sampleZone);
        String statusPath = getSetting(channel, DataCollectorTypes.Channel.JSONChannel.STATUS_PATH, "");
        String statusOK = getSetting(channel, DataCollectorTypes.Channel.JSONChannel.STAUS_VALUE_OK, "");
        String regex = getSetting(channel, DataCollectorTypes.Channel.JSONChannel.REGEX, "");
        Map<DateTime, Object> values = new HashMap<>();
        for (JsonNode record : records) {
            JsonNode array = mapping.arrayPath == null ? null : JSONRecordMapping.field(record, mapping.arrayPath);
            if (array != null && !array.isArray()) {
                if (!array.isMissingNode() && !array.isNull()) {
                    readoutWindowConfirmed = false;
                }
                continue;
            }
            Iterable<JsonNode> entries = array == null ? Collections.singletonList(record) : array;
            for (JsonNode entry : entries) {
                if (!JSONRecordMapping.matches(entry, mapping.filter)
                        || (!statusPath.isEmpty() && !JSONRecordMapping.field(entry, statusPath).asText().equals(statusOK))) {
                    continue;
                }
                JsonNode valueNode = JSONRecordMapping.field(entry, valuePath);
                JsonNode dateNode = JSONRecordMapping.field(mapping.parentTimestamp ? record : entry, datePath);
                if (!valueNode.isValueNode() || valueNode.isNull() || !dateNode.isValueNode() || dateNode.isNull()) {
                    continue;
                }
                DateTime date = parseDateTime(dateNode.asText(), datePath, dateFormat, formatter, epochMillis, sampleZone);
                Object value = convertValues(regexValues(Collections.singletonList(valueNode), regex), valueFormat).get(0);
                if (date == null || value == null) {
                    readoutWindowConfirmed = false;
                    continue;
                }
                if (mapping.sumAtSameTime) {
                    values.merge(date, value, (first, second) -> (Double) first + (Double) second);
                } else if (values.put(date, value) != null) {
                    logger.error("Duplicate timestamp {} for filtered JSON path {}", date, valuePath);
                }
            }
        }
        return getResults(getTargetValueAttribute(channel), values);
    }

    private List<DateTime> getDateTimes(String dateTimePath, JSONParser jsonParser, String formatOverride) throws JEVisException {
        String dateTimeFormat = formatOverride != null ? formatOverride :
                (parserObject.getAttribute(JC.Parser.JSONParser.a_dateTimeFormat).hasSample() ?
                        parserObject.getAttribute(JC.Parser.JSONParser.a_dateTimeFormat).getLatestSample().getValueAsString() :
                 "");

        return convertDateTime(dateTimePath, jsonParser, dateTimeFormat);
    }

    private List<Result> getResults(String valuePath, JSONParser jsonParser, List<DateTime> finalDateTimes, JEVisObject jsonChannel) throws JEVisException {
        String valueFormat = jsonChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.VALUE_FORMAT).hasSample() ?
                jsonChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.VALUE_FORMAT).getLatestSample().getValueAsString() :
                "String";
        if (!jsonChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATA_POINT_PATH).hasSample())
            return new ArrayList<>();

        List<String> statusValues = getStatusList(jsonParser, jsonChannel);
        String statusOK = getStatusOkCondition(jsonChannel, DataCollectorTypes.Channel.JSONChannel.STAUS_VALUE_OK);
        String regex = getRegex(jsonChannel);
        List<?> values = getValueList(jsonParser, valuePath, regex, valueFormat);
        String targetString = getTargetValueAttribute(jsonChannel);
        Map<DateTime, ?> map = getDateValueMap(finalDateTimes, values, statusValues, statusOK);
        List<Result> resultList = getResults(targetString, map);
        return resultList;
    }

    private List<?> getValueList(JSONParser jsonParser, String valuePath, String regex, String valueFormat) {
        List<JsonNode> valuesJson = jsonParser.parse(valuePath);
        List<String> stringValues = regexValues(valuesJson, regex);
        logger.debug("Value format: {}", valueFormat);
        List<?> values = convertValues(stringValues, valueFormat);
        return values;
    }

    private List<String> regexValues(List<JsonNode> valuesJson, String regexPattern) {
        if (regexPattern == null || regexPattern.isEmpty())
            return valuesJson.stream().map(JsonNode::asText).collect(Collectors.toList());
        Pattern pattern = Pattern.compile(regexPattern);
        List<String> stringValues = valuesJson.stream().map(jsonNode -> {
            Matcher m = pattern.matcher(jsonNode.asText());
            if (m.find()) {
                return m.group();
            } else {
                return null;
            }
        }).collect(Collectors.toList());

        return stringValues;


    }

    private List<?> convertValues(List<String> strings, String valueClass) {
        logger.debug("Converter values {}", strings);
        logger.debug("Converter value class {}", valueClass);

        if (valueClass.equals("Double")) {
            return strings.stream()
                    .map(s -> {
                        try {
                            if (s == null) return null;

                            return Double.valueOf(s);
                        } catch (Exception e) {
                            logger.info("Could not parse {}", s, e);
                            return null;
                        }
                    })
                    //.filter(Objects::nonNull)
                    .collect(Collectors.toList());
        } else if (valueClass.equals("String") || valueClass.isEmpty()) {
            logger.debug("Converter Value String: {}", strings);
            return strings;
        } else if (valueClass.equals("Boolean")) {
            logger.debug("Converter Value Boolean: {}", strings);
            return strings.stream()
                    .map(s -> {
                        try {
                            return Boolean.valueOf(s);
                        } catch (Exception e) {
                            logger.info("Could not parse {}", s, e);
                            return null;
                        }
                    })
                    //.filter(Objects::nonNull)
                    .collect(Collectors.toList());
        }

        return strings;
    }

    private DateTimeFormatter buildFormatter(String pattern) {
        Matcher m = Pattern.compile("^(.*)(\\.S+)$").matcher(pattern);
        if (m.matches()) {
            DateTimeFormatter base = DateTimeFormat.forPattern(m.group(1));
            DateTimeFormatter fraction = DateTimeFormat.forPattern(m.group(2));
            return new DateTimeFormatterBuilder()
                    .append(base.getParser())
                    .appendOptional(fraction.getParser())
                    .toFormatter();
        }
        return DateTimeFormat.forPattern(pattern);
    }

    private DateTimeFormatter getDateTimeFormatter(String format) {
        if (format.isEmpty() || format.equalsIgnoreCase("ISO8601")) {
            return ISODateTimeFormat.dateTimeParser();
        }
        return buildFormatter(format);
    }

    private DateTime parseDateTime(String raw, String path, String format, DateTimeFormatter formatter,
                                   boolean epochMillis, DateTimeZone zone) {
        try {
            return epochMillis ? new DateTime(Long.parseLong(raw), zone) : formatter.parseDateTime(raw);
        } catch (Exception e) {
            logger.warn("Could not parse date/time '{}' with format '{}' (path '{}'), skipping sample", raw, format, path, e);
            return null;
        }
    }

    private List<DateTime> convertDateTime(String dateTimePath, JSONParser jsonParser, String dateTimeFormat) {
        boolean epochMillis = dateTimeFormat.equalsIgnoreCase("EPOCHMILLISECONDS");
        DateTimeFormatter formatter = epochMillis ? null : getDateTimeFormatter(dateTimeFormat);
        List<DateTime> dateTimes = new ArrayList<>();
        for (JsonNode jsonNode : jsonParser.parse(dateTimePath)) {
            dateTimes.add(parseDateTime(jsonNode.asText(), dateTimePath, dateTimeFormat, formatter, epochMillis, timeZone));
        }
        return dateTimes;
    }

    private String getTargetValueAttribute(JEVisObject jsonChannel) throws JEVisException {
        JEVisClass channelClass = jsonChannel.getDataSource().getJEVisClass(DataCollectorTypes.Channel.JSONChannel.NAME);
        JEVisType targetIdType = channelClass.getType(DataCollectorTypes.Channel.JSONChannel.TARGETID);
        String targetString = DatabaseHelper.getObjectAsString(jsonChannel, targetIdType);
        return targetString;
    }

    @Override
    public List<Result> getResult() {
        return results;
    }

    @Override
    public boolean isReadoutWindowConfirmed() {
        return readoutWindowConfirmed;
    }

    @Override
    public ParserReport getReport() {
        return null;
    }

    public List<JEVisObject> getChannels(JEVisObject jeVisObject) {
        List<JEVisObject> channels = new ArrayList<>();
        try {
            JEVisClass channelDirClass = jeVisObject.getDataSource().getJEVisClass(DataCollectorTypes.ChannelDirectory.JSONChannelDirectory.NAME);
            JEVisClass channelClass = jeVisObject.getDataSource().getJEVisClass(DataCollectorTypes.Channel.JSONChannel.NAME);
            jeVisObject.getChildren(channelDirClass, false).forEach(dir -> {
                channels.addAll(getChannels(dir));
            });
            List<JEVisObject> channelsToBeAdded = jeVisObject.getChildren(channelClass, false);
            logger.debug("Added Channels to List {}", channelsToBeAdded);
            channels.addAll(channelsToBeAdded);
        } catch (Exception e) {
            logger.error(e);
        }
        return channels;

    }
}
