package com.nsapi.niceschoolapi.academic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.Test;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

public class LocalGuideWriterTest {
    @Test public void localAdapterOnlyReceivesPackagedGuidanceAndFailsClosed() throws Exception {
        var json=new ObjectMapper();
        var body=new AtomicReference<String>();
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/api/chat",exchange->{
            body.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
            var result=json.writeValueAsBytes(java.util.Map.of("message",java.util.Map.of("content",
                    json.writeValueAsString(java.util.Map.of("summary","请在学籍与审批中提交申请。")))));
            exchange.sendResponseHeaders(200,result.length);
            try (var os=exchange.getResponseBody()) { os.write(result); }
        });
        var writer=new LocalGuideWriter("test-model",server.getAddress().getPort(),json);
        var builtin=new KnowledgeIndex.Guide("request","student","转专业","教学","学籍与审批","/home/requests",null);
        try {
            server.start();
            assertTrue(writer.summarize(new KnowledgeIndex.Guide("rule-3","all","校内","查询","内部资料",null,"校内")).isEmpty());
            assertNull(body.get());
            assertEquals("请在学籍与审批中提交申请。",writer.summarize(builtin).orElseThrow());
            assertFalse(json.readTree(body.get()).path("stream").asBoolean());
            assertEquals("转专业\n学籍与审批",json.readTree(body.get()).at("/messages/1/content").asText());
        } finally { server.stop(0); }
        assertTrue(writer.summarize(builtin).isEmpty());
        assertTrue(new LocalGuideWriter("",11434,json).summarize(builtin).isEmpty());
    }
}
