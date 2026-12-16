package com.s3g.trkr;

/** A rectangular clipboard with the cell data and timed visits on its selected planes. */
final class GridClipboard {
    static final int ALL_PLANES = (1 << Pattern.PLANES) - 1, MICROTIME = 1 << Pattern.PLANES;

    static final class Area {
        final int x, y, width, height;

        Area(int first, int last) {
            int x1 = first % Pattern.COLS, x2 = last % Pattern.COLS;
            int y1 = first / Pattern.COLS, y2 = last / Pattern.COLS;
            x = Math.min(x1, x2);
            y = Math.min(y1, y2);
            width = Math.abs(x2 - x1) + 1;
            height = Math.abs(y2 - y1) + 1;
        }

        int first() { return y * Pattern.COLS + x; }
        int last() { return (y + height - 1) * Pattern.COLS + x + width - 1; }
        boolean contains(int cell) {
            int col = cell % Pattern.COLS, row = cell / Pattern.COLS;
            return col >= x && col < x + width && row >= y && row < y + height;
        }
    }

    final Area area;
    final int planes;
    final boolean cut;
    private final Pattern snapshot, source;
    private final int revision, lane;

    GridClipboard(Pattern source, Area area, int planes, boolean cut, int revision) {
        this(source, area, planes, cut, revision, 0);
    }

    GridClipboard(Pattern source, Area area, int planes, boolean cut, int revision, int lane) {
        this.source = source;
        snapshot = new Pattern(source);
        this.area = area;
        this.planes = planes;
        this.cut = cut;
        this.revision = revision;
        this.lane = lane;
    }

    boolean timingOnly() { return planes == MICROTIME; }

    boolean includes(int plane) { return (planes & (1 << plane)) != 0; }
    boolean from(Pattern pattern) {
        return source == pattern;
    }

    boolean fits(Pattern target, int anchor) {
        return anchor >= 0 && anchor < Pattern.CELLS
            && anchor % Pattern.COLS + area.width <= target.gridSize()
            && anchor / Pattern.COLS + area.height <= target.gridSize();
    }

    /** Returns an error for a rejected edit. The target changes only on success. */
    String paste(Pattern target, int anchor, int currentRevision) {
        if (!fits(target, anchor)) return "Choose a destination that fits the grid";
        if (cut && (target != source || currentRevision != revision)) return "The cut source changed. Select and cut it again";

        int offset = anchor - area.first();
        if (timingOnly()) {
            if (cut) clearMicrotime(target, area);
            for (int row = 0; row < area.height; ++row) {
                int start = area.first() + row * Pattern.COLS;
                for (int cell = start; cell < start + area.width; ++cell)
                    target.setCellMicrotime(cell + offset, snapshot.editableCellMicrotime(lane, cell));
            }
            return null;
        }
        Pattern next = new Pattern(target);
        for (int plane = 0; plane < Pattern.PLANES; ++plane) {
            if (!includes(plane)) continue;
            for (int group = 0; group < Pattern.GROUPS; ++group)
                if (!appendVisits(next, plane, group, offset)) return "A head would exceed 256 visits";
            if (cut) clearCells(next, plane, area);
            copyCells(next, plane, offset);
        }
        if (includes(0) && !copyTriggerLocks(next, offset)) return "The paste would exceed the cell-lock limit";
        System.arraycopy(next.values, 0, target.values, 0, next.values.length);
        for (int plane = 0; plane < Pattern.PLANES; ++plane)
            System.arraycopy(next.locks[plane], 0, target.locks[plane], 0, Pattern.MASK_WORDS);
        return null;
    }

    static void clearMicrotime(Pattern pattern, Area area) {
        for (int row = 0; row < area.height; ++row) {
            int start = area.first() + row * Pattern.COLS;
            for (int cell = start; cell < start + area.width; ++cell) pattern.setCellMicrotime(cell, 0);
        }
    }

    static void delete(Pattern pattern, Area area, int planes) {
        for (int plane = 0; plane < Pattern.PLANES; ++plane) {
            if ((planes & (1 << plane)) == 0) continue;
            for (int group = 0; group < Pattern.GROUPS; ++group) removeVisits(pattern, plane, group, area);
            clearCells(pattern, plane, area);
        }
    }

    private static int removeVisits(Pattern pattern, int plane, int group, Area area) {
        int base = pattern.head(plane, group), count = 0;
        for (int i = 0; i < pattern.length(plane, group); ++i) {
            int cell = pattern.pathCell(plane, group, i);
            if (area.contains(cell)) continue;
            pattern.copyVisit(plane, group, count++, pattern, i, cell);
        }
        pattern.values[base] = count;
        return count;
    }

    private boolean appendVisits(Pattern next, int plane, int group, int offset) {
        int base = next.head(plane, group);
        int count = cut ? removeVisits(next, plane, group, area) : next.length(plane, group);
        for (int i = 0; i < snapshot.length(plane, group); ++i) {
            int cell = snapshot.pathCell(plane, group, i);
            if (!area.contains(cell)) continue;
            if (count == Pattern.POINTS) return false;
            next.copyVisit(plane, group, count++, snapshot, i, cell + offset);
        }
        next.values[base] = count;
        return true;
    }

    private static void clearCells(Pattern next, int plane, Area area) {
        for (int row = 0; row < area.height; ++row) {
            int start = area.first() + row * Pattern.COLS;
            for (int cell = start; cell < start + area.width; ++cell) {
                next.set(plane, cell, 0);
                if (next.locked(plane, cell)) next.toggleLock(plane, cell);
                if (plane == 0) {
                    next.setGate(cell, false);
                    for (int group = 0; group < Pattern.GROUPS; ++group) {
                        next.setSlice(group, cell, 0);
                        next.setCellMicrotimeDefault(group, cell, 0);
                        next.clearVoiceLocks(group, cell);
                    }
                }
            }
        }
    }

    private void copyCells(Pattern next, int plane, int offset) {
        for (int row = 0; row < area.height; ++row) {
            int start = area.first() + row * Pattern.COLS;
            for (int cell = start; cell < start + area.width; ++cell) {
                int target = cell + offset;
                next.set(plane, target, snapshot.value(plane, cell));
                if (next.locked(plane, target) != snapshot.locked(plane, cell)) next.toggleLock(plane, target);
                if (plane == 0) {
                    next.setGate(target, snapshot.gate(cell));
                    for (int group = 0; group < Pattern.GROUPS; ++group) {
                        next.setSlice(group, target, snapshot.slice(group, cell));
                        next.setBlank(group, target, snapshot.blank(group, cell));
                        next.setCellMicrotimeDefault(group, target, snapshot.cellMicrotime(group, cell));
                    }
                }
            }
        }
    }

    private boolean copyTriggerLocks(Pattern next, int offset) {
        for (int row = 0; row < area.height; ++row) {
            int start = area.first() + row * Pattern.COLS;
            for (int cell = start; cell < start + area.width; ++cell) {
                for (int group = 0; group < Pattern.GROUPS; ++group) next.clearVoiceLocks(group, cell + offset);
            }
        }
        for (int i = 0; i < snapshot.values[Pattern.LOCK_COUNT]; ++i) {
            int key = snapshot.values[Pattern.LOCK_BASE + i * 2];
            int route = key / Pattern.LOCK_FIELDS, cell = route % Pattern.CELLS;
            if (area.contains(cell) && !next.setPackedVoiceLock(route / Pattern.CELLS, cell + offset, key % Pattern.LOCK_FIELDS,
                    snapshot.values[Pattern.LOCK_BASE + i * 2 + 1])) return false;
        }
        return true;
    }
}
