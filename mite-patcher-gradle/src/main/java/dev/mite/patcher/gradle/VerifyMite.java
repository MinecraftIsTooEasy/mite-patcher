package dev.mite.patcher.gradle;

import dev.mite.patcher.MitePatcher;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

import java.io.IOException;

@DisableCachingByDefault(because = "Verifies local game contents on every invocation")
public abstract class VerifyMite extends DefaultTask {
    @InputFile @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getGameJar();

    @TaskAction
    public void verify() throws IOException {
        String hash = MitePatcher.verify(getGameJar().get().getAsFile().toPath());
        getLogger().lifecycle("Verified MITE R196 SHA-256 {}", hash);
    }
}
