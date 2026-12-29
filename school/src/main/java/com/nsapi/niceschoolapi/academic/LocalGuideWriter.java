package com.nsapi.niceschoolapi.academic;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.Semaphore;

/** Optional local paraphrase of a packaged guide. Receives no question, identity, query result or custom article. */
@Component
public class LocalGuideWriter {
    private final String model;
    private final int port;
    private final ObjectMapper json;
    private final Semaphore lane=new Semaphore(1);
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    public LocalGuideWriter(@Value("${school.assistant.model:}") String model,
                            @Value("${school.assistant.port:11434}") int port,ObjectMapper json) {
        this.model=model.trim();this.port=port;this.json=json;
    }

    public boolean enabled() { return !model.isEmpty() && port>0 && port<65536; }

    public Optional<String> summarize(KnowledgeIndex.Guide guide) {
        if (!enabled() || guide.origin()!=null || guide.id().startsWith("rule-") || !lane.tryAcquire())
            return Optional.empty();
        try {
            var payload=Map.of("model",model,"stream",false,"keep_alive","2m","options",Map.of("temperature",0,"num_predict",160),
                    "format",Map.of("type","object","properties",Map.of("summary",Map.of("type","string")),
                            "required",List.of("summary")),
                    "messages",List.of(Map.of("role","system","content","用简体中文把办事指南精简成两句。只保留原文事实，不做审批决定。返回 summary 字符串。"),
                            Map.of("role","user","content",guide.title()+"\n"+guide.text())));
            var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/chat"))
                    .header("Content-Type","application/json").timeout(Duration.ofSeconds(12))
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload))).build();
            var response=client.send(request,HttpResponse.BodyHandlers.ofString());
            if (response.statusCode()!=200 || response.body().length()>25000) return Optional.empty();
            String content=json.readTree(response.body()).at("/message/content").asText();
            String answer=json.readTree(content).path("summary").asText().strip();
            if (answer.isBlank() || answer.length()>300 || answer.contains("://") || answer.contains("已为你")) return Optional.empty();
            return Optional.of(answer);
        } catch (IOException | RuntimeException ignored) {
            return Optional.empty();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } finally {
            lane.release();
        }
    }
}
