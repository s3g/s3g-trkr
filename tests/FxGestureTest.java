package com.s3g.trkr;

import static com.s3g.trkr.FxGesture.Direction.*;

final class FxGestureTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        int anchor = FxGesture.pack(200, 450);
        int left = FxGesture.pack(200, 650), right = FxGesture.pack(800, 650);
        FxGesture.Take take = new FxGesture.Take(1000, anchor);
        take.move(right, 999); // MotionEvents batched before REC was pressed.
        take.beginTouch(1160);
        take.move(left, 1160);
        take.move(right, 1320);
        FxGesture gesture = take.finish(1500);
        FxGesture.Playback loop = new FxGesture.Playback(gesture, FWD, 1600, 0);

        check(gesture.duration == 500 && loop.point(1600) == anchor && loop.point(1740) == anchor,
            "recording starts from the current pointer and holds until touch");
        check(loop.point(1760) == left && loop.point(1840) == FxGesture.pack(500, 650) && loop.point(1930) == right,
            "touch movement interpolates at the original speed and holds through release");
        check(loop.point(2099) != right && loop.point(2100) == anchor && loop.point(2340) == loop.point(1840),
            "the return blends into the anchor and wraps at the recorded duration");
        FxGesture.Playback resumed = new FxGesture.Playback(gesture, FWD, 4000, loop.phase(1840));
        check(resumed.point(4000) == loop.point(1840) && resumed.point(4080) == right,
            "resuming uses the same phase after arbitrary stopped time");

        FxGesture.Playback reverse = new FxGesture.Playback(gesture, REV, 0, 0);
        check(reverse.point(0) == right && reverse.point(260) == loop.point(1840) && reverse.point(340) == left,
            "reverse starts at the end point and retraces the path at its recorded speed");
        check(reverse.point(450) == anchor && reverse.point(499) != anchor && reverse.point(500) == right,
            "reverse closes the loop at the recorded period");
        FxGesture.Playback palindrome = new FxGesture.Playback(gesture, PALINDROME, 0, 0);
        check(palindrome.point(0) == anchor && palindrome.point(498) == right && palindrome.point(500) == right
            && palindrome.point(502) == right && palindrome.point(760) == palindrome.point(240)
            && palindrome.phase(999) == 999 && palindrome.phase(1000) == 0,
            "palindrome turns at the real endpoints and repeats over twice the duration");

        FxGesture.Playback redirected = loop.redirect(REV, 1840);
        check(redirected.point(1840) == loop.point(1840) && redirected.point(1880) == loop.point(1800),
            "live direction changes reverse along the path from the current point");
        FxGesture.Playback backLeg = redirected.redirect(PALINDROME, 1880);
        check(backLeg.point(1880) == redirected.point(1880) && backLeg.point(1920) == loop.point(1760),
            "switching to palindrome while reversing continues the same leg");
        FxGesture.Playback duringWrap = loop.redirect(REV, 2088);
        check(duringWrap.point(2088) == loop.point(2088) && duringWrap.point(2112) == right,
            "a direction change during the wrap starts from the blended pointer");
        check(FWD.next() == REV && REV.next() == PALINDROME && PALINDROME.next() == FWD && saved(-1) == FWD,
            "the directions cycle and unknown saved values default to forward");

        FxGesture restored = FxGesture.decode(gesture.encode());
        check(restored != null && restored.encode().equals(gesture.encode()), "saved motion round trips");
        check(FxGesture.decode(gesture.encode().substring(4)) == null && FxGesture.decode("..") == null,
            "malformed motions are discarded");
        FxGesture shortTake = new FxGesture.Take(0, anchor).finish(0);
        check(shortTake.duration > 0 && new FxGesture.Playback(shortTake, FWD, 0, 0).point(321) == anchor,
            "a stationary tap remains playable");
        FxGesture longTake = new FxGesture.Take(0, anchor).finish(FxGesture.MAX_MS + 600);
        check(longTake.duration == FxGesture.MAX_MS && FxGesture.decode(longTake.encode()) != null,
            "the longest take stays within the sample and storage bounds");
        System.out.println("TRKR XY gesture timing, directions, closure, resume and storage checks passed");
    }
}
