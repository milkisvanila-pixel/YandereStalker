package com.yanderestalker.chat;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PhoneAITest {
    @Test void optInAndLocalStub(@TempDir Path config) throws Exception {
        assertTrue(PhoneAI.load(config).isEmpty());
        Files.writeString(config.resolve("yandere-ai.properties"),"enabled=true\napiKey=example-only\ndailyTokenLimit=0\n");
        var bot=PhoneAI.load(config).orElseThrow();
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/chat",exchange -> {
            try(exchange) {
                String body=new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
                if(!body.contains("Привет") || body.contains("example-only")) {
                    exchange.sendResponseHeaders(429,-1);
                    return;
                }
                byte[] bytes="{\"choices\":[{\"message\":{\"content\":\"Я рядом.\"}}]}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200,bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            var url=URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/chat");
            assertEquals("",bot.request(url,"Ошибка","").join());
            assertEquals("Я рядом.",bot.request(url,"Привет","").join());
            bot.remember("Привет","Я рядом.");
            assertEquals("Я рядом.",bot.request(url,"Где ты?","").join());
        } finally { server.stop(0); }
    }
}
