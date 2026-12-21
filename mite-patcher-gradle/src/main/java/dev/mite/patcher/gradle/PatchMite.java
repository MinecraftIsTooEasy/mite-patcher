package dev.mite.patcher.gradle;

import dev.mite.patcher.MitePatcher;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

@DisableCachingByDefault(because = "The patched game must remain local")
public abstract class PatchMite extends DefaultTask {
    @InputFiles @PathSensitive(PathSensitivity.NONE)
    public abstract ConfigurableFileCollection getInstaller();

    @Optional @InputFiles @PathSensitive(PathSensitivity.RELATIVE)
    public abstract Property<File> getPatchSource();

    @Optional @InputFile @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getVanillaJar();

    @Optional @InputFile @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getPatchedJar();

    @Input public abstract Property<Boolean> getDownload();
    @Input public abstract Property<Boolean> getOffline();
    @OutputFile public abstract RegularFileProperty getOutputJar();

    @TaskAction
    public void patch() throws IOException {
        boolean download = getDownload().get();
        File patch = getPatchSource().getOrNull();
        if (patch != null && getPatchedJar().isPresent()) {
            throw new GradleException("Choose patchSource or patchedJar.");
        }
        if (patch == null && !getPatchedJar().isPresent()) {
            if (getInstaller().getFiles().size() != 1) {
                throw new GradleException("Supply one miteInstaller ZIP, -PmitePatchDir or -PmitePatchedJar.");
            }
            patch = getInstaller().getSingleFile();
            R196Installer.verify(patch.toPath());
            getLogger().lifecycle("Verified R196 Maven installer {}", patch.getName());
        }
        if (getPatchedJar().isPresent() && (download || getVanillaJar().isPresent())) {
            throw new GradleException("A patched JAR cannot be combined with vanillaJar or download.");
        }
        if (download && getVanillaJar().isPresent()) throw new GradleException("Choose vanillaJar or download.");
        if (download && getOffline().get()) throw new GradleException("Cannot download Minecraft with --offline.");

        Path target = getOutputJar().get().getAsFile().toPath();
        for (File input : new File[]{patch, getVanillaJar().getAsFile().getOrNull(),
                getPatchedJar().getAsFile().getOrNull()}) {
            if (input == null) continue;
            if (target.startsWith(input.toPath()) || (Files.exists(target) && Files.isSameFile(input.toPath(), target))) {
                throw new GradleException("The output must be separate from the input: " + target);
            }
        }
        Path work = Files.createTempDirectory(Files.createDirectories(target.getParent()), "patch-");
        Path staged = work.resolve("r196.jar");
        try {
            if (getPatchedJar().isPresent()) {
                Files.copy(getPatchedJar().get().getAsFile().toPath(), staged);
                getLogger().lifecycle("Verified MITE R196 SHA-256 {}", MitePatcher.verify(staged));
            } else {
                var result = assemble(patch.toPath(), staged);
                getLogger().lifecycle("MITE R196: {} replaced, {} added, {} retained. SHA-256 {}",
                        result.replaced(), result.added(), result.retained(), result.sha256());
            }
            Files.move(staged, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(staged);
            Files.deleteIfExists(work);
        }
    }

    private MitePatcher.Result assemble(Path source, Path staged) throws IOException {
        if (getDownload().get()) return MitePatcher.downloadAndPatch(source, staged);
        if (getVanillaJar().isPresent()) {
            return MitePatcher.patch(getVanillaJar().get().getAsFile().toPath(), source, staged);
        }
        return MitePatcher.patch(source, staged);
    }
}
