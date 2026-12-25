import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

public class FolderCopierSmoke {
    @FunctionalInterface interface Attempt { void run() throws IOException; }

    static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    static void blocked(String label, Attempt attempt) throws IOException {
        try { attempt.run(); }
        catch (IOException expected) { return; }
        throw new AssertionError("Not blocked: " + label);
    }

    public static void main(String[] args) throws IOException {
        Path root = Files.createTempDirectory("folder-copier-fixture-");
        try {
            Path source = Files.createDirectories(root.resolve("source/nested")).getParent();
            Files.writeString(source.resolve("hello.txt"), "synthetic sample");
            Files.write(source.resolve("nested/bytes.bin"), new byte[] {0, 7, 42, -1});
            Files.createDirectory(source.resolve("empty"));
            Path first = root.resolve("new/first");
            Path second = Files.createDirectory(root.resolve("second"));

            check(!FolderCopier.copy(source, List.of(first, second), "copy-", () -> false), "cancel result");
            check(Files.notExists(first.getParent()), "cancel does not make parents");
            try (var files = Files.list(second)) {
                check(files.findAny().isEmpty(), "cancel leaves destination empty");
            }

            check(FolderCopier.copy(source, List.of(first, second), "copy-", () -> true), "copy result");
            for (Path target : List.of(first, second)) {
                check(Files.mismatch(source.resolve("hello.txt"), target.resolve("copy-hello.txt")) == -1,
                      "same file contents");
                check(Files.mismatch(source.resolve("nested/bytes.bin"), target.resolve("nested/copy-bytes.bin")) == -1,
                      "nested binary file contents");
                check(Files.isDirectory(target.resolve("empty")), "empty directory copied");
            }

            Path another = root.resolve("untouched");
            Files.writeString(first.resolve("copy-hello.txt"), "existing destination fixture");
            blocked("nonempty destination", () -> FolderCopier.copy(source, List.of(another, first), "copy-",
                    () -> { throw new AssertionError("should not prompt"); }));
            check(Files.notExists(another), "all destinations checked before writing");
            check(Files.readString(first.resolve("copy-hello.txt")).equals("existing destination fixture"),
                  "destination bytes preserved");
            check(Files.readString(source.resolve("hello.txt")).equals("synthetic sample"), "source preserved");

            blocked("same folder", () -> FolderCopier.copy(source, List.of(source), "", () -> true));
            blocked("nested in source", () -> FolderCopier.copy(source, List.of(source.resolve("target")), "", () -> true));
            blocked("overlapping destinations", () -> FolderCopier.copy(source, List.of(another, another.resolve("child")), "", () -> true));
            blocked("file as source", () -> FolderCopier.copy(source.resolve("hello.txt"), List.of(another), "", () -> true));
            blocked("invalid file prefix", () -> FolderCopier.copy(source, List.of(another), "bad/prefix", () -> true));
            Files.createDirectory(source.resolve("copy-hello.txt"));
            blocked("file/directory prefix collision", () -> FolderCopier.copy(source, List.of(another), "copy-",
                    () -> { throw new AssertionError("should not prompt"); }));
            check(Files.notExists(another), "rejected cases write nothing");
            Files.delete(source.resolve("copy-hello.txt"));

            // Simulate a conflict appearing while the operator reads the confirmation.
            blocked("late conflict", () -> FolderCopier.copy(source, List.of(another), "", () -> {
                try {
                    Files.createDirectory(another);
                    Files.writeString(another.resolve("hello.txt"), "late existing data");
                } catch (IOException e) { throw new AssertionError(e); }
                return true;
            }));
            check(Files.readString(another.resolve("hello.txt")).equals("late existing data"), "late bytes preserved");
            System.out.println("PASS: multiple destinations, nested files and prefix, cancel/no writes, conflicts, overlap, invalid input, late conflict");
        } finally {
            // The test owns this newly-created directory; no source from outside the fixture is used.
            try (var files = Files.walk(root)) {
                for (Path item : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(item);
            }
        }
    }
}
