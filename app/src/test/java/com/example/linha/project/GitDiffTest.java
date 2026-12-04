package com.example.linha.project;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class GitDiffTest {

    @Test
    public void classifiesLinesAndDropsHeader() {
        List<GitDiff.Line> d = GitDiff.parse(Arrays.asList(
                "diff --git a/A.java b/A.java",
                "index 123..456 100644",
                "--- a/A.java",
                "+++ b/A.java",
                "@@ -1,3 +1,3 @@ class A",
                " igual",
                "-velho",
                "+novo",
                "--- começa com traços no conteúdo"));
        assertEquals(5, d.size());
        assertEquals(GitDiff.Type.HUNK, d.get(0).type);
        assertEquals(GitDiff.Type.CONTEXT, d.get(1).type);
        assertEquals(GitDiff.Type.REMOVED, d.get(2).type);
        assertEquals(GitDiff.Type.ADDED, d.get(3).type);
        assertEquals(GitDiff.Type.REMOVED, d.get(4).type);
    }

    @Test
    public void binaryFileKeepsEverything() {
        List<GitDiff.Line> d = GitDiff.parse(Arrays.asList(
                "diff --git a/x.png b/x.png", "Binary files differ"));
        assertEquals(2, d.size());
        assertEquals(GitDiff.Type.CONTEXT, d.get(0).type);
    }
}
