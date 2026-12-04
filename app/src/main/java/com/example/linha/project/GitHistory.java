package com.example.linha.project;

import java.util.ArrayList;
import java.util.List;

/** Lista de versões (commits) lida do {@code git log}. Classe pura. */
public final class GitHistory {

    /** Separador entre os campos da linha do log (caractere de controle). */
    static final String SEP = "\u001f";

    /** Argumentos do {@code git log}: hash curto, data (segundos), autor, mensagem. */
    public static final String LOG_FORMAT = "%h%x1f%ct%x1f%an%x1f%s";

    public static final class Entry {
        public final String hash;
        public final long timeSeconds;
        public final String author;
        public final String message;

        Entry(String hash, long timeSeconds, String author, String message) {
            this.hash = hash;
            this.timeSeconds = timeSeconds;
            this.author = author;
            this.message = message;
        }
    }

    private GitHistory() {
    }

    public static List<Entry> parse(List<String> lines) {
        List<Entry> entries = new ArrayList<>();
        for (String line : lines) {
            String[] p = line.split(SEP, 4);
            if (p.length < 4 || p[0].isEmpty()) {
                continue;
            }
            long time;
            try {
                time = Long.parseLong(p[1].trim());
            } catch (NumberFormatException e) {
                continue;
            }
            entries.add(new Entry(p[0].trim(), time, p[2], p[3]));
        }
        return entries;
    }

    /** "agora", "há 5 min", "há 2 h", "há 3 dias", "há 2 meses"... */
    public static String relative(long nowSeconds, long thenSeconds) {
        long diff = Math.max(0, nowSeconds - thenSeconds);
        if (diff < 60) {
            return "agora";
        }
        long minutes = diff / 60;
        if (minutes < 60) {
            return "há " + minutes + " min";
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return "há " + hours + " h";
        }
        long days = hours / 24;
        if (days < 30) {
            return "há " + days + (days == 1 ? " dia" : " dias");
        }
        long months = days / 30;
        if (months < 12) {
            return "há " + months + (months == 1 ? " mês" : " meses");
        }
        long years = days / 365;
        return "há " + years + (years == 1 ? " ano" : " anos");
    }
}
