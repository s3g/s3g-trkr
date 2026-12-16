package com.s3g.trkr;

/** In native Medium material-table order. */
enum MediumMaterial {
    DEEP_BRONZE("Deep Bronze"),
    TIERED_BRONZE("Tiered Bronze"),
    BROAD_BRONZE("Broad Bronze"),
    BRIGHT_BRONZE("Bright Bronze"),
    CARBON("Carbon Laminate"),
    GLASS("Glass Plate"),
    STEEL("Steel Shell"),
    ALUMINUM("Aluminum Plate"),
    PORCELAIN("Porcelain Shell"),
    EARTHENWARE("Earthenware"),
    SPRUCE("Spruce Plate"),
    TENSIONED_SKIN("Tensioned Skin"),
    LOADED_MEMBRANE("Loaded Membrane"),
    COUPLED_MEMBRANE("Coupled Membrane"),
    CAVITY_MEMBRANE("Cavity Membrane"),
    LOOSE_MEMBRANE("Loose Membrane");

    final String label;
    MediumMaterial(String label) { this.label = label; }
    static final String[] NAMES = java.util.Arrays.stream(values()).map(v -> v.label).toArray(String[]::new);
}
