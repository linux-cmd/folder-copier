import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Copy-only engine shared by the Swing entry point and the smoke test. */
public final class FolderCopier {
    private FolderCopier() {}

    private record Entry(Path source, Path relative, boolean directory) {}

    /** Returns false if the operator declines. No file is created before confirmation. */
    static boolean copy(Path source, List<Path> destinations, String prefix,
                        BooleanSupplier confirm) throws IOException {
        Objects.requireNonNull(confirm);
        if (destinations.isEmpty()) throw new IOException("Select a destination folder.");
        if (!prefix.matches("[A-Za-z0-9._ -]*")) {
            throw new IOException("Use only letters, digits, spaces, periods, underscores or hyphens in the prefix.");
        }
        Path from = source.toAbsolutePath().normalize();
        if (!checkDirectoryPath(from)) throw new IOException("Source folder does not exist.");

        List<Path> outputs = new ArrayList<>();
        for (Path destination : destinations) {
            Path to = destination.toAbsolutePath().normalize();
            checkTarget(from, to, outputs);
            outputs.add(to);
        }

        List<Entry> entries = new ArrayList<>();
        Set<Path> mapped = new HashSet<>();
        Files.walkFileTree(from, new SimpleFileVisitor<>() {
            @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                requirePlain(dir, attrs);
                if (!dir.equals(from)) add(dir, from.relativize(dir), true);
                return FileVisitResult.CONTINUE;
            }

            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                requirePlain(file, attrs);
                if (!attrs.isRegularFile()) throw new IOException("Only regular files can be copied: " + file);
                String name = prefix + file.getFileName();
                if (!prefix.isEmpty() && name.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(?:\\..*)?")) {
                    throw new IOException("The prefix creates a reserved Windows filename: " + name);
                }
                try {
                    add(file, from.relativize(file.resolveSibling(name)), false);
                } catch (InvalidPathException ex) {
                    throw new IOException("The prefix creates an invalid filename.", ex);
                }
                return FileVisitResult.CONTINUE;
            }

            private void add(Path file, Path relative, boolean directory) throws IOException {
                if (!mapped.add(relative)) {
                    throw new IOException("The prefix creates a collision: " + relative);
                }
                entries.add(new Entry(file, relative, directory));
            }
        });

        if (!confirm.getAsBoolean()) return false;
        // Check every destination again after the prompt before creating anything.
        for (Path to : outputs) checkTarget(from, to, List.of());
        for (Path to : outputs) {
            Files.createDirectories(to);
            for (Entry item : entries) {
                Path target = to.resolve(item.relative);
                checkDirectoryPath(target.getParent());
                if (item.directory) {
                    Files.createDirectory(target);
                } else {
                    if (!item.source.toRealPath().equals(item.source)) {
                        throw new IOException("The source changed during the copy: " + item.source);
                    }
                    try (InputStream in = Files.newInputStream(item.source, LinkOption.NOFOLLOW_LINKS)) {
                        // No REPLACE_EXISTING: a late conflict still cannot overwrite a file.
                        Files.copy(in, target);
                    }
                }
            }
        }
        return true;
    }

    private static void checkTarget(Path from, Path to, List<Path> outputs) throws IOException {
        if (overlap(from, to) || outputs.stream().anyMatch(path -> overlap(path, to))) {
            throw new IOException("Source and destination folders cannot match or contain one another.");
        }
        if (checkDirectoryPath(to)) {
            try (var contents = Files.newDirectoryStream(to)) {
                if (contents.iterator().hasNext()) {
                    throw new IOException("Choose a new or empty destination; existing files are never overwritten: " + to);
                }
            }
        }
    }

    private static boolean overlap(Path a, Path b) {
        return a.startsWith(b) || b.startsWith(a);
    }

    private static void requirePlain(Path path, BasicFileAttributes attrs) throws IOException {
        if (attrs.isSymbolicLink() || attrs.isOther() || !path.toRealPath().equals(path)) {
            throw new IOException("Links and redirected paths are not supported: " + path);
        }
    }

    /** Check the whole path, including existing ancestors; false means the tail is absent. */
    private static boolean checkDirectoryPath(Path path) throws IOException {
        Path current = path.getRoot();
        for (Path part : path) {
            current = current.resolve(part);
            try {
                BasicFileAttributes attrs = Files.readAttributes(current, BasicFileAttributes.class,
                                                                  LinkOption.NOFOLLOW_LINKS);
                requirePlain(current, attrs);
                if (!attrs.isDirectory()) throw new IOException("Not a directory: " + current);
            } catch (NoSuchFileException ex) {
                return false;
            } catch (AccessDeniedException ex) {
                throw new IOException("Cannot inspect folder: " + current, ex);
            }
        }
        return true;
    }
}
