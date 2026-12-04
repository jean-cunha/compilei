package com.example.linha.project;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Árvore de arquivos do projeto inteiro, a partir da raiz (decisão 028).
 * Sem dependência do Android.
 */
public final class ProjectTree {

    /** Uma linha da árvore. */
    public static final class Node {
        public final File file;
        public final int depth;
        public final boolean dir;

        public Node(File file, int depth, boolean dir) {
            this.file = file;
            this.depth = depth;
            this.dir = dir;
        }
    }

    private ProjectTree() {
    }

    /**
     * Monta a lista a partir da raiz do projeto. Pastas primeiro, depois
     * arquivos, cada grupo em ordem alfabética sem diferenciar maiúsculas.
     * Links simbólicos aparecem, mas não se entra neles.
     *
     * @param collapsed caminhos absolutos das pastas recolhidas
     * @param max       máximo de linhas
     */
    public static List<Node> build(File project, Set<String> collapsed, int max) {
        List<Node> out = new ArrayList<>();
        add(project, project, collapsed, max, 0, out);
        return out;
    }

    private static void add(File project, File dir, Set<String> collapsed, int max, int depth,
                            List<Node> out) {
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        Arrays.sort(children, (a, b) -> {
            if (a.isDirectory() != b.isDirectory()) {
                return a.isDirectory() ? -1 : 1;
            }
            return a.getName().compareToIgnoreCase(b.getName());
        });
        for (File child : children) {
            if (out.size() >= max) {
                return;
            }
            if (isHidden(project, child)) {
                continue;
            }
            boolean isDir = child.isDirectory();
            out.add(new Node(child, depth, isDir));
            if (isDir && !Projects.isSymlink(child) && !collapsed.contains(child.getAbsolutePath())) {
                add(project, child, collapsed, max, depth + 1, out);
            }
        }
    }

    /** Esconde .git, node_modules, venv e as pastas {@code build} e (no Maven) {@code target} da raiz. */
    public static boolean isHidden(File project, File f) {
        if (Projects.isSkippedName(f.getName())) {
            return true;
        }
        if (!f.isDirectory() || !project.equals(f.getParentFile())) {
            return false;
        }
        return f.getName().equals("build")
                || (f.getName().equals("target") && Maven.isMaven(project));
    }

    /** O arquivo está dentro do projeto (caminho canônico, sem escapar com "..")? */
    public static boolean isInside(File project, File f) {
        if (f == null) {
            return false;
        }
        try {
            String root = project.getCanonicalPath();
            String path = f.getCanonicalPath();
            return path.equals(root) || path.startsWith(root + File.separator);
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Pasta onde criar o próximo arquivo: a pasta escolhida na árvore; senão
     * a do arquivo aberto; senão a pasta do código.
     */
    public static File targetDir(File project, File selectedDir, File openFile) {
        if (selectedDir != null && selectedDir.isDirectory() && isInside(project, selectedDir)) {
            return selectedDir;
        }
        if (openFile != null) {
            File parent = openFile.getParentFile();
            if (parent != null && parent.isDirectory() && isInside(project, parent)) {
                return parent;
            }
        }
        return Projects.sourceDir(project);
    }
}
