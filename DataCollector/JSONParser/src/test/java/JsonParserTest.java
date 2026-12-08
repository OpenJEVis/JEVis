import org.jevis.api.*;
import org.jevis.commons.DatabaseHelper;
import org.jevis.commons.classes.JC;
import org.jevis.commons.driver.DataCollectorTypes;
import org.jevis.commons.driver.Result;
import org.jevis.jsonparser.JEVisJSONParser;
import org.joda.time.DateTime;
import org.joda.time.DateTimeZone;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;
import org.mockito.Spy;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

public class JsonParserTest {

    @Spy
    JEVisJSONParser jsonParser = new JEVisJSONParser();

    @Mock
    JEVisObject parserJEVisObject;

    @Mock
    JEVisAttribute a_dateTimePath;

    @Mock
    JEVisObject jevisObejctChannel;
    @Mock
    JEVisAttribute a_dataPointPath;
    @Mock
    JEVisAttribute a_dateTimeFormat;
    @Mock
    JEVisAttribute a_valueFormat;
    @Mock
    JEVisAttribute a_statusOk;
    @Mock
    JEVisAttribute a_stausPath;
    @Mock
    JEVisAttribute a_channelDateTimePath;
    @Mock
    JEVisAttribute a_channelDateTimeFormat;

    @Mock
    JEVisSample date_timeSample;
    @Mock
    JEVisSample dateTimeFormatSample;

    @Mock
    JEVisSample dataPointPathSample;

    @Mock
    JEVisSample valueFormatSample;

    @Mock
    JEVisDataSource jeVisDataSource;

    @Mock
    JEVisClass channelClass;

    @Mock
    JEVisType targetIdType;

    @Mock
    JEVisObject jevisObjectChannel2;
    @Mock
    JEVisAttribute a_dataPointPath2;
    @Mock
    JEVisAttribute a_valueFormat2;
    @Mock
    JEVisAttribute a_statusOk2;
    @Mock
    JEVisAttribute a_stausPath2;
    @Mock
    JEVisAttribute a_channelDateTimePath2;
    @Mock
    JEVisAttribute a_channelDateTimeFormat2;
    @Mock
    JEVisSample dataPointPathSample2;
    @Mock
    JEVisSample valueFormatSample2;
    @Mock
    JEVisSample channelDateTimePathSample2;
    @Mock
    JEVisSample channelDateTimeFormatSample2;

    @Spy
    DatabaseHelper databaseHelper;

    @BeforeAll
    public static void initStaticMock() throws JEVisException {
    mockStatic(DatabaseHelper.class);
    when(DatabaseHelper.getObjectAsString(Mockito.any(JEVisObject.class), Mockito.any(JEVisType.class))).thenReturn("test");
    }

