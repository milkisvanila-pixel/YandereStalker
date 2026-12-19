package com.yanderestalker.chat;

import java.util.Locale;
import java.util.regex.Pattern;

public final class Keywords {
    private static final Pattern NAME = words("сталкер(?:у)?|яндере|stalker|yandere");
    private static final Pattern KIND = words("привет(?:ик)?|люблю|красивый|милый|спасибо|скучаю|обними|хороший|рада? видеть|hello|thanks|love");
    private static final Pattern LOCATION = words("ты где|где ты|где же ты|where are you");
    private static final Pattern NO = words("отстань|уйди|уходи|оставь меня(?: в покое)?|не люблю|не хочу|нет|leave me alone|go away");
    private static final Pattern NEGATED = words("не (?:очень )?(?:красивый|милый|хороший|скучаю)|ненавижу|don't love");

    private static Pattern words(String alternatives) {
        return Pattern.compile("(?U)\\b(?:" + alternatives + ")\\b");
    }

    private static String normalize(String text) {
        return text.strip().toLowerCase(Locale.ROOT).replaceAll("[\\s,!?…]+", " ");
    }

    public static String instruction(String text) {
        String t=normalize(text).strip().replaceFirst("^пожалуйста ","").replaceFirst(" пожалуйста$","");
        return switch(t) {
            case "иди за мной","за мной","следуй за мной","пошли","иди сюда","подойди","ко мне" -> "follow";
            case "жди","стой","остановись","подожди","жди здесь","стой здесь" -> "wait";
            case "защищай меня","защити меня","прикрой меня" -> "defend";
            case "иди домой","вернись домой" -> "home";
            case "отмена","отмени задание" -> "cancel";
            case "подтверждаю план","подтверди план" -> "confirm";
            case "обними","обними меня" -> "hug";
            case "поцелуй","поцелуй меня" -> "kiss";
            default -> "";
        };
    }

    public static boolean rejects(String text) {
        return NO.matcher(normalize(text)).find();
    }

    public static boolean asksWhere(String text) {
        return LOCATION.matcher(normalize(text)).find();
    }

    public static boolean kind(String text, boolean addressed) {
        var msg = normalize(text);
        return (addressed || NAME.matcher(msg).find()) && !NO.matcher(msg).find()
            && !NEGATED.matcher(msg).find() && (KIND.matcher(msg).find() || LOCATION.matcher(msg).find());
    }
}
