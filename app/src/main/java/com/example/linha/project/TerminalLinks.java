package com.example.linha.project;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Acha links (http/https) no texto do terminal. Sem Android. */
public final class TerminalLinks {

    private static final Pattern URL = Pattern.compile("https?://[^\\s\"'<>\u0007\u001b]+");

    private TerminalLinks() {
    }

    /** Links na ordem em que aparecem, sem repetir. */
    public static List<String> find(String text) {
        List<String> found = new ArrayList<>();
        if (text == null) {
            return found;
        }
        Matcher m = URL.matcher(text);
        while (m.find()) {
            String url = m.group();
            url = trim(url);
            if (url.length() > "https://".length() && !found.contains(url)) {
                found.add(url);
            }
        }
        return found;
    }

    /** Link que cobre a posição {@code offset} do texto, ou null. */
    public static String urlAt(String text, int offset) {
        if (text == null || offset < 0 || offset >= text.length()) {
            return null;
        }
        Matcher m = URL.matcher(text);
        while (m.find()) {
            if (m.start() > offset) {
                return null;
            }
            String url = trim(m.group());
            if (offset < m.start() + url.length() && url.length() > "https://".length()) {
                return url;
            }
        }
        return null;
    }

    /**
     * Link na célula (row, col). Cada linha tem uma letra por coluna;
     * {@code wrapsToNext[i]} diz que a linha i continua na i+1 (linha cheia).
     */
    public static String urlAtCell(String[] rows, boolean[] wrapsToNext, int row, int col) {
        if (rows == null || row < 0 || row >= rows.length || col < 0 || col >= rows[row].length()) {
            return null;
        }
        int first = row;
        while (first > 0 && wrapsToNext[first - 1]) {
            first--;
        }
        StringBuilder sb = new StringBuilder();
        int offset = col;
        for (int i = first; i < rows.length; i++) {
            if (i < row) {
                offset += rows[i].length();
            }
            sb.append(rows[i]);
            if (!wrapsToNext[i]) {
                break;
            }
        }
        return urlAt(sb.toString(), offset);
    }

    private static String trim(String url) {
        int end = url.length();
        while (end > 0 && ").,;:".indexOf(url.charAt(end - 1)) >= 0) {
            end--;
        }
        return url.substring(0, end);
    }
}