    @Test
    void matchesRecipeDiameterOnlyForTheConfiguredPress() throws JEVisException {
        setting(parserJEVisObject, JC.Parser.JSONParser.a_recordFilter,
                "{\"press no\":[2],\"recipe.pressing parameters\":[{\"pressing no\":2,\"hole diameter\":3.2}]}");
        setting(parserJEVisObject, JC.Parser.JSONParser.a_dateTimeFormat, "ISO8601");
        setting(jevisObejctChannel, DataCollectorTypes.Channel.JSONChannel.DATA_POINT_PATH, "value");
        setting(jevisObejctChannel, DataCollectorTypes.Channel.JSONChannel.DATE_TIME_PATH, "end");
        when(DatabaseHelper.getObjectAsString(jevisObejctChannel, targetIdType)).thenReturn("1001:Value");
        String input = "["
                + "{\"press no\":\"2\",\"matrice\":null,\"end\":\"2020-07-01T10:00:00Z\",\"value\":10,"
                + "\"recipe\":{\"pressing parameters\":[{\"pressing no\":1,\"hole diameter\":2.2},"
                + "{\"pressing no\":2,\"hole diameter\":3.200}]}},"
                + "{\"press no\":2,\"end\":\"2020-07-01T11:00:00Z\",\"value\":20,"
                + "\"recipe\":{\"pressing parameters\":[{\"pressing no\":1,\"hole diameter\":3.2},"
                + "{\"pressing no\":2,\"hole diameter\":2.2}]}},"
                + "{\"press no\":1,\"end\":\"2020-07-01T12:00:00Z\",\"value\":30,"
                + "\"recipe\":{\"pressing parameters\":[{\"pressing no\":2,\"hole diameter\":3.2}]}}]";

        jsonParser.initialize(parserJEVisObject);
        jsonParser.parse(Collections.singletonList(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8))),
                DateTimeZone.UTC);

        assertEquals(Collections.singletonMap(millis("2020-07-01T10:00:00Z"), 10.0),
                samplesFor(jsonParser.getResult(), "1001:Value"));
        assertTrue(jsonParser.isReadoutWindowConfirmed());
    }

    @Test
    void confirmsSuccessfullyParsedWindowsEvenWithNoMatchingRecords() throws JEVisException {
        setting(parserJEVisObject, JC.Parser.JSONParser.a_recordFilter, "{\"press no\":[1]}");
        jsonParser.initialize(parserJEVisObject);

        parseReadout("[{\"press no\":2}]");
        assertTrue(jsonParser.isReadoutWindowConfirmed());
        parseReadout("[]");
        assertTrue(jsonParser.isReadoutWindowConfirmed());
        parseReadout("[] {}");
        assertFalse(jsonParser.isReadoutWindowConfirmed());
        parseReadout("[{\"error\":\"test\"}]");
        assertFalse(jsonParser.isReadoutWindowConfirmed());
        parseReadout("{\"error\":\"test\"}");
        assertFalse(jsonParser.isReadoutWindowConfirmed());
    }

    @Test
    void excludesNumericDiametersForTheMatchingRecipeEntry() throws JEVisException {
        parseDiameterRecords("{\"notIn\":[2.2,3.2]}",
                "{\"pressing no\":1,\"hole diameter\":2.200},{\"pressing no\":2,\"hole diameter\":4.0}",
                "{\"pressing no\":1,\"hole diameter\":\"3.200\"}",
                "{\"pressing no\":1,\"hole diameter\":4.0}",
                "{\"pressing no\":1,\"hole diameter\":\"4.20\"}",
                "{\"pressing no\":1,\"hole diameter\":null}",
                "{\"pressing no\":1}",
                "{\"pressing no\":1,\"hole diameter\":\"unknown\"}",
                "{\"pressing no\":2,\"hole diameter\":4.0}");

        assertEquals(Arrays.asList(3.0, 4.0), matchingMeasurements());
    }

    @Test
    void combinesMembershipAndRangeConditions() throws JEVisException {
        parseDiameterRecords("{\"in\":[2.5,3.0,4.0,5.0],\"gt\":2.5,\"lte\":4.0}",
                "{\"pressing no\":1,\"hole diameter\":2.5}",
                "{\"pressing no\":1,\"hole diameter\":3.0}",
                "{\"pressing no\":1,\"hole diameter\":3.5}",
                "{\"pressing no\":1,\"hole diameter\":4.0}",
                "{\"pressing no\":1,\"hole diameter\":5.0}");

        assertEquals(Arrays.asList(2.0, 4.0), matchingMeasurements());
    }

    @Test
    void includesTheLowerBoundaryAndExcludesTheUpperBoundary() throws JEVisException {
        parseDiameterRecords("{\"gte\":2.5,\"lt\":4.0}",
                "{\"pressing no\":1,\"hole diameter\":2.0}",
                "{\"pressing no\":1,\"hole diameter\":2.5}",
                "{\"pressing no\":1,\"hole diameter\":4.0}");

        assertEquals(Collections.singletonList(2.0), matchingMeasurements());
    }

    private void parseDiameterRecords(String conditions, String... recipeEntries) throws JEVisException {
        setting(parserJEVisObject, JC.Parser.JSONParser.a_recordFilter,
                "{\"press no\":[1],\"recipe.pressing parameters\":[{\"pressing no\":1,\"hole diameter\":" + conditions + "}]}");
        setting(parserJEVisObject, JC.Parser.JSONParser.a_dateTimeFormat, "ISO8601");
        setting(jevisObejctChannel, DataCollectorTypes.Channel.JSONChannel.DATA_POINT_PATH, "value");
        setting(jevisObejctChannel, DataCollectorTypes.Channel.JSONChannel.DATE_TIME_PATH, "end");
        when(DatabaseHelper.getObjectAsString(jevisObejctChannel, targetIdType)).thenReturn("1001:Value");
        List<String> records = new ArrayList<>();
        for (int i = 0; i < recipeEntries.length; i++) {
            records.add("{\"press no\":1,\"end\":\"2020-07-01T10:00:0" + i + "Z\",\"value\":" + (i + 1)
                    + ",\"recipe\":{\"pressing parameters\":[" + recipeEntries[i] + "]}}");
        }
        jsonParser.initialize(parserJEVisObject);
        parseReadout("[" + String.join(",", records) + "]");
    }

    private List<Double> matchingMeasurements() {
        return jsonParser.getResult().stream().map(result -> (Double) result.getValue()).sorted().collect(Collectors.toList());
    }

    private void parseReadout(String input) {
        jsonParser.parse(Collections.singletonList(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8))),
                DateTimeZone.UTC);
    }

    private static void setting(JEVisObject object, String name, String value) throws JEVisException {
        JEVisAttribute attribute = Mockito.mock(JEVisAttribute.class);
        JEVisSample sample = Mockito.mock(JEVisSample.class);
        when(object.getAttribute(name)).thenReturn(attribute);
        when(attribute.hasSample()).thenReturn(true);
        when(attribute.getLatestSample()).thenReturn(sample);
        when(sample.getValueAsString()).thenReturn(value);
    }

    private static long millis(String timestamp) {
        return DateTime.parse(timestamp).getMillis();
    }

    private static Map<Long, Double> samplesFor(List<Result> results, String target) {
        return results.stream().filter(result -> target.equals(result.getTargetStr()))
                .collect(Collectors.toMap(result -> result.getDate().getMillis(), result -> (Double) result.getValue()));
    }

    @BeforeEach

    public void initMockParserObject() throws JEVisException {
        MockitoAnnotations.initMocks(this);
        Mockito.when(parserJEVisObject.getAttribute(JC.Parser.JSONParser.a_dateTimePath)).thenReturn(a_dateTimePath);
        Mockito.when(a_dateTimePath.hasSample()).thenReturn(true);
        Mockito.when(a_dateTimePath.getLatestSample()).thenReturn(date_timeSample);


        Mockito.when(parserJEVisObject.getAttribute(JC.Parser.JSONParser.a_dateTimeFormat)).thenReturn(a_dateTimeFormat);
        Mockito.when(a_dateTimeFormat.hasSample()).thenReturn(true);
        Mockito.when(a_dateTimeFormat.getLatestSample()).thenReturn(dateTimeFormatSample);


        List<JEVisObject> channels = new ArrayList<>();
        channels.add(jevisObejctChannel);

        Mockito.doReturn(channels).when(jsonParser).getChannels(parserJEVisObject);


        Mockito.when(jevisObejctChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.STATUS_PATH)).thenReturn(a_stausPath);
        Mockito.when(jevisObejctChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATA_POINT_PATH)).thenReturn(a_dataPointPath);
        Mockito.when(jevisObejctChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.VALUE_FORMAT)).thenReturn(a_valueFormat);
        Mockito.when(jevisObejctChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.STAUS_VALUE_OK)).thenReturn(a_statusOk);
        Mockito.when(jevisObejctChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATE_TIME_PATH)).thenReturn(a_channelDateTimePath);
        Mockito.when(jevisObejctChannel.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATE_TIME_FORMAT)).thenReturn(a_channelDateTimeFormat);

        Mockito.when(a_stausPath.hasSample()).thenReturn(false);
        Mockito.when(a_dataPointPath.hasSample()).thenReturn(true);
        Mockito.when(a_valueFormat.hasSample()).thenReturn(true);
        Mockito.when(a_statusOk.hasSample()).thenReturn(false);
        Mockito.when(a_channelDateTimePath.hasSample()).thenReturn(false);
        Mockito.when(a_channelDateTimeFormat.hasSample()).thenReturn(false);

        Mockito.when(a_dataPointPath.getLatestSample()).thenReturn(dataPointPathSample);

        Mockito.when(a_valueFormat.getLatestSample()).thenReturn(valueFormatSample);
        Mockito.when(valueFormatSample.getValueAsString()).thenReturn("Double");

        Mockito.when(jevisObejctChannel.getDataSource()).thenReturn(jeVisDataSource);
        Mockito.when(jeVisDataSource.getJEVisClass(DataCollectorTypes.Channel.JSONChannel.NAME)).thenReturn(channelClass);
        Mockito.when(channelClass.getType(DataCollectorTypes.Channel.JSONChannel.TARGETID)).thenReturn(targetIdType);






    }

    @Test
    void filtersRecordsAndKeepsValuesWithTheirTimestamps() throws JEVisException, IOException {
        JEVisObject quantity = jevisObejctChannel;
        JEVisObject power = jevisObjectChannel2;
        Mockito.doReturn(Arrays.asList(quantity, power)).when(jsonParser).getChannels(parserJEVisObject);
        setting(parserJEVisObject, JC.Parser.JSONParser.a_recordFilter,
                "{\"press no\":[1],\"matrice.hole diameter\":[2.2,3.2]}");
        setting(parserJEVisObject, JC.Parser.JSONParser.a_dateTimeFormat, "ISO8601");
        setting(quantity, DataCollectorTypes.Channel.JSONChannel.DATA_POINT_PATH, "access (kg)");
        setting(quantity, DataCollectorTypes.Channel.JSONChannel.DATE_TIME_PATH, "end");
        setting(quantity, DataCollectorTypes.Channel.JSONChannel.RECORD_MAPPING,
                "{\"arrayPath\":\"target cells\",\"sumAtSameTime\":true,\"timeZone\":\"Europe/Berlin\"}");
        setting(power, DataCollectorTypes.Channel.JSONChannel.DATA_POINT_PATH, "power consumption kwh");
        setting(power, DataCollectorTypes.Channel.JSONChannel.DATE_TIME_PATH, "press end");
        setting(power, DataCollectorTypes.Channel.JSONChannel.VALUE_FORMAT, "Double");
        setting(power, DataCollectorTypes.Channel.JSONChannel.RECORD_MAPPING,
                "{\"arrayPath\":\"power consumption\",\"filter\":{\"press\":[1]},\"parentTimestamp\":true,\"sumAtSameTime\":true,\"timeZone\":\"Europe/Berlin\"}");
        when(power.getDataSource()).thenReturn(jeVisDataSource);
        when(DatabaseHelper.getObjectAsString(quantity, targetIdType)).thenReturn("1001:Value");
        when(DatabaseHelper.getObjectAsString(power, targetIdType)).thenReturn("1002:Value");

        jsonParser.initialize(parserJEVisObject);
        try (InputStream input = getClass().getResourceAsStream("/record-filter.json")) {
            jsonParser.parse(Collections.singletonList(input), DateTimeZone.UTC);
        }

        List<Result> results = jsonParser.getResult();
        assertEquals(5, results.size());
        Map<Long, Double> quantities = samplesFor(results, "1001:Value");
        assertEquals(3, quantities.size());
        assertEquals(Double.valueOf(10), quantities.get(millis("2020-07-01T08:01:00Z")));
        assertEquals(Double.valueOf(15), quantities.get(millis("2020-07-01T08:03:00Z")));
        assertEquals(Double.valueOf(42), quantities.get(millis("2020-07-01T13:01:00.123Z")));
        Map<Long, Double> powerReadings = samplesFor(results, "1002:Value");
        assertEquals(2, powerReadings.size());
        assertEquals(Double.valueOf(25), powerReadings.get(millis("2020-07-01T08:00:00Z")));
        assertEquals(Double.valueOf(31), powerReadings.get(millis("2020-07-01T12:00:00Z")));
    }

