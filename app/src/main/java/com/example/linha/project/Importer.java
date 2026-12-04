package com.example.linha.project;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Importar projetos e arquivos que o usuário baixou no celular: nome do
 * projeto, proteção contra zip-slip, tirar a pasta raiz do zip e extrair.
 * Sem dependência do Android, para testar na JVM.
 */
public final class Importer {

    /** Avisa a cada arquivo copiado. Lançar {@link IOException} cancela a importação. */
    public interface Progress {
        void onFile(int count, String path) throws IOException;
    }

    private static final int MAX_NAME = 40;

    private Importer() {
    }

    // ---------- nomes

    /** Lixo que não vale a pena copiar: {@code __MACOSX} e {@code .DS_Store}. */
    public static boolean isJunkName(String name) {
        return name.equals("__MACOSX") || name.equals(".DS_Store");
    }

    /** Algum pedaço do caminho é lixo? */
    public static boolean isJunkPath(String path) {
        for (String part : path.split("/")) {
            if (isJunkName(part)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Nome de projeto a partir do nome da pasta ou do zip: sem {@code .zip},
     * sem {@code -main}/{@code -master}, só letras, números, {@code -} e
     * {@code _}, e com {@code _2}, {@code _3}... se já existir em {@code projectsDir}.
     */
    public static String projectName(String raw, File projectsDir) {
        String s = raw == null ? "" : raw.trim();
        if (s.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            s = s.substring(0, s.length() - 4);
        }
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.endsWith("-main")) {
            s = s.substring(0, s.length() - 5);
        } else if (lower.endsWith("-master")) {
            s = s.substring(0, s.length() - 7);
        }
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        s = s.replaceAll("[^A-Za-z0-9_-]+", "_").replaceAll("^[_-]+|[_-]+$", "");
        if (s.isEmpty()) {
            s = "projeto";
        }
        if (s.length() > MAX_NAME - 4) {
            s = s.substring(0, MAX_NAME - 4);
        }
        String name = s;
        for (int i = 2; new File(projectsDir, name).exists(); i++) {
            name = s + "_" + i;
        }
        return name;
    }

    /** Nome de arquivo ou pasta vindo de fora: {@code null} se não servir (vazio, "..", com barras). */
    public static String safeName(String name) {
        if (name == null) {
            return null;
        }
        String n = name.trim();
        if (n.isEmpty() || n.equals(".") || n.equals("..") || n.indexOf('/') >= 0
                || n.indexOf('\\') >= 0 || n.indexOf('\0') >= 0) {
            return null;
        }
        return n;
    }

    /** Troca o que não pode estar num nome de arquivo por "_"; nunca devolve vazio. */
    public static String cleanFileName(String name) {
        String n = name == null ? "" : name.replaceAll("[/\\\\\\p{Cntrl}]", "_").trim();
        if (n.isEmpty() || n.equals(".") || n.equals("..")) {
            return "arquivo";
        }
        return n;
    }

    /** Nome livre na pasta: {@code a.txt} vira {@code a_2.txt}, {@code a_3.txt}... */
    public static String uniqueName(File dir, String name) {
        if (!new File(dir, name).exists()) {
            return name;
        }
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 2; ; i++) {
            String candidate = base + "_" + i + ext;
            if (!new File(dir, candidate).exists()) {
                return candidate;
            }
        }
    }

    // ---------- zip

    /**
     * Caminho de uma entrada de zip já limpo (barras normais, sem "." nem
     * partes vazias), ou {@code null} se for perigoso: com {@code ..},
     * absoluto ou com letra de unidade. Vazio quer dizer "a própria raiz".
     */
    public static String safeEntryPath(String name) {
        if (name == null) {
            return null;
        }
        String n = name.replace('\\', '/');
        if (n.startsWith("/") || n.matches("^[A-Za-z]:.*") || n.indexOf('\0') >= 0) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (String part : n.split("/")) {
            if (part.isEmpty() || part.equals(".")) {
                continue;
            }
            if (part.equals("..")) {
                return null;
            }
            if (sb.length() > 0) {
                sb.append('/');
            }
            sb.append(part);
        }
        return sb.toString();
    }

    /**
     * Se todo o conteúdo do zip está dentro de uma única pasta (o "projeto-main/"
     * do GitHub), devolve o nome dela; senão {@code null}. Pastas terminam
     * com "/" nos nomes. Lixo ({@code __MACOSX}) é ignorado.
     */
    public static String commonRoot(List<String> entryNames) {
        String root = null;
        for (String raw : entryNames) {
            String path = safeEntryPath(raw);
            if (path == null || path.isEmpty() || isJunkPath(path)) {
                continue;
            }
            boolean dir = raw.endsWith("/") || raw.endsWith("\\");
            int slash = path.indexOf('/');
            if (slash < 0 && !dir) {
                return null; // arquivo solto na raiz
            }
            String first = slash < 0 ? path : path.substring(0, slash);
            if (root == null) {
                root = first;
            } else if (!root.equals(first)) {
                return null;
            }
        }
        return root;
    }

    /** O destino está mesmo dentro de {@code base}? (último guarda contra zip-slip) */
    static boolean isInside(File base, File target) throws IOException {
        String root = base.getCanonicalPath();
        String path = target.getCanonicalPath();
        return path.equals(root) || path.startsWith(root + File.separator);
    }

    /**
     * Extrai um zip em {@code dest}. Confere todas as entradas antes de
     * gravar qualquer uma: se alguma tiver caminho perigoso, não extrai nada.
     *
     * @param stripRoot tira a pasta única de dentro do zip, se houver
     * @return quantos arquivos foram gravados (os que já existem ficam como estão)
     */
    public static int extractZip(File zip, File dest, boolean stripRoot, Progress progress)
            throws IOException {
        try (ZipFile zf = new ZipFile(zip)) {
            List<ZipEntry> entries = new ArrayList<>();
            List<String> names = new ArrayList<>();
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (safeEntryPath(e.getName()) == null) {
                    throw new IOException("O zip tem um caminho perigoso e não foi extraído: "
                            + e.getName());
                }
                entries.add(e);
                names.add(e.isDirectory() && !e.getName().endsWith("/") ? e.getName() + "/" : e.getName());
            }
            String root = stripRoot ? commonRoot(names) : null;
            if (!dest.isDirectory() && !dest.mkdirs()) {
                throw new IOException("Não consegui criar " + dest);
            }
            int count = 0;
            for (ZipEntry e : entries) {
                String path = safeEntryPath(e.getName());
                if (path.isEmpty() || isJunkPath(path)) {
                    continue;
                }
                if (root != null) {
                    if (path.equals(root)) {
                        continue;
                    }
                    path = path.substring(root.length() + 1);
                }
                File target = new File(dest, path);
                if (!isInside(dest, target)) {
                    throw new IOException("O zip tem um caminho perigoso: " + e.getName());
                }
                if (e.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    target.mkdirs();
                    continue;
                }
                if (target.exists()) {
                    continue;
                }
                File parent = target.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("Não consegui criar " + parent);
                }
                try (InputStream in = zf.getInputStream(e);
                     OutputStream out = new FileOutputStream(target)) {
                    copy(in, out);
                }
                count++;
                if (progress != null) {
                    progress.onFile(count, path);
                }
            }
            return count;
        } catch (IllegalArgumentException e) {
            throw new IOException("Não consegui ler o zip (nomes inválidos).", e);
        }
    }

    /** Copia tudo de {@code in} para {@code out}. */
    public static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[64 * 1024];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
    }
}
