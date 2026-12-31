package com.nsapi.niceschoolapi.common.events;

import com.nsapi.niceschoolapi.common.config.MySysUser;
import org.apache.shiro.SecurityUtils;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Invalidation hints only. No names, scores, attendance codes or message content travel on this channel. */
@Configuration(proxyBeanMethods=false)
@EnableWebSocket
public class CampusEvents extends TextWebSocketHandler implements WebSocketConfigurer, HandshakeInterceptor {
    private final Map<String,WebSocketSession> connections=new ConcurrentHashMap<>();
    @Override public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(this,"/ws/campus").addInterceptors(this);
    }
    @Override public boolean beforeHandshake(ServerHttpRequest request,ServerHttpResponse response,WebSocketHandler handler,
                                              Map<String,Object> attributes) {
        if (!SecurityUtils.getSubject().isAuthenticated()) return false;
        attributes.put("login",MySysUser.loginName());
        attributes.put("account",MySysUser.id());
        return true;
    }
    @Override public void afterHandshake(ServerHttpRequest request,ServerHttpResponse response,WebSocketHandler handler,Exception ex) {}
    @Override public void afterConnectionEstablished(WebSocketSession session) {
        connections.put(session.getId(),new ConcurrentWebSocketSessionDecorator(session,2000,8192));
    }
    @Override public void afterConnectionClosed(WebSocketSession session,CloseStatus status) {
        connections.remove(session.getId());
    }
    @Override protected void handleTextMessage(WebSocketSession session,TextMessage message) throws IOException {
        session.close(CloseStatus.NOT_ACCEPTABLE);
    }
    public void publish(Collection<String> logins,String topic) {
        if (connections.isEmpty() || logins.isEmpty()) return;
        var targets=Set.copyOf(logins);
        Runnable deliver=()->connections.values().forEach(session->{
            if (!session.isOpen() || !targets.contains(session.getAttributes().get("login"))) return;
            try { session.sendMessage(new TextMessage(topic)); }
            catch (IOException|RuntimeException ex) {
                connections.remove(session.getId());
                try {session.close();} catch(IOException ignored) { }
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { deliver.run(); }
            });
        else deliver.run();
    }
}
