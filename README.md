# Folder Copier

A small, local Java Swing utility that copies a folder's contents into one or more **new or empty** destinations. It preserves subfolders and can add a prefix to file names, not folder names.

## Run from source

Install a **JDK 17 or newer**. Open a terminal at the repository root and run:

```text
mkdir build
javac --release 17 -d build FolderCopier_Program/src/FolderCopier.java FolderCopier_Program/src/FolderCopierFrame.java
java -cp build FolderCopierFrame
```

The historical alpha ZIPs and checked-in build output predate these safeguards. Build the current source; don't run the old compiled copies. No installer or other dependency is required.

## Copy a folder

1. Select the source folder. Choose one or more **new or empty** destinations outside it. The app copies the source's *contents* directly into each destination.
2. Leave the optional prefix blank or enter a filename prefix such as `backup-`.
3. Select **Start Copy**. If the selected folders are correct, confirm the copy. Canceling or closing that prompt creates nothing.

The app never replaces or deletes files. It rejects existing files, overlapping selections and symlinks/redirected paths. It copies contents, not original permissions or timestamps. Cancellation is only **before** copying begins. If it fails mid-copy, some new files may remain: inspect the destination and use a fresh empty folder to retry. Don't move files or links in either tree while the copy runs.

## Verify the safety checks

From the repository root, after compiling the app above:

```text
javac --release 17 -cp build -d build tests/FolderCopierSmoke.java
java -cp build FolderCopierSmoke
```

This smoke test uses disposable synthetic files only. It checks nested copy and prefixing, multiple destinations, cancellation, overlapping paths, existing destination data, and a conflict introduced during confirmation. Tested on Windows with JDK 21 targeting Java 17 bytecode.

[Static guide](docs/index.html) · [MIT license](LICENSE)
