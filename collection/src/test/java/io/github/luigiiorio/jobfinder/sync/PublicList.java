package io.github.luigiiorio.jobfinder.sync;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.company.AtsType;

/**
 * A list of companies that somebody publishes as a CSV file, with the name of the job board in one of its columns. The ones on job
 * boards that JobFinder does not read are skipped: they come in on their own the day their name is in AtsType.
 *
 * @param row     what a line says. Null for a line without a company
 */
record PublicList(String name, String address, Function<List<String>, Row> row) implements CompanySource {

    /** @param page the address of its page of jobs, or only the last part of it */
    record Row(String jobBoard, String page, String name) {
    }

    @Override
    public Map<CompanyAddress, String> companies(FileCache files) {
        Map<CompanyAddress, String> companies = new LinkedHashMap<>();
        for (String line : files.lines(address, name.replaceAll("\\W+", "-") + ".csv")) {
            Row company = row.apply(cells(line));
            if (company != null) {
                jobBoardNamed(company).ifPresent(type -> companies.putIfAbsent(CompanyAddress.of(type, slug(type, company.page())), company.name()));
            }
        }
        return companies;
    }

    /** On Teamtailor every company has its own site: its name there is the whole host. On Personio it is the first part of it ("acme.jobs.personio.de"). */
    private static String slug(AtsType type, String page) {
        String host = page.replaceFirst("^https?://", "").replaceFirst("/.*", "");
        return switch (type) {
            case TEAMTAILOR -> host;
            case PERSONIO -> host.replaceFirst("\\.jobs\\.personio\\..*", "");
            default -> page.contains("://") ? WebIndex.slugOf(page) : page;
        };
    }

    private static Optional<AtsType> jobBoardNamed(Row row) {
        if (row.page().startsWith("https://jobs.eu.lever.co/")) {
            return Optional.of(AtsType.LEVER_EUROPE); // the lists say only "lever"
        }
        return Stream.of(AtsType.values()).filter(type -> type.name().equalsIgnoreCase(row.jobBoard())).findFirst();
    }

    /** One line of a CSV file: a value with a comma is between quotes, and a quote inside it is written twice. */
    static List<String> cells(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ',' && !quoted) {
                cells.add(cell.toString().strip());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(cell.toString().strip());
        return cells;
    }
}
