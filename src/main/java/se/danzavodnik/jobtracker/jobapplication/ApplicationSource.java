package se.danzavodnik.jobtracker.jobapplication;

/**
 * Var jobbet kommer ifrån. Skillnaden mellan annonserade jobb och spontanansökningar
 * syns i underlaget till aktivitetsrapporten.
 */
public enum ApplicationSource {
    /** Inlagt för hand, t.ex. en annons från en annan sajt. */
    MANUAL,
    /** Importerat från Platsbanken. */
    PLATSBANKEN,
    /** Spontanansökan till en arbetsgivare, utan annons. */
    SPONTANEOUS
}
