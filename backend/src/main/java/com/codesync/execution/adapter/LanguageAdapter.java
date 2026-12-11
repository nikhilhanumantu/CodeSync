package com.codesync.execution.adapter;

import com.codesync.language.LanguageDefinition;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * Strategy contract for adapting a programming language to Wandbox, Docker, and local sandboxes.
 */
public interface LanguageAdapter {

    String getLanguageId();

    LanguageDefinition getDefinition();

    List<Path> collectSourceFiles(Path rootPath, String entryFile) throws IOException;

    WandboxPayload prepareWandboxPayload(Path rootPath, String entryFile) throws IOException;

    SandboxCommandSpec buildDockerCommand(Path rootPath, String entryFile) throws IOException;

    SandboxCommandSpec buildLocalCommand(Path rootPath, String entryFile) throws IOException;

    boolean isLocallySupported();
}
