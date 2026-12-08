package com.s3g.trkr;

/** One reversible edit in the working pattern. Only table state is applied. */
final class TableHistory {
    private Pattern current, undo, redo;

    void reset(Pattern pattern) {
        current = new Pattern(pattern);
        undo = redo = null;
    }

    void record(Pattern pattern, boolean continuing) {
        if (current.sameTables(pattern)) return;
        if (!continuing || undo == null) undo = current;
        current = new Pattern(pattern);
        redo = null;
    }

    boolean canUndo() { return undo != null; }
    boolean canRedo() { return redo != null; }

    boolean undo(Pattern pattern) {
        if (!canUndo()) return false;
        redo = current;
        current = undo;
        undo = null;
        pattern.copyTables(current);
        return true;
    }

    boolean redo(Pattern pattern) {
        if (!canRedo()) return false;
        undo = current;
        current = redo;
        redo = null;
        pattern.copyTables(current);
        return true;
    }
}
