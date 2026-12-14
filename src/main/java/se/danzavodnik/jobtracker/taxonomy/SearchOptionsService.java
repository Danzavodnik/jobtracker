package se.danzavodnik.jobtracker.taxonomy;

import org.springframework.stereotype.Service;
import se.danzavodnik.jobtracker.taxonomy.dto.SearchOptions;
import se.danzavodnik.jobtracker.taxonomy.dto.SearchOptions.Option;
import se.danzavodnik.jobtracker.taxonomy.dto.SearchOptions.RegionOption;

import java.text.Collator;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Bygger listorna till sökfiltren och sparar dem i minnet (en cache).
 *
 * Listorna ändras nästan aldrig – Sverige får sällan nya kommuner – så det vore slöseri att fråga
 * taxonomi-API:et vid varje sidladdning. De hämtas första gången någon behöver dem och sedan
 * på nytt när cacheTtl har gått ut.
 */
@Service
public class SearchOptionsService {

    // Svensk sortering: Å, Ä och Ö hamnar sist, inte bland A och O
    private static final Comparator<String> SWEDISH = Collator.getInstance(Locale.of("sv", "SE"))::compare;

    private final TaxonomyClient client;
    private final TaxonomyProperties properties;
    private final Clock clock;

    private volatile SearchOptions cached;
    private volatile Instant cachedAt;

    public SearchOptionsService(TaxonomyClient client, TaxonomyProperties properties, Clock clock) {
        this.client = client;
        this.properties = properties;
        this.clock = clock;
    }

    public SearchOptions getOptions() {
        SearchOptions current = cached;
        if (current != null && cachedAt.plus(properties.cacheTtl()).isAfter(Instant.now(clock))) {
            return current;
        }
        // synchronized: om tio användare laddar sidan samtidigt efter en omstart ska bara ett anrop göras
        synchronized (this) {
            if (cached == null || !cachedAt.plus(properties.cacheTtl()).isAfter(Instant.now(clock))) {
                cached = load();
                cachedAt = Instant.now(clock);
            }
            return cached;
        }
    }

    private SearchOptions load() {
        return new SearchOptions(
                groupMunicipalitiesByRegion(client.regions(), client.municipalities()),
                toOptions(client.concepts("worktime-extent")),
                toOptions(client.concepts("employment-type")));
    }

    /**
     * Kopplar ihop kommuner med sina län. De två första siffrorna i kommunkoden är länskoden:
     * Uppsala kommun har kod 0380 och ligger i Uppsala län, som har kod 03.
     * Utländska regioner saknar länskod och sorteras bort.
     */
    static List<RegionOption> groupMunicipalitiesByRegion(List<TaxonomyConcept> regions,
                                                          List<TaxonomyConcept> municipalities) {
        Map<String, List<Option>> municipalitiesByRegionCode = municipalities.stream()
                .filter(m -> m.id() != null && m.label() != null
                        && m.municipalityCode() != null && m.municipalityCode().length() == 4)
                .collect(Collectors.groupingBy(
                        m -> m.municipalityCode().substring(0, 2),
                        Collectors.mapping(m -> new Option(m.id(), m.label()), Collectors.toList())));

        return regions.stream()
                .filter(r -> r.id() != null && r.label() != null && r.regionCode() != null)
                .map(r -> new RegionOption(r.id(), r.label(),
                        sorted(municipalitiesByRegionCode.getOrDefault(r.regionCode(), List.of()))))
                .sorted(Comparator.comparing(RegionOption::label, SWEDISH))
                .toList();
    }

    static List<Option> toOptions(List<TaxonomyConcept> concepts) {
        return sorted(concepts.stream()
                .filter(c -> c.id() != null && c.label() != null)
                .map(c -> new Option(c.id(), c.label()))
                .toList());
    }

    private static List<Option> sorted(List<Option> options) {
        return options.stream().sorted(Comparator.comparing(Option::label, SWEDISH)).toList();
    }
}
