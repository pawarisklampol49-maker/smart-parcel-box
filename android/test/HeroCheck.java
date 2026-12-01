package com.parcelbox.owner;

final class HeroCheck {
    public static void main(String[] args) {
        check(Hero.of("Stopped", 1, 1), Hero.OFFLINE);
        check(Hero.of("Cannot reach the broker, retrying", 1, 0), Hero.CONNECTING);
        check(Hero.of("Connected", -1, -1), Hero.WAITING);
        check(Hero.of("Connected", 1, 1), Hero.ALARM);
        check(Hero.of("Connected", 0, 1), Hero.ALARM);
        check(Hero.of("Connected", 0, 0), Hero.UNLOCKED);
        check(Hero.of("Connected", 1, -1), Hero.LOCKED);

        check(Hero.CONNECTING.subtitle("Reconnecting...", -1, -1), "Reconnecting...");
        check(Hero.LOCKED.subtitle("Connected", 0, 1), "Lid closed · Parcel inside");
        check(Hero.LOCKED.subtitle("Connected", 1, -1), "Lid open");
        check(Hero.LOCKED.subtitle("Connected", -1, 0), "No parcel inside");
        check(Hero.LOCKED.subtitle("Connected", -1, -1), "Everything is quiet");
        check(Hero.UNLOCKED.subtitle("Connected", 1, 0), "Empty, stays unlocked");
        check(Hero.UNLOCKED.subtitle("Connected", 0, 1), "Locks when the lid closes");
        check(Hero.UNLOCKED.subtitle("Connected", 1, -1), "Locks again when the lid closes");
        System.out.println("HeroCheck passed");
    }

    private static void check(Object got, Object want) {
        if (!want.equals(got)) throw new AssertionError("want " + want + ", got " + got);
    }
}
