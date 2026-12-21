package dev.mite.patcher;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

class MitePatcherTest {
    @TempDir Path temp;

    @Test void rejectsWrongClientBeforeProcessingPatch() throws IOException {
        Path input = Files.writeString(temp.resolve("wrong.jar"), "wrong version");
        Path output = temp.resolve("out.jar");
        var failure = assertThrows(IOException.class, () -> MitePatcher.patch(input, temp, output));
        assertTrue(failure.getMessage().contains("SHA-256"));
        assertFalse(Files.exists(output));
    }

    @Test void rejectsEmptyPatch() {
        var failure = assertThrows(IOException.class, () -> PatchFiles.load(temp));
        assertTrue(failure.getMessage().contains("Found 0 classes"));
    }

    @Test void rejectsBrokenClassInsideInstaller() throws IOException {
        Path input = temp.resolve("installer.zip");
        MitePatcher.write(input, Map.of("installer/1.6.4-MITE/class/example.class", new byte[4]));
        var failure = assertThrows(IOException.class, () -> PatchFiles.load(input));
        assertTrue(failure.getMessage().contains("Invalid class file: example.class"));
    }

    @Test void rejectsUnsafeZipNames() throws IOException {
        for (String path : new String[]{"../bad.class", "class/../../bad.class", "C:/bad.class",
                "/absolute.class", "class/./bad.class", "class\\bad.class", "class//bad.class"}) {
            Path input = temp.resolve("bad.zip");
            MitePatcher.write(input, Map.of(path, new byte[1]));
            var failure = assertThrows(IOException.class, () -> PatchFiles.load(input));
            assertTrue(failure.getMessage().contains("Unsafe path"), path);
        }
    }

    @Test void rejectsMixedClassRoots() throws IOException {
        Path input = temp.resolve("mixed.zip");
        byte[] data = {(byte) 0xca, (byte) 0xfe, (byte) 0xba, (byte) 0xbe};
        MitePatcher.write(input, Map.of("a/class/X.class", data, "b/class/Y.class", data));
        var failure = assertThrows(IOException.class, () -> PatchFiles.load(input));
        assertTrue(failure.getMessage().contains("Multiple class roots"));
    }

    @Test void verifierRejectsUnrelatedArchive() throws IOException {
        Path jar = temp.resolve("wrong.jar");
        MitePatcher.write(jar, Map.of("note.txt", new byte[3]));
        assertThrows(IOException.class, () -> MitePatcher.verify(jar));
    }

    @Test void cliRejectsAmbiguousOrMissingInputs() {
        var messages = new ByteArrayOutputStream();
        var stream = new PrintStream(messages);
        assertEquals(0, Main.run(new String[]{"--help"}, stream, stream));
        assertEquals(2, Main.run(new String[]{"--patch", "x"}, stream, stream));
        assertEquals(2, Main.run(new String[]{"--patch", "x", "--output", "y", "--download",
                "--minecraft-jar", "z"}, stream, stream));
        assertEquals(2, Main.run(new String[]{"--patch", "x", "--patch-dir", "y", "--output", "z"}, stream, stream));
        assertEquals(1, Main.run(new String[]{"--verify", temp.resolve("missing.jar").toString()}, stream, stream));
    }

    @Test void zipOutputIsStableAcrossInputOrder() throws IOException {
        var entries = new java.util.LinkedHashMap<String, byte[]>();
        entries.put("z", new byte[]{1});
        entries.put("a", new byte[]{2});
        Path first = temp.resolve("first.zip");
        Path second = temp.resolve("second.zip");
        MitePatcher.write(first, entries);
        MitePatcher.write(second, new java.util.TreeMap<>(entries));
        assertEquals(-1L, Files.mismatch(first, second));
        try (var zip = new ZipFile(first.toFile())) {
            assertEquals("a", zip.entries().nextElement().getName());
        }
    }
}
