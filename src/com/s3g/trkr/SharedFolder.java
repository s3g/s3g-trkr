package com.s3g.trkr;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.Collections;
import java.util.function.Predicate;

import static android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME;
import static android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID;
import static android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE;
import static android.provider.DocumentsContract.Document.COLUMN_SIZE;
import static android.provider.DocumentsContract.Document.MIME_TYPE_DIR;

/** The directory tree selected in Android Files and shared by imports and browser transfers. */
final class SharedFolder {
    static final String NAME = "s3g TRKR";
    private static final String[] COLUMNS = {COLUMN_DOCUMENT_ID, COLUMN_DISPLAY_NAME, COLUMN_MIME_TYPE, COLUMN_SIZE};
    final Uri tree, root;
    private final ContentResolver resolver;

    static final class Entry {
        final Uri uri;
        final String name;
        final boolean directory;
        final long bytes;

        Entry(Uri uri, String name, String mime, long bytes) {
            this.uri = uri;
            this.name = name;
            directory = MIME_TYPE_DIR.equals(mime);
            this.bytes = bytes;
        }

        boolean hasExtension(String extension) {
            return !directory && name.toLowerCase(Locale.ROOT).endsWith(extension);
        }

        boolean supported() {
            return hasExtension(".wav") || hasExtension(".trkr") || hasExtension(".trkrpack") || hasExtension(".xlsx");
        }
    }

    SharedFolder(ContentResolver resolver, Uri tree, Uri root) {
        this.resolver = resolver;
        this.tree = tree;
        this.root = root;
    }

    static SharedFolder choose(ContentResolver resolver, Uri tree) throws IOException {
        Uri selected = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        SharedFolder parent = new SharedFolder(resolver, tree, selected);
        Entry details;
        try (Cursor cursor = resolver.query(selected, COLUMNS, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) throw new FileNotFoundException("The selected folder is unavailable.");
            details = parent.entry(cursor);
        }
        if (!details.directory) throw new IOException("Choose a directory in Android Files.");
        if (details.name.equalsIgnoreCase(NAME)) return parent;
        return new SharedFolder(resolver, tree, parent.directory(selected, NAME));
    }

    synchronized List<Entry> list(Uri directory) throws IOException {
        return list(directory, entry -> entry.directory || entry.supported());
    }

    synchronized List<Entry> recordings(String name) throws IOException {
        Uri directory = findDirectory(root, name);
        return directory == null ? Collections.emptyList()
            : list(directory, entry -> entry.hasExtension(".wav") || entry.hasExtension(".mp4"));
    }

    private List<Entry> list(Uri directory, Predicate<Entry> included) throws IOException {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(directory));
        List<Entry> entries = new ArrayList<>();
        try (Cursor cursor = resolver.query(children, COLUMNS, null, null, null)) {
            if (cursor == null) throw new FileNotFoundException("Cannot read this folder. Choose it again in Android Files.");
            while (cursor.moveToNext()) {
                Entry entry = entry(cursor);
                if (!entry.name.startsWith(".") && included.test(entry)) entries.add(entry);
            }
        }
        entries.sort(Comparator.comparing((Entry entry) -> !entry.directory)
            .thenComparing(entry -> entry.name, String.CASE_INSENSITIVE_ORDER));
        return entries;
    }

    synchronized void save(File staged, String name, String folder) throws IOException {
        Uri destination = root;
        if (!folder.isEmpty()) {
            for (String component : folder.split("/")) destination = directory(destination, component);
        }

        String extension = name.toLowerCase(Locale.ROOT);
        String mime = extension.endsWith(".wav") ? "audio/wav" : extension.endsWith(".mp4") ? "video/mp4"
            : extension.endsWith(".xlsx") ? TableWorkbook.MIME : "application/octet-stream";
        Uri target = create(destination, mime, availableName(destination, name));
        try {
            try (OutputStream output = resolver.openOutputStream(target, "w")) {
                if (output == null) throw new IOException("Cannot write " + name + ".");
                Files.copy(staged.toPath(), output);
            }
        } catch (IOException | RuntimeException failure) {
            try {
                if (!DocumentsContract.deleteDocument(resolver, target))
                    failure.addSuppressed(new IOException("Could not remove the incomplete copy."));
            } catch (IOException | RuntimeException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    private String availableName(Uri directory, String name) throws IOException {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(directory));
        Set<String> names = new HashSet<>();
        try (Cursor cursor = resolver.query(children, new String[]{COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (cursor == null) throw new FileNotFoundException("Cannot open the upload folder.");
            while (cursor.moveToNext()) {
                String existing = cursor.getString(0);
                if (existing != null) names.add(existing.toLowerCase(Locale.ROOT));
            }
        }
        int dot = name.lastIndexOf('.');
        String stem = name.substring(0, dot), extension = name.substring(dot);
        String candidate = name;
        for (int copy = 2; names.contains(candidate.toLowerCase(Locale.ROOT)); ++copy)
            candidate = stem + " (" + copy + ")" + extension;
        return candidate;
    }

    private Uri directory(Uri parent, String name) throws IOException {
        Uri existing = findDirectory(parent, name);
        return existing == null ? create(parent, MIME_TYPE_DIR, name) : existing;
    }

    private Uri findDirectory(Uri parent, String name) throws IOException {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(parent));
        try (Cursor cursor = resolver.query(children, COLUMNS, null, null, null)) {
            if (cursor == null) throw new FileNotFoundException("Cannot open the upload folder.");
            while (cursor.moveToNext()) {
                Entry entry = entry(cursor);
                if (entry.name.equals(name) && entry.directory) return entry.uri;
            }
        }
        return null;
    }

    private Uri create(Uri parent, String mime, String name) throws IOException {
        Uri document = DocumentsContract.createDocument(resolver, parent, mime, name);
        if (document == null) throw new IOException("Cannot create " + name + ".");
        return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getDocumentId(document));
    }

    private Entry entry(Cursor cursor) {
        String name = cursor.getString(1);
        return new Entry(DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0)),
            name == null ? "" : name, cursor.getString(2), cursor.isNull(3) ? -1 : cursor.getLong(3));
    }
}
