package com.digitallib.manager.index;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import com.digitallib.exception.RepositoryException;
import com.digitallib.utils.RobustFileDeleter;

/**
 * Writes index files under the selected project: {@code <projeto>/repo/index/<sub-folder>/<name>.json},
 * next to {@code repo/documents} and {@code repo/entities}.
 */
public abstract class IndexManager<O> {

    public final String REPO = "repo/index";

    public void clearIndex(O indexObj) throws RepositoryException {
        try {
            RobustFileDeleter.delete(getFilePath(getIndexName(indexObj)));
        } catch (IOException e) {
            throw new RepositoryException("Failed to clear index for: " + getIndexName(indexObj), e);
        }
    }

    void saveFiles(String indexName, String jsonText) throws IOException {
        Files.write(getFilePath(indexName), jsonText.getBytes(StandardCharsets.UTF_8));
    }

    Path getFilePath(String id) {
        return getIndexFolder().resolve(id + ".json");
    }

    /** The index folder of this manager. The argument is ignored; kept for existing callers. */
    Path getRepoPath(String ignored) {
        return getIndexFolder();
    }

    Path getIndexFolder() {
        String projectPath = System.getProperty("selected.project.path");
        if (projectPath == null) {
            throw new IllegalStateException("Project path is not set. Please select a project first.");
        }
        return Paths.get(projectPath, REPO, getSubRepoFolder().replaceFirst("^/", ""));
    }

    protected abstract String getSubRepoFolder();

    protected abstract String getIndexName(O indexObj);
}
