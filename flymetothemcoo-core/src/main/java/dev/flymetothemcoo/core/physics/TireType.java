package dev.flymetothemcoo.core.physics;

public enum TireType {
    DEFAULT, ROAD, RACE, OFFROAD, SNOW;

    public enum Surface {
        HARD(1, 1.10f, .90f, .88f), DIRT(.82f, .63f, .98f, .80f),
        GRAVEL(.72f, .54f, .96f, .76f), SAND(.64f, .45f, .92f, .66f),
        MUD(.56f, .38f, .88f, .62f), SNOW(.48f, .30f, .66f, .95f),
        ICE(.24f, .16f, .31f, .64f), BLUE_ICE(.18f, .12f, .24f, .54f);

        private final float road, race, offroad, snow;
        Surface(float road, float race, float offroad, float snow) {
            this.road = road;
            this.race = race;
            this.offroad = offroad;
            this.snow = snow;
        }
    }

    public float grip(Surface s) {
        return switch (this) {
            case DEFAULT, ROAD -> s.road;
            case RACE -> s.race;
            case OFFROAD -> s.offroad;
            case SNOW -> s.snow;
        };
    }
}
