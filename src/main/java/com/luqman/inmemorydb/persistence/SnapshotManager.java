package com.luqman.inmemorydb.persistence;

import com.luqman.inmemorydb.exception.DatabaseException;
import com.luqman.inmemorydb.storage.Database;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public final class SnapshotManager {

    private SnapshotManager() {
    }

    public static void save(Database database, Path path) {
        try {
            Path parent = path.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (ObjectOutputStream outputStream = new ObjectOutputStream(Files.newOutputStream(path))) {
                outputStream.writeObject(database);
            }
        } catch (IOException exception) {
            throw new DatabaseException("Failed to save database to " + path, exception);
        }
    }

    public static Database load(Path path) {
        if (!Files.exists(path)) {
            throw new DatabaseException("Snapshot does not exist: " + path);
        }
        try (ObjectInputStream inputStream = new ObjectInputStream(Files.newInputStream(path))) {
            Object object = inputStream.readObject();
            if (!(object instanceof Database database)) {
                throw new DatabaseException("Snapshot file does not contain a database");
            }
            database.restoreTransientState();
            return database;
        } catch (IOException | ClassNotFoundException exception) {
            throw new DatabaseException("Failed to load database from " + path, exception);
        }
    }
}
