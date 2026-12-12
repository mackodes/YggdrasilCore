package com.mackodes.yggdrasilcore;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;
import org.jetbrains.annotations.NotNull;

public final class YggdrasilPluginLoader implements PluginLoader {

    private static final String LIBRARIES_RESOURCE = "/runtime-libraries.txt";

    @Override
    public void classloader(@NotNull PluginClasspathBuilder classpathBuilder) {
        MavenLibraryResolver resolver = new MavenLibraryResolver();
        resolver.addRepository(
                new RemoteRepository.Builder(
                        "central",
                        "default",
                        MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR).build());

        try (InputStream stream = getClass().getResourceAsStream(LIBRARIES_RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("Missing required resource: " + LIBRARIES_RESOURCE);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String coordinate = line.trim();
                    if (!coordinate.isEmpty() && !coordinate.startsWith("#")) {
                        resolver.addDependency(new Dependency(new DefaultArtifact(coordinate), null));
                    }
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read " + LIBRARIES_RESOURCE, ex);
        }

        classpathBuilder.addLibrary(resolver);
    }
}
