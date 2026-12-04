package com.example.linha.ui;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import com.example.linha.project.Importer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Lê arquivos e pastas escolhidos pelo seletor do Android (Storage Access
 * Framework) e copia para a pasta do app. Use fora da thread principal.
 */
final class PhoneImport {

    private static final int MAX_DEPTH = 60;

    private PhoneImport() {
    }

    /** Nome do arquivo escolhido; {@code null} se o seletor não disser. */
    static String displayName(ContentResolver cr, Uri uri) {
        try (Cursor c = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) {
                return c.getString(0);
            }
        } catch (RuntimeException ignored) {
            // provedor sem essa informação
        }
        return null;
    }

    /** Nome da pasta escolhida com o seletor de pastas. */
    static String treeName(ContentResolver cr, Uri treeUri) {
        Uri doc = DocumentsContract.buildDocumentUriUsingTree(treeUri,
                DocumentsContract.getTreeDocumentId(treeUri));
        try (Cursor c = cr.query(doc, new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) {
                return c.getString(0);
            }
        } catch (RuntimeException ignored) {
            // cai para o nome padrão
        }
        return null;
    }

    /** Copia o conteúdo de {@code uri} para o arquivo. */
    static void copyUriToFile(ContentResolver cr, Uri uri, File dest) throws IOException {
        try (InputStream in = cr.openInputStream(uri)) {
            if (in == null) {
                throw new IOException("Não consegui abrir o arquivo escolhido.");
            }
            try (OutputStream out = new FileOutputStream(dest)) {
                Importer.copy(in, out);
            }
        } catch (SecurityException | IllegalStateException e) {
            throw new IOException("Sem permissão para ler o arquivo escolhido.", e);
        }
    }

    /**
     * Copia a pasta escolhida (e tudo dentro dela) para {@code dest}, sem o
     * lixo óbvio ({@code __MACOSX}, {@code .DS_Store}). A pasta {@code .git} é mantida.
     *
     * @return quantos arquivos foram copiados
     */
    static int copyTree(ContentResolver cr, Uri treeUri, File dest, Importer.Progress progress)
            throws IOException {
        if (!dest.isDirectory() && !dest.mkdirs()) {
            throw new IOException("Não consegui criar " + dest);
        }
        int[] count = {0};
        copyDir(cr, treeUri, DocumentsContract.getTreeDocumentId(treeUri), dest, 0, count, progress);
        return count[0];
    }

    private static void copyDir(ContentResolver cr, Uri treeUri, String docId, File dir, int depth,
                                int[] count, Importer.Progress progress) throws IOException {
        if (depth > MAX_DEPTH) {
            return;
        }
        List<String[]> children = new ArrayList<>();
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
        try (Cursor c = cr.query(childrenUri, new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
            while (c != null && c.moveToNext()) {
                children.add(new String[]{c.getString(0), c.getString(1), c.getString(2)});
            }
        } catch (RuntimeException e) {
            throw new IOException("Não consegui ler a pasta escolhida.", e);
        }
        for (String[] child : children) {
            String name = Importer.safeName(child[1]);
            if (name == null || Importer.isJunkName(name)) {
                continue;
            }
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(child[2])) {
                File sub = new File(dir, name);
                if (!sub.isDirectory() && !sub.mkdirs()) {
                    throw new IOException("Não consegui criar " + sub);
                }
                copyDir(cr, treeUri, child[0], sub, depth + 1, count, progress);
            } else {
                File out = new File(dir, Importer.uniqueName(dir, name));
                copyUriToFile(cr, DocumentsContract.buildDocumentUriUsingTree(treeUri, child[0]), out);
                count[0]++;
                if (progress != null) {
                    progress.onFile(count[0], name);
                }
            }
        }
    }
}
