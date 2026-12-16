package com.s3g.trkr;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

interface UsbMidiSwitch {
    String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";

    enum Result { SENT, START_SHIZUKU, WRONG_BACKEND, DENIED, FAILED, CANCELED }

    void enable(BooleanSupplier stillNeeded, Consumer<Result> complete);
    void close();
}
