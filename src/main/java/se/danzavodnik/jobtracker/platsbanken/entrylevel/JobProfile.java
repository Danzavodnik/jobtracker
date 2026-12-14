package se.danzavodnik.jobtracker.platsbanken.entrylevel;

/**
 * Färdiga sökprofiler för jobb utanför de egna färdigheterna.
 * Fritexten skickas till Platsbanken, där orden kombineras med ELLER (räcker att ett ord finns med).
 */
public enum JobProfile {

    ALL("Alla instegsjobb", "Alla annonser som passar filtren, nyaste först", null, false),
    TRAINEE("Trainee", "Traineetjänster enligt Platsbankens egen bedömning", null, true),
    JUNIOR("Junior", "Juniora roller inom alla områden", "junior", false),
    RETAIL("Butik", "Butiksbiträde, butikssäljare och kassa",
            "butiksbiträde butikssäljare butiksmedarbetare kassapersonal", false),
    WAREHOUSE("Lager och logistik", "Lagerarbete, plock och pack",
            "lagerarbetare lagermedarbetare lagerpersonal orderplockare", false),
    CONSTRUCTION("Bygg och fasadputs", "Putsare, murare och hantlangare inom bygg",
            "putsare fasadputs murare hantlangare grovarbetare byggarbetare", false),
    RESTAURANT("Restaurang och kök", "Disk, kök och servering",
            "diskare köksbiträde restaurangbiträde serveringspersonal", false),
    CLEANING("Städ", "Städ och lokalvård", "städare lokalvårdare", false);

    private final String label;
    private final String description;
    private final String query;
    private final boolean traineeOnly;

    JobProfile(String label, String description, String query, boolean traineeOnly) {
        this.label = label;
        this.description = description;
        this.query = query;
        this.traineeOnly = traineeOnly;
    }

    public String label() { return label; }
    public String description() { return description; }
    public String query() { return query; }
    public boolean traineeOnly() { return traineeOnly; }
}
