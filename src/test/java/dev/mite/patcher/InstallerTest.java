package dev.mite.patcher;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeMap;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "MITE_TEST_CLASSES", matches = ".+")
class InstallerTest {
    @TempDir Path temp;

    @Test void originalInstallerRoundTrip() throws IOException {
        Path classes = Path.of(System.getenv("MITE_TEST_CLASSES"));
        String explicit = System.getenv("MITE_TEST_CLIENT");
        Path client = explicit == null ? Vanilla.findClient() : Path.of(explicit);
        Path output = temp.resolve("subfolder/patched.jar");
        var result = MitePatcher.patch(client, classes, output);
        assertEquals(880, result.replaced());
        assertEquals(306, result.added());
        assertEquals(682, result.retained());
        assertEquals("93b5528d04e667dd6a172fd72d043a0e668c2e4777c31cce5140f0a016090459", result.sha256());
        assertEquals(result.sha256(), MitePatcher.verify(output));
        try (var zip = new ZipFile(output.toFile())) {
            assertEquals(2752, zip.size());
            assertEquals(1868, zip.stream().filter(entry -> entry.getName().endsWith(".class")).count());
            assertFalse(zip.stream().anyMatch(entry -> entry.getName().startsWith("META-INF/")));
            assertNotNull(zip.getEntry("net/minecraft/client/main/Main.class"));
            assertNotNull(zip.getEntry("net/minecraft/server/MinecraftServer.class"));
        }

        var files = new TreeMap<String, byte[]>();
        String root = "MITE 1.6.4 Installation Files/1.6.4-MITE/class/";
        PatchFiles.load(classes).forEach((name, data) -> files.put(root + name, data));
        files.put("README.txt", new byte[0]);
        Path installer = temp.resolve("installer.zip");
        MitePatcher.write(installer, files);
        Path fromZip = temp.resolve("zip.jar");
        MitePatcher.patch(client, installer, fromZip);
        assertEquals(-1L, Files.mismatch(output, fromZip));
        assertThrows(IOException.class, () -> MitePatcher.patch(client, classes, output));
        assertEquals(-1L, Files.mismatch(output, fromZip));

        byte[] modified = files.get(root + "atv.class");
        modified[modified.length - 1] ^= 1;
        MitePatcher.write(installer, files);
        Path bad = temp.resolve("bad.jar");
        var failure = assertThrows(IOException.class, () -> MitePatcher.patch(client, installer, bad));
        assertTrue(failure.getMessage().contains("modified content"));
        assertFalse(Files.exists(bad));
    }
}