// TODO fix timezone problem
//    @Test
//    void jsonResultSizeTest1_should100() {
//        try {
//            Mockito.when(date_timeSample.getValueAsString()).thenReturn("date_time");
//            Mockito.when(dateTimeFormatSample.getValueAsString()).thenReturn("yyyy-MM-dd HH:mm:ss");
//            Mockito.when(dataPointPathSample.getValueAsString()).thenReturn("value");
//
//            jsonParser.initialize(parserJEVisObject);
//            InputStream inputStream = new FileInputStream(new File("src/test/resources/test.json"));
//            List<InputStream> inputStreams = new ArrayList<>();
//            inputStreams.add(inputStream);
//            jsonParser.parse(inputStreams, DateTimeZone.UTC);
//
//            assertEquals(1000, jsonParser.getResult().size());
//        } catch (Exception e) {
//            e.printStackTrace();
//        }
//
//
//    }

    @Test
    void jsonResultSizeTest2_should383() {
        try {
            Mockito.when(date_timeSample.getValueAsString()).thenReturn("5344.data.ts");
            Mockito.when(dataPointPathSample.getValueAsString()).thenReturn("5344.data.v");
            Mockito.when(dateTimeFormatSample.getValueAsString()).thenReturn("yyyy-MM-dd'T'HH:mm:ss.SSSZ");

            jsonParser.initialize(parserJEVisObject);
            InputStream inputStream = new FileInputStream(new File("src/test/resources/test2.json"));
            List<InputStream> inputStreams = new ArrayList<>();
            inputStreams.add(inputStream);
            jsonParser.parse(inputStreams, DateTimeZone.UTC);

            assertEquals(383, jsonParser.getResult().size());
        } catch (Exception e) {
            e.printStackTrace();
        }


    }

    @Test
    void jsonResultSizeTest3_should383() throws JEVisException, FileNotFoundException {
        try {
            Mockito.when(date_timeSample.getValueAsString()).thenReturn("timestamp");
            Mockito.when(dataPointPathSample.getValueAsString()).thenReturn("value");
            Mockito.when(dateTimeFormatSample.getValueAsString()).thenReturn("yyyy-MM-dd'T'HH:mm:ss.SSSZ");

            jsonParser.initialize(parserJEVisObject);
            InputStream inputStream = new FileInputStream(new File("src/test/resources/test3.json"));
            List<InputStream> inputStreams = new ArrayList<>();
            inputStreams.add(inputStream);
            jsonParser.parse(inputStreams, DateTimeZone.UTC);

            assertEquals(383, jsonParser.getResult().size());

        } catch (Exception e) {
            e.printStackTrace();
        }

    }

    @Test
    void JsonResult_hasResultAtDateBetween() {
        try {
        Mockito.when(date_timeSample.getValueAsString()).thenReturn("timestamp");
        Mockito.when(dataPointPathSample.getValueAsString()).thenReturn("value");
        Mockito.when(dateTimeFormatSample.getValueAsString()).thenReturn("yyyy-MM-dd'T'HH:mm:ss.SSSZ");

        jsonParser.initialize(parserJEVisObject);
        InputStream inputStream = new FileInputStream(new File("src/test/resources/test3.json"));
        List<InputStream> inputStreams = new ArrayList<>();
        inputStreams.add(inputStream);
        jsonParser.parse(inputStreams, DateTimeZone.UTC);

            DateTime start = new DateTime(2023, 1, 1, 1, 00, DateTimeZone.forOffsetHours(1));
            DateTime end = new DateTime(2023, 01, 05, 1, 00, DateTimeZone.forOffsetHours(1));

            assertEquals(383, jsonParser.getResult().stream().map(result -> result.getDate()).filter(dateTime -> dateTime.isAfter(start) && dateTime.isBefore(end)).count());


        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    @Test
    void JsonResult_hasValue_1_83() {


        try {
            Mockito.when(date_timeSample.getValueAsString()).thenReturn("timestamp");
            Mockito.when(dataPointPathSample.getValueAsString()).thenReturn("value");
            Mockito.when(dateTimeFormatSample.getValueAsString()).thenReturn("yyyy-MM-dd'T'HH:mm:ss.SSSZ");

            jsonParser.initialize(parserJEVisObject);
            InputStream inputStream = new FileInputStream(new File("src/test/resources/test3.json"));
            List<InputStream> inputStreams = new ArrayList<>();
            inputStreams.add(inputStream);
            jsonParser.parse(inputStreams, DateTimeZone.UTC);
            assertTrue(jsonParser.getResult().stream().map(result -> result.getValue()).collect(Collectors.toList()).contains(1.1833333333333376));


        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    @Test
    void JsonResult_hasValue_1_41() {


        try {
            Mockito.when(date_timeSample.getValueAsString()).thenReturn("timestamp");
            Mockito.when(dataPointPathSample.getValueAsString()).thenReturn("value");
            Mockito.when(dateTimeFormatSample.getValueAsString()).thenReturn("yyyy-MM-dd'T'HH:mm:ss.SSSZ");

            jsonParser.initialize(parserJEVisObject);
            InputStream inputStream = new FileInputStream(new File("src/test/resources/test3.json"));
            List<InputStream> inputStreams = new ArrayList<>();
            inputStreams.add(inputStream);
            jsonParser.parse(inputStreams, DateTimeZone.UTC);

            assertTrue(jsonParser.getResult().stream().map(result -> result.getValue()).collect(Collectors.toList()).contains(1.41013888888889));


        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    @Test
    void JsonResult_hasValue_1_00() {


        try {
            Mockito.when(date_timeSample.getValueAsString()).thenReturn("timestamp");
            Mockito.when(dataPointPathSample.getValueAsString()).thenReturn("value");
            Mockito.when(dateTimeFormatSample.getValueAsString()).thenReturn("yyyy-MM-dd'T'HH:mm:ss.SSSZ");

            jsonParser.initialize(parserJEVisObject);
            InputStream inputStream = new FileInputStream(new File("src/test/resources/test3.json"));
            List<InputStream> inputStreams = new ArrayList<>();
            inputStreams.add(inputStream);
            jsonParser.parse(inputStreams, DateTimeZone.UTC);

            assertTrue(jsonParser.getResult().stream().map(result -> result.getValue()).collect(Collectors.toList()).contains(1.0097222222222224));


        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    @Test
    void JsonResult_hasValue_0_25() {


        try {
            Mockito.when(date_timeSample.getValueAsString()).thenReturn("timestamp");
            Mockito.when(dataPointPathSample.getValueAsString()).thenReturn("value");
            Mockito.when(dateTimeFormatSample.getValueAsString()).thenReturn("yyyy-MM-dd'T'HH:mm:ss.SSSZ");

            jsonParser.initialize(parserJEVisObject);
            InputStream inputStream = new FileInputStream(new File("src/test/resources/test3.json"));
            List<InputStream> inputStreams = new ArrayList<>();
            inputStreams.add(inputStream);
            jsonParser.parse(inputStreams, DateTimeZone.UTC);


            assertTrue(jsonParser.getResult().stream().map(result -> result.getValue()).collect(Collectors.toList()).contains(0.25));


        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    @Test
    void JsonResult_hasValue_1_07() {


        try {
            Mockito.when(date_timeSample.getValueAsString()).thenReturn("timestamp");
            Mockito.when(dataPointPathSample.getValueAsString()).thenReturn("value");
            Mockito.when(dateTimeFormatSample.getValueAsString()).thenReturn("yyyy-MM-dd'T'HH:mm:ss.SSSZ");

            jsonParser.initialize(parserJEVisObject);
            InputStream inputStream = new FileInputStream(new File("src/test/resources/test3.json"));
            List<InputStream> inputStreams = new ArrayList<>();
            inputStreams.add(inputStream);
            jsonParser.parse(inputStreams, DateTimeZone.UTC);


            assertTrue(jsonParser.getResult().stream().map(result -> result.getValue()).collect(Collectors.toList()).contains(1.0733333333333326));

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Test
    void jsonResult_twoChannels_secondUsesOwnDateTimePathOverride() {
        try {
            // global/parser-level date time path matches channel 1's structure (channel 1 relies on the legacy splice fallback)
            Mockito.when(date_timeSample.getValueAsString()).thenReturn("target cells.access (kg).date");
            Mockito.when(dataPointPathSample.getValueAsString()).thenReturn("target cells.access (kg).value");
            Mockito.when(dateTimeFormatSample.getValueAsString()).thenReturn("yyyy-MM-dd'T'HH:mm:ss.SSS");

            // channel 2 lives under a differently-shaped branch: the legacy splice would produce
            // "power consumption.access (kg).date", which doesn't exist - it needs its own override.
            Mockito.when(jevisObjectChannel2.getAttribute(DataCollectorTypes.Channel.JSONChannel.STATUS_PATH)).thenReturn(a_stausPath2);
            Mockito.when(jevisObjectChannel2.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATA_POINT_PATH)).thenReturn(a_dataPointPath2);
            Mockito.when(jevisObjectChannel2.getAttribute(DataCollectorTypes.Channel.JSONChannel.VALUE_FORMAT)).thenReturn(a_valueFormat2);
            Mockito.when(jevisObjectChannel2.getAttribute(DataCollectorTypes.Channel.JSONChannel.STAUS_VALUE_OK)).thenReturn(a_statusOk2);
            Mockito.when(jevisObjectChannel2.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATE_TIME_PATH)).thenReturn(a_channelDateTimePath2);
            Mockito.when(jevisObjectChannel2.getAttribute(DataCollectorTypes.Channel.JSONChannel.DATE_TIME_FORMAT)).thenReturn(a_channelDateTimeFormat2);

            Mockito.when(a_stausPath2.hasSample()).thenReturn(false);
            Mockito.when(a_statusOk2.hasSample()).thenReturn(false);

            Mockito.when(a_dataPointPath2.hasSample()).thenReturn(true);
            Mockito.when(a_dataPointPath2.getLatestSample()).thenReturn(dataPointPathSample2);
            Mockito.when(dataPointPathSample2.getValueAsString()).thenReturn("power consumption.power consumption kWh.reading");

            Mockito.when(a_valueFormat2.hasSample()).thenReturn(true);
            Mockito.when(a_valueFormat2.getLatestSample()).thenReturn(valueFormatSample2);
            Mockito.when(valueFormatSample2.getValueAsString()).thenReturn("Double");

            Mockito.when(a_channelDateTimePath2.hasSample()).thenReturn(true);
            Mockito.when(a_channelDateTimePath2.getLatestSample()).thenReturn(channelDateTimePathSample2);
            Mockito.when(channelDateTimePathSample2.getValueAsString()).thenReturn("power consumption.power consumption kWh.timestamp");

            Mockito.when(a_channelDateTimeFormat2.hasSample()).thenReturn(true);
            Mockito.when(a_channelDateTimeFormat2.getLatestSample()).thenReturn(channelDateTimeFormatSample2);
            Mockito.when(channelDateTimeFormatSample2.getValueAsString()).thenReturn("yyyy-MM-dd'T'HH:mm:ss.SSS");

            Mockito.when(jevisObjectChannel2.getDataSource()).thenReturn(jeVisDataSource);

            List<JEVisObject> channels = new ArrayList<>();
            channels.add(jevisObejctChannel);
            channels.add(jevisObjectChannel2);
            Mockito.when(jsonParser.getChannels(parserJEVisObject)).thenReturn(channels);

            jsonParser.initialize(parserJEVisObject);
            InputStream inputStream = new FileInputStream(new File("src/test/resources/test4.json"));
            List<InputStream> inputStreams = new ArrayList<>();
            inputStreams.add(inputStream);
            jsonParser.parse(inputStreams, DateTimeZone.UTC);

            // channel 1: 2 samples via the legacy splice fallback, channel 2: 3 samples via its own override - both must import
            assertEquals(5, jsonParser.getResult().size());
            List<Object> values = jsonParser.getResult().stream().map(result -> result.getValue()).collect(Collectors.toList());
            assertTrue(values.contains(10.0) && values.contains(12.0));
            assertTrue(values.contains(100.0) && values.contains(110.0) && values.contains(120.0));

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}
