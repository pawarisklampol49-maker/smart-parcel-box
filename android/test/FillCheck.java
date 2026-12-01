package com.parcelbox.owner;

final class FillCheck {
    public static void main(String[] args) {
        check(Tone.ofFill(Double.NaN), Tone.NONE);
        check(Tone.ofFill(0), Tone.OK);
        check(Tone.ofFill(69.9), Tone.OK);
        check(Tone.ofFill(70), Tone.WARN);
        check(Tone.ofFill(84.9), Tone.WARN);
        check(Tone.ofFill(85), Tone.ALERT);
        check(Tone.ofFill(100), Tone.ALERT);
        System.out.println("FillCheck passed");
    }

    private static void check(Tone got, Tone want) {
        if (want != got) throw new AssertionError("want " + want + ", got " + got);
    }
}
