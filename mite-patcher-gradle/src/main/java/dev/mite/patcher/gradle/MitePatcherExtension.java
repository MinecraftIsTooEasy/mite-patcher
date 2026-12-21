package dev.mite.patcher.gradle;

import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;

import java.io.File;

public abstract class MitePatcherExtension {
    /** A directory of class files or an installer ZIP. */
    public abstract Property<File> getPatchSource();
    public abstract RegularFileProperty getVanillaJar();
    public abstract RegularFileProperty getPatchedJar();
    public abstract Property<Boolean> getDownload();
    public abstract RegularFileProperty getOutputJar();

    /** Optional inputs for projects that compile against named or access-widened classes. */
    public abstract RegularFileProperty getMappings();
    public abstract RegularFileProperty getAccessWidener();
    public abstract ConfigurableFileCollection getTools();
}
