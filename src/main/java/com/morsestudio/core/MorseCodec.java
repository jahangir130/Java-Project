package com.morsestudio.core;

public final class MorseCodec {
    private MorseCodec() { }

    public static TranslationResult encode(String source) {
        StringBuilder result = new StringBuilder();
        int unsupported = 0;
        boolean previousWasWordBreak = true;
        for (int i = 0; i < source.length(); i++) {
            char symbol = source.charAt(i);
            if (Character.isWhitespace(symbol)) {
                if (result.length() > 0 && result.charAt(result.length() - 1) != '/') {
                    trimTrailingSpace(result);
                    result.append(" / ");
                }
                previousWasWordBreak = true;
                continue;
            }
            String code = MorseAlphabet.codeFor(symbol);
            if (code == null) {
                unsupported++;
                continue;
            }
            if (result.length() > 0 && !previousWasWordBreak && result.charAt(result.length() - 1) != ' ') {
                result.append(' ');
            }
            result.append(code);
            previousWasWordBreak = false;
        }
        trimTrailingSpace(result);
        if (result.length() > 0 && result.charAt(result.length() - 1) == '/') result.setLength(result.length() - 1);
        trimTrailingSpace(result);
        String message = unsupported > 0
            ? unsupported + " unsupported character(s) skipped"
            : "Translation preview updated";
        return new TranslationResult(result.toString(), message);
    }

    public static TranslationResult decode(String source) {
        StringBuilder result = new StringBuilder();
        int invalid = 0;
        String trimmed = source.trim();
        if (trimmed.isEmpty()) return new TranslationResult("", "Translation preview updated");
        for (String token : trimmed.split("\\s+")) {
            if (token.equals("/")) {
                if (result.length() > 0 && result.charAt(result.length() - 1) != ' ') result.append(' ');
                continue;
            }
            if (!token.matches("[.-]+")) {
                invalid++;
                result.append('?');
                continue;
            }
            Character symbol = MorseAlphabet.symbolFor(token);
            if (symbol == null) {
                invalid++;
                result.append('?');
            } else {
                result.append(symbol);
            }
        }
        String message = invalid > 0
            ? invalid + " unknown Morse sequence(s) shown as ?"
            : "Translation preview updated";
        return new TranslationResult(result.toString().trim(), message);
    }

    private static void trimTrailingSpace(StringBuilder value) {
        while (value.length() > 0 && value.charAt(value.length() - 1) == ' ') {
            value.setLength(value.length() - 1);
        }
    }
}
