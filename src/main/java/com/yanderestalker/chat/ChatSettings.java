package com.yanderestalker.chat;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** Local settings. The UI never reads the stored credential into a widget. */
public final class ChatSettings {
    private static final String DEFAULT_URL="https://token-shop.online/v1";
    public String url,model;
    public boolean enabled,chat,initiative,context,hasKey;
    private static Path file(Path directory) { return directory.resolve("yandere-ai.properties"); }
    private static Properties read(Path directory) throws IOException {
        var p=new Properties();
        if(Files.exists(file(directory))) try(var in=Files.newBufferedReader(file(directory))) { p.load(in); }
        return p;
    }
    public static ChatSettings load(Path directory) throws IOException {
        var p=read(directory);
        var s=new ChatSettings();
        s.url=p.getProperty("baseUrl",DEFAULT_URL);
        s.model=p.getProperty("model","deepseek-v4-flash");
        s.hasKey=!p.getProperty("apiKey","").isBlank();
        s.enabled=Boolean.parseBoolean(p.getProperty("enabled"));
        s.chat=Boolean.parseBoolean(p.getProperty("addressedChat"));
        s.initiative=Boolean.parseBoolean(p.getProperty("initiative"));
        s.context=Boolean.parseBoolean(p.getProperty("worldContext"));
        return s;
    }

    private Properties prepare(Path directory,String replacement) throws IOException {
        var p=read(directory);
        url=url.strip().replaceAll("/+$","");
        model=model.strip();
        if(!url.equals(p.getProperty("baseUrl",DEFAULT_URL).strip().replaceAll("/+$","")) && replacement.isEmpty()
            && !p.getProperty("apiKey","").isBlank()) throw new IllegalArgumentException("Для нового адреса вставь ключ заново");
        if(!replacement.isEmpty()) p.setProperty("apiKey",replacement);
        p.setProperty("baseUrl",url);
        p.setProperty("model",model);
        p.setProperty("enabled",Boolean.toString(enabled));
        p.setProperty("addressedChat",Boolean.toString(chat));
        p.setProperty("initiative",Boolean.toString(initiative));
        p.setProperty("worldContext",Boolean.toString(context));
        return p;
    }
    public PhoneAI probe(Path directory,String replacement) throws IOException {
        var p=prepare(directory,replacement);
        p.setProperty("worldContext","false");
        p.setProperty("initiative","false");
        try { return new PhoneAI(p,directory); }
        catch(Exception ignored) { throw new IllegalArgumentException("Проверь URL, модель, ключ и лимиты"); }
    }
    public Optional<PhoneAI> save(Path directory,String replacement) throws IOException {
        var p=prepare(directory,replacement);
        Optional<PhoneAI> bot=Optional.empty();
        if(enabled || !replacement.isEmpty()) {
            try { bot=Optional.of(new PhoneAI(p,directory)); }
            catch(Exception ignored) { throw new IllegalArgumentException("Проверь URL, модель, ключ и лимиты"); }
        }
        Files.createDirectories(directory);
        var tmp=Files.createTempFile(directory,".yandere-",".tmp");
        try {
            try(var out=Files.newBufferedWriter(tmp)) { p.store(out,"Private companion settings - do not share"); }
            Files.move(tmp,file(directory),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
        hasKey=!p.getProperty("apiKey","").isBlank();
        return enabled?bot:Optional.empty();
    }
    public static String addressed(String text,String name) {
        var m=Pattern.compile("(?iu)^@?(?:сталкер|яндере|stalker|yandere|"+Pattern.quote(name)+")[,!:?\\s]+(.+)$")
            .matcher(text.strip());
        return m.matches()?m.group(1).strip():"";
    }
}
