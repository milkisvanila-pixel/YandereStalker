package com.yanderestalker.chat;

import java.util.Locale;
import java.util.regex.Pattern;

public final class Keywords {
    private static final Pattern NAME = Pattern.compile("(?U)\\b(сталкер|яндере|stalker|yandere)\\b");
    private static final Pattern KIND = Pattern.compile("(?U)\\b(привет|люблю|красивый|ты где|спасибо|hello|thanks|love)\\b");
    public static boolean kind(String text, boolean addressed) {
        var msg = text.toLowerCase(Locale.ROOT);
        return (addressed || NAME.matcher(msg).find()) && KIND.matcher(msg).find() && !msg.contains("не люблю");
    }
}
