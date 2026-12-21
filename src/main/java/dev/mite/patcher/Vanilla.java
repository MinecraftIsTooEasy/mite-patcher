package dev.mite.patcher;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Pinned client from Mojang's 1.6.4 version manifest. No game installation is modified. */
final class Vanilla {
    static final String SHA1 = "1703704407101cf72bd88e68579e3696ce733ecd";
    private static final String SHA256 = "f4513e51c766cdd1d32ca8acd0835d7e16e2851ebea3f2a3b4ce5ae696baf3ae";
    private static final int SIZE = 4_745_096;
    private static final URI URL = URI.create("https://launcher.mojang.com/v1/objects/" + SHA1 + "/client.jar");

    private Vanilla() {}

    static Path findClient() throws IOException {
        Path home = Path.of(System.getProperty("user.home"));
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        Path minecraft;
        if (os.contains("mac")) {
            minecraft = home.resolve("Library/Application Support/minecraft");
        } else if (os.startsWith("windows")) {
            String appData = System.getenv("APPDATA");
            minecraft = (appData == null ? home.resolve("AppData/Roaming") : Path.of(appData)).resolve(".minecraft");
        } else {
            minecraft = home.resolve(".minecraft");
        }
        for (String name : List.of("versions/1.6.4/1.6.4.jar", "cache/SHA-1/17/" + SHA1)) {
            Path candidate = minecraft.resolve(name);
            if (Files.isRegularFile(candidate)) return candidate;
        }
        throw new IOException("No local Minecraft 1.6.4 client found. Supply --minecraft-jar <file> or --download.");
    }

    static byte[] local(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return checked(in, file.toString());
        }
    }

    static byte[] download() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URL.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(30_000);
        try {
            int status = connection.getResponseCode();
            if (status != 200) throw new IOException("Mojang returned HTTP " + status + " for Minecraft 1.6.4");
            try (InputStream in = connection.getInputStream()) {
                return checked(in, "Mojang download");
            }
        } finally {
            connection.disconnect();
        }
    }

    private static byte[] checked(InputStream in, String source) throws IOException {
        byte[] data = in.readNBytes(SIZE + 1);
        if (data.length != SIZE || !MitePatcher.sha256(data).equals(SHA256)) {
            throw new IOException("Expected the exact vanilla Minecraft 1.6.4 client (size/SHA-256 mismatch): " + source);
        }
        return data;
    }
}
