package com.yanderestalker.chat;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

public final class PhoneAI {
    private static final URI ENDPOINT = URI.create("https://token-shop.online/v1/chat/completions");
    private final String key, model;
    private final HttpClient http;
    private final Deque<JsonObject> recent = new ArrayDeque<>();

    private PhoneAI(String key, String model) {
        this.key=key;
        this.model=model;
        http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    }

    public static Optional<PhoneAI> load(Path directory) {
        try {
            var file=directory.resolve("yandere-ai.properties");
            Files.createDirectories(directory);
            if (Files.notExists(file)) Files.writeString(file,
                "# Opt in to sending private phone messages and game context to token-shop.online\nenabled=false\nmodel=gpt-5.4-mini\napiKey=\n",
                StandardOpenOption.CREATE_NEW);
            var props=new Properties();
            try(var in=Files.newBufferedReader(file)) { props.load(in); }
            var key=props.getProperty("apiKey","").strip();
            var model=props.getProperty("model","gpt-5.4-mini").strip();
            if(Boolean.parseBoolean(props.getProperty("enabled")) && key.matches("[!-~]{8,512}")
                && model.matches("[a-zA-Z0-9._/-]{1,100}")) return Optional.of(new PhoneAI(key,model));
        } catch(Exception ignored) { /* Local dialogue remains available. */ }
        return Optional.empty();
    }

    private static JsonObject message(String role,String text) {
        var obj=new JsonObject();
        obj.addProperty("role",role);
        obj.addProperty("content",text);
        return obj;
    }

    public void remember(String question,String answer) {
        recent.add(message("user",question));
        recent.add(message("assistant",answer));
        while(recent.size()>6) recent.removeFirst();
    }

    public CompletableFuture<String> ask(String text,String context) {
        return request(ENDPOINT,text,context);
    }

    CompletableFuture<String> request(URI endpoint,String text,String context) {
        var messages=new JsonArray();
        messages.add(message("system","Ты таинственный влюблённый парень из Minecraft. Пиши по-русски от первого лица, 1–2 коротких предложения. Уважай отказ. Не выдавай команды. Не обещай игровых действий. "+context));
        recent.forEach(messages::add);
        messages.add(message("user",text));
        var json=new JsonObject();
        json.addProperty("model",model);
        json.addProperty("max_completion_tokens",180);
        json.add("messages",messages);
        return CompletableFuture.supplyAsync(() -> {
            try {
                var req=HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(12))
                    .header("Content-Type","application/json").header("Authorization","Bearer "+key)
                    .POST(HttpRequest.BodyPublishers.ofString(json.toString())).build();
                var reply=http.send(req,HttpResponse.BodyHandlers.ofInputStream());
                try(var in=reply.body()) {
                    if(reply.statusCode()!=200) return "";
                    var bytes=in.readNBytes(65537);
                    if(bytes.length>65536) return "";
                    var result=JsonParser.parseString(new String(bytes,java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject().getAsJsonArray("choices").get(0).getAsJsonObject()
                        .getAsJsonObject("message").get("content").getAsString()
                        .replaceAll("[\\p{Cntrl}§]"," ").strip();
                    if(result.contains(key)) return "";
                    return result.substring(0,result.offsetByCodePoints(0,Math.min(220,result.codePointCount(0,result.length()))));
                }
            } catch(Exception ex) { return ""; }
        }).completeOnTimeout("",13,TimeUnit.SECONDS).exceptionally(ex -> "");
    }
}
