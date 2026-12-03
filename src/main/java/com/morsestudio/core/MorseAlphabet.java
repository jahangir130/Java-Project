package com.morsestudio.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class MorseAlphabet {
    private static final Map<Character, String> TO_MORSE;
    private static final Map<String, Character> TO_TEXT;

    static {
        Map<Character, String> codes = new LinkedHashMap<>();
        String[][] entries = {
            {"A", ".-"}, {"B", "-..."}, {"C", "-.-."}, {"D", "-.."}, {"E", "."}, {"F", "..-."},
            {"G", "--."}, {"H", "...."}, {"I", ".."}, {"J", ".---"}, {"K", "-.-"}, {"L", ".-.."},
            {"M", "--"}, {"N", "-."}, {"O", "---"}, {"P", ".--."}, {"Q", "--.-"}, {"R", ".-."},
            {"S", "..."}, {"T", "-"}, {"U", "..-"}, {"V", "...-"}, {"W", ".--"}, {"X", "-..-"},
            {"Y", "-.--"}, {"Z", "--.."}, {"0", "-----"}, {"1", ".----"}, {"2", "..---"},
            {"3", "...--"}, {"4", "....-"}, {"5", "....."}, {"6", "-...."}, {"7", "--..."},
            {"8", "---.."}, {"9", "----."}, {".", ".-.-.-"}, {",", "--..--"}, {"?", "..--.."},
            {"'", ".----."}, {"!", "-.-.--"}, {"/", "-..-."}, {"(", "-.--."}, {")", "-.--.-"},
            {"&", ".-..."}, {":", "---..."}, {";", "-.-.-."}, {"=", "-...-"}, {"+", ".-.-."},
            {"-", "-....-"}, {"_", "..--.-"}, {"\"", ".-..-."}, {"$", "...-..-"}, {"@", ".--.-."}
        };
        Map<String, Character> reverse = new LinkedHashMap<>();
        for (String[] entry : entries) {
            char symbol = entry[0].charAt(0);
            codes.put(symbol, entry[1]);
            reverse.put(entry[1], symbol);
        }
        TO_MORSE = Collections.unmodifiableMap(codes);
        TO_TEXT = Collections.unmodifiableMap(reverse);
    }

    private MorseAlphabet() { }

    public static String codeFor(char symbol) {
        return TO_MORSE.get(Character.toUpperCase(symbol));
    }

    public static Character symbolFor(String code) {
        return TO_TEXT.get(code);
    }

    public static Map<Character, String> entries() {
        return TO_MORSE;
    }
}
