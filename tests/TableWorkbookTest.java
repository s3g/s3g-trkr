package com.s3g.trkr;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class TableWorkbookTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        Pattern source = new Pattern(GridMigrationTest.store(new HashMap<>()));
        source.setGridSize(12);
        source.setGate(0, false);
        int l12 = 11 * Pattern.COLS + 11;
        source.set(0, l12, 49);
        source.set(1, l12, 117);
        source.set(2, l12, 68);
        source.set(3, l12, Burst.FIRST_FX + 7);
        source.setSlice(3, l12, 127);
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        TableWorkbook.write(data, source);
        Pattern target = new Pattern(source);
        target.setGridSize(16);
        target.set(0, 255, 88);
        target.setVoiceLock(0, 0, VoicePatch.CUTOFF, 1377);
        int path = target.pathCell(0, 0, 0);
        TableWorkbook.Edit edit = TableWorkbook.read(new ByteArrayInputStream(data.toByteArray()), 8);
        check(edit.count == 9 * 12 * 12 && edit.size == 12, "12x12 workbook includes every table");
        edit.apply(target);
        check(!target.gate(0) && target.value(0, l12) == 49 && target.value(1, l12) == 117
            && target.value(2, l12) == 68 && target.value(3, l12) == Burst.FIRST_FX + 7
            && target.slice(3, l12) == 127, "one-based slices, FX labels and whole-number planes round-trip");
        check(target.value(0, 255) == 88 && target.pathCell(0, 0, 0) == path
            && target.voiceLock(0, 0, VoicePatch.CUTOFF) == 1377, "outside values, paths and locks survive import");
        Pattern archived = Pattern.fromSnapshot(source, target.snapshot());
        check(archived.gridSize() == 12 && archived.slice(3, l12) == 127, "12x12 is saved in pattern snapshots");

        int priorChance = target.value(2, 0);
        TableWorkbook.read(new ByteArrayInputStream(edited("<c r=\"L12\"><f>100-13</f><v>87</v></c>")), 12)
            .apply(target);
        check(target.gate(0) && target.value(2, l12) == 87 && target.value(2, 0) == priorChance,
            "resaved relationships, shared strings, saved formula results and blank cells import correctly");
        reject(edited("<c r=\"A1\"><v>101</v></c>"), "Chance!A1");
        reject(edited("<c r=\"A1\"><f>62</f></c>"), "formula results");
        reject(edited("<c r=\"M12\"><v>80</v></c>"), "outside the 12");
        if (args.length > 0) {
            try (FileOutputStream out = new FileOutputStream(new File(args[0], TableWorkbook.NAME))) {
                out.write(data.toByteArray());
            }
        }
        if (args.length > 1) {
            TableWorkbook.Edit external = TableWorkbook.read(new FileInputStream(args[1]), 16);
            external.apply(target);
            check(external.size == 12 && !target.gate(0) && target.value(2, l12) == 73,
                "the externally authored workbook imports its saved formula and rest");
        }
        intermediateSizes();
        System.out.println("TRKR workbook values, grid recall, shared strings and sparse imports passed");
    }

    private static void intermediateSizes() throws IOException {
        for (int size : new int[]{10, 14}) {
            Pattern source = new Pattern();
            source.setGridSize(size);
            int corner = (size - 1) * Pattern.COLS + size - 1;
            source.set(2, corner, 77);
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            TableWorkbook.write(data, source);
            TableWorkbook.Edit edit = TableWorkbook.read(new ByteArrayInputStream(data.toByteArray()), 16);
            check(edit.size == size && edit.count == 9 * size * size, "the workbook includes only the active cells");
            Pattern target = new Pattern();
            target.set(2, corner + 1, 81);
            edit.apply(target);
            check(target.gridSize() == size && target.value(2, corner) == 77
                && target.value(2, corner + 1) == 81, "workbooks recall both new sizes and preserve cells outside the grid");
        }
    }

    private static void reject(byte[] data, String message) throws Exception {
        try {
            TableWorkbook.read(new ByteArrayInputStream(data), 12);
            throw new AssertionError("invalid workbook accepted");
        } catch (IOException invalid) { check(invalid.getMessage().contains(message), invalid.getMessage()); }
    }

    private static byte[] edited(String chance) throws IOException {
        String main = " xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"";
        String rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(data)) {
            entry(zip, "_rels/.rels", "<Relationships><Relationship Type=\"" + rel
                + "/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
            entry(zip, "xl/workbook.xml", "<workbook" + main + " xmlns:r=\"" + rel + "\"><sheets>"
                + "<sheet name=\"Chance\" sheetId=\"2\" r:id=\"second\"/>"
                + "<sheet name=\"Rhythm\" sheetId=\"1\" r:id=\"first\"/></sheets></workbook>");
            entry(zip, "xl/_rels/workbook.xml.rels", "<Relationships>"
                + "<Relationship Type=\"" + rel + "/worksheet\" Id=\"first\" Target=\"/xl/worksheets/rhythm.xml\"/>"
                + "<Relationship Type=\"" + rel + "/worksheet\" Id=\"second\" Target=\"worksheets/chance.xml\"/>"
                + "<Relationship Type=\"" + rel + "/sharedStrings\" Id=\"strings\" Target=\"sharedStrings.xml\"/></Relationships>");
            entry(zip, "xl/sharedStrings.xml", "<sst" + main + "><si><r><t>X</t></r></si></sst>");
            entry(zip, "xl/worksheets/rhythm.xml", "<worksheet" + main + "><sheetData><row r=\"1\">"
                + "<c r=\"A1\" t=\"s\"><v>0</v></c></row></sheetData></worksheet>");
            entry(zip, "xl/worksheets/chance.xml", "<worksheet" + main + "><sheetData><row>"
                + chance + "</row></sheetData></worksheet>");
        }
        return data.toByteArray();
    }

    private static void entry(ZipOutputStream zip, String path, String xml) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(xml.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
