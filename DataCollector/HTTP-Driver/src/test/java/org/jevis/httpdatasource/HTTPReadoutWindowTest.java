package org.jevis.httpdatasource;

import com.sun.net.httpserver.HttpServer;
import org.apache.http.entity.BasicHttpEntity;
import org.apache.http.util.EntityUtils;
import org.jevis.api.*;
import org.jevis.commons.classes.JC;
import org.jevis.commons.driver.DataCollectorTypes;
import org.jevis.commons.driver.Importer;
import org.jevis.commons.driver.Result;
import org.joda.time.DateTime;
import org.joda.time.DateTimeZone;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class HTTPReadoutWindowTest {
    @Test
    void appliesMaximumReadoutToTheUrlAndJsonBody() throws Exception {
        JEVisObject object = mock(JEVisObject.class);
        when(object.getID()).thenReturn(1001L);
        when(object.getDataSource()).thenReturn(mock(JEVisDataSource.class));
        JEVisAttribute parameterConfig = mock(JEVisAttribute.class);
        JEVisSample parameterSample = mock(JEVisSample.class);
        JEVisFile parameterFile = mock(JEVisFile.class);
        when(object.getAttribute(JC.Channel.HTTPChannel.a_ParameterConfig)).thenReturn(parameterConfig);
        when(parameterConfig.getLatestSample()).thenReturn(parameterSample);
        when(parameterSample.getValueAsFile()).thenReturn(parameterFile);
        when(parameterFile.getBytes()).thenReturn(("[{\"Parameter\":\"LAST_TS\",\"format\":\"yyyy-MM-dd'T'HH:mm:ss\",\"Timezone\":\"UTC\"},"
                + "{\"Parameter\":\"CURRENT_TS\",\"format\":\"yyyy-MM-dd'T'HH:mm:ss\",\"Timezone\":\"UTC\"}]")
                .getBytes(StandardCharsets.UTF_8));

        AtomicReference<String> query = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        AtomicInteger status = new AtomicInteger(200);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", exchange -> {
            byte[] token = "test-token".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, token.length);
            exchange.getResponseBody().write(token);
            exchange.close();
        });
        server.createContext("/data", exchange -> {
            query.set(exchange.getRequestURI().getQuery());
            BasicHttpEntity request = new BasicHttpEntity();
            request.setContent(exchange.getRequestBody());
            body.set(EntityUtils.toString(request, StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(status.get(), 2);
            exchange.getResponseBody().write("[]".getBytes(StandardCharsets.UTF_8));
            exchange.close();
        });

        HTTPDataSource source = new HTTPDataSource();
        server.start();
        try {
            String host = "http://127.0.0.1:" + server.getAddress().getPort();
            source.setServerURL(host);
            source.setBearerAuthLoginUrl(host + "/token");
            source.setAuthScheme(HTTPDataSource.AUTH_SCHEME.BEARER);
            source.setConnectionTimeout(5);
            source.setReadTimeout(5);
            source.setDateTimeZone(DateTimeZone.UTC);
            Channel channel = new Channel();
            channel.setChannelObject(object);
            channel.setLastReadout(DateTime.parse("2020-07-01T10:00:00Z").withZone(DateTimeZone.UTC));
            channel.setMaxReadoutSeconds(7200L);
            channel.setPath("data?from=${DF:yyyy-MM-dd'T'HH:mm:ss}&until=${DU:yyyy-MM-dd'T'HH:mm:ss}");
            channel.setGetRequestBody("{\"where\":\"date >= '{LAST_TS}' and date <= '{CURRENT_TS}'\"}");

            source.sendSampleRequest(channel).get(0).close();
            assertEquals("from=2020-07-01T10:00:00&until=2020-07-01T12:00:00", query.get());
            assertEquals("{\"where\":\"date >= '2020-07-01T10:00:00' and date <= '2020-07-01T12:00:00'\"}", body.get());
            assertEquals(channel.getLastReadout().plusHours(2), channel.getNextReadout());
            assertEquals(channel.getNextReadout(), source.getCompletedHistoricalWindowEnd());

            JEVisAttribute chunk = mock(JEVisAttribute.class);
            JEVisSample chunkSample = mock(JEVisSample.class);
            when(object.getAttribute("Chunk Size(s)")).thenReturn(chunk);
            when(chunk.hasSample()).thenReturn(true);
            when(chunk.getLatestSample()).thenReturn(chunkSample);
            when(chunkSample.getValueAsDouble()).thenReturn(1800.0);
            source.sendSampleRequest(channel).get(0).close();
            assertEquals("from=2020-07-01T10:00:00&until=2020-07-01T10:30:00", query.get());
            assertEquals(channel.getLastReadout().plusMinutes(30), channel.getNextReadout());

            channel.setPath("data");
            channel.setGetRequestBody("{\"where\":\"date >= '{LAST_TS}'\"}");
            source.sendSampleRequest(channel).get(0).close();
            assertNull(source.getCompletedHistoricalWindowEnd());

            channel.setGetRequestBody("{\"where\":\"date >= '{LAST_TS}' and date <= '{CURRENT_TS}'\"}");
            status.set(206);
            source.sendSampleRequest(channel).get(0).close();
            assertNull(source.getCompletedHistoricalWindowEnd());

            status.set(200);
            channel.setLastReadout(DateTime.now(DateTimeZone.UTC).minusMinutes(1));
            source.sendSampleRequest(channel).get(0).close();
            assertNull(source.getCompletedHistoricalWindowEnd());
        } finally {
            source.close();
            server.stop(0);
        }
    }

    @Test
    void advancesPastTheLastMeasurementOnlyAfterASuccessfulImport() throws Exception {
        JEVisObject channel = mock(JEVisObject.class);
        JEVisClass channelClass = mock(JEVisClass.class);
        JEVisType lastReadoutType = mock(JEVisType.class);
        JEVisAttribute attribute = mock(JEVisAttribute.class);
        JEVisSample previous = mock(JEVisSample.class);
        JEVisSample next = mock(JEVisSample.class);
        DateTime stored = DateTime.parse("2026-08-03T17:07:57+02:00");
        DateTime measurement = DateTime.parse("2026-08-03T17:07:58+02:00");
        DateTime end = stored.plusHours(24);
        List<Result> results = Collections.singletonList(new Result("1001:Value", 10.0, measurement));
        Importer importer = mock(Importer.class);
        when(channel.getJEVisClass()).thenReturn(channelClass);
        when(channelClass.getType(DataCollectorTypes.Channel.LAST_READOUT)).thenReturn(lastReadoutType);
        when(channel.getAttribute(lastReadoutType)).thenReturn(attribute);
        when(channel.getAttribute(DataCollectorTypes.Channel.LAST_READOUT)).thenReturn(attribute);
        when(attribute.hasSample()).thenReturn(true);
        when(attribute.getLatestSample()).thenReturn(previous);
        when(previous.getValueAsString()).thenReturn(stored.toString());
        when(attribute.buildSample(any(DateTime.class), eq(end.toString()))).thenReturn(next);

        assertFalse(JEVisHTTPDataSource.finishHistoricalReadout(channel, Collections.emptyList(), importer, stored.minusMinutes(1)));
        assertFalse(JEVisHTTPDataSource.finishHistoricalReadout(channel, results, importer, end));
        verify(next, never()).commit();

        when(importer.importResult(results)).thenReturn(measurement);
        assertTrue(JEVisHTTPDataSource.finishHistoricalReadout(channel, results, importer, end));
        verify(next).commit();
    }
}
