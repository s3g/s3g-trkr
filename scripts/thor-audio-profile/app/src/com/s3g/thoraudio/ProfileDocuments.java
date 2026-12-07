package com.s3g.thoraudio;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class ProfileDocuments extends DocumentsProvider {
    private static final String ROOT = "profiles";
    private static final String MIME = "text/x-shellscript";
    private static final String[] ROOT_COLUMNS = {
        Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_TITLE, Root.COLUMN_ICON,
        Root.COLUMN_FLAGS, Root.COLUMN_MIME_TYPES
    };
    private static final String[] DOCUMENT_COLUMNS = {
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
        Document.COLUMN_FLAGS, Document.COLUMN_SIZE
    };

    enum Profile {
        BYPASS("wired", "Wired EQ bypass.sh", "wired.sh"),
        FACTORY("factory", "Factory audio restart.sh", "factory.sh");

        final String id, name, asset;

        Profile(String id, String name, String asset) {
            this.id = id;
            this.name = name;
            this.asset = asset;
        }

        static Profile lookUp(String id) throws FileNotFoundException {
            for (Profile profile : values()) if (profile.id.equals(id)) return profile;
            throw new FileNotFoundException(id);
        }
    }

    @Override public boolean onCreate() { return true; }

    @Override public Cursor queryRoots(String[] projection) {
        MatrixCursor rows = new MatrixCursor(projection != null ? projection : ROOT_COLUMNS);
        rows.newRow().add(Root.COLUMN_ROOT_ID, ROOT).add(Root.COLUMN_DOCUMENT_ID, ROOT)
            .add(Root.COLUMN_TITLE, "Thor Audio").add(Root.COLUMN_ICON, R.drawable.ic_thor_audio)
            .add(Root.COLUMN_FLAGS, Root.FLAG_LOCAL_ONLY).add(Root.COLUMN_MIME_TYPES, MIME);
        return rows;
    }

    @Override public Cursor queryDocument(String id, String[] projection) throws FileNotFoundException {
        MatrixCursor rows = documents(projection);
        if (ROOT.equals(id)) {
            rows.newRow().add(Document.COLUMN_DOCUMENT_ID, ROOT).add(Document.COLUMN_DISPLAY_NAME, "Thor Audio")
                .add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR).add(Document.COLUMN_FLAGS, 0);
        } else addProfile(rows, Profile.lookUp(id));
        return rows;
    }

    @Override public Cursor queryChildDocuments(String parent, String[] projection, String sort)
            throws FileNotFoundException {
        if (!ROOT.equals(parent)) throw new FileNotFoundException(parent);
        MatrixCursor rows = documents(projection);
        for (Profile profile : Profile.values()) addProfile(rows, profile);
        return rows;
    }

    @Override public ParcelFileDescriptor openDocument(String id, String mode, CancellationSignal signal)
            throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("Profiles are read-only");
        Profile profile = Profile.lookUp(id);
        File folder = getContext().getCacheDir();
        try (InputStream input = getContext().getAssets().open(profile.asset)) {
            File copy = File.createTempFile("profile-", ".sh", folder);
            try {
                try (FileOutputStream output = new FileOutputStream(copy)) {
                    byte[] chunk = new byte[1024];
                    int bytes;
                    while ((bytes = input.read(chunk)) != -1) output.write(chunk, 0, bytes);
                }
                return ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY);
            } finally {
                copy.delete();
            }
        } catch (IOException error) {
            FileNotFoundException missing = new FileNotFoundException(profile.name);
            missing.initCause(error);
            throw missing;
        }
    }

    private MatrixCursor documents(String[] projection) {
        return new MatrixCursor(projection != null ? projection : DOCUMENT_COLUMNS);
    }

    private void addProfile(MatrixCursor rows, Profile profile) {
        rows.newRow().add(Document.COLUMN_DOCUMENT_ID, profile.id).add(Document.COLUMN_DISPLAY_NAME, profile.name)
            .add(Document.COLUMN_MIME_TYPE, MIME).add(Document.COLUMN_FLAGS, 0);
    }
}
