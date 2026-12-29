package io.github.luigiiorio.jobfinder.sync;

import java.util.regex.Pattern;

/**
 * The titles of a developer in the languages of our countries: "Webentwickler (m/w/d)", "Développeur Java", "Ingénieur logiciel".
 * In French and in the languages like it the job comes first and what it is about comes after, the opposite of English.
 */
final class ForeignDeveloperTitle {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

    /** What an engineer who writes code works on, as it is written in these languages. */
    private static final String CODE = "software|logiciels?|devops|sre|cloud|data|données|datos|dados|dati|big data|full[- ]?stack|back[- ]?end|front[- ]?end|web|mobile|"
            + "java|python|php|c\\+\\+|c#|\\.net|kubernetes|ia|ai|machine learning|ml|mlops|plateformes?";

    private static final String GERMAN = "(software|web|apps?|system|anwendungs|applikations|datenbank|daten|spiele|plattform|back[- ]?end|front[- ]?end|full[- ]?stack|mobile|"
            + "cloud|devops|ki|data|java|python|php|c\\+\\+|c#|\\.net)[- ]?(entwickl(er|ung)|programmier(er|ung)|ingenieur)\\w*"
            + "|entwickler(in|innen)?|programmierer(in|innen)?";

    private static final String FRENCH = "d[ée]velopp?eu(r|se)s?"
            + "|architecte (logiciels?|software)|ing[ée]nieure?s?\\W+((e|en|de|d|senior|junior|confirmée?|r&d|études?|et|h/f|f/h)\\W+)*(" + CODE + "|d[ée]veloppement (" + CODE + "|informatique))"
            + "|ing[ée]nierie (logicielle|des donn[ée]es)|[ée]tudes? (et|&) d[ée]veloppement|d[ée]veloppement (web|logiciels?|informatique|mobile|applicatif)";

    private static final String OTHERS = "desarrollador(a|es)?|programador(a|es)?|(ingenier[oa]|engenheir[oa]|ingegnere)\\W+((a|de|del|di)\\W+)*(" + CODE + ")"
            + "|sviluppat(ore|rice|ori)|programmat(ore|rice)|desenvolvedor(a|es)?"
            + "|(software|web|app|back[- ]?end|front[- ]?end|full[- ]?stack|java|\\.net|c#|php|python)?[- ]?ontwikkelaar|programist(a|ka)|in[żz]ynier (oprogramowania|danych|devops)"
            + "|(system|mjukvaru|webb?|backend|frontend|fullstack|app)?(utvecklare|udvikler|utvikler)|mjukvaruingenjör|ohjelmistokehittäjä|ohjelmistosuunnittelija";

    private static final Pattern DEVELOPER = Pattern.compile("(?<!\\w)(" + GERMAN + "|" + FRENCH + "|" + OTHERS + ")(?!\\w)", FLAGS);

    /** Who develops something else, or has another job with the developers. */
    private static final Pattern OTHER_JOB = Pattern.compile("(?<!\\w)(business|commercial\\w*|affaires|ventes?|negocios?|vertrieb\\w*|verkauf\\w*|sales|recruit\\w*|"
            + "hardware\\w*|ele[ck]tr\\w+|électr\\w+|mechani\\w+|mécani\\w+|maschinen\\w*|cnc|sps|plc|support|tests?|testeur|qa|qualit\\w+|consultante?|berater\\w*|"
            + "fonci[eè]re?|immobili\\w*|grands comptes|projets?|franchises?|vendita|vendite|produ[ck]t\\w*|produzione|producción|produção|vastgoed\\w*|"
            + "getriebe\\w*|fahrwerk\\w*|antrieb\\w*|konstruktion\\w*|verfahren\\w*|prozess\\w*|training\\w*|"
            + "manager\\w*|responsable|chef|directeur|directrice|\\w*leiter\\w*)(?!\\w)", FLAGS);

    private ForeignDeveloperTitle() {
    }

    static boolean matches(String title) {
        return DEVELOPER.matcher(title).find() && !OTHER_JOB.matcher(title).find();
    }
}
