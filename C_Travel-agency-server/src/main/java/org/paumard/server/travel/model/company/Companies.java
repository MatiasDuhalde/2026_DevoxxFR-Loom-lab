package org.paumard.server.travel.model.company;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class Companies {

    private Companies() {
    }

    public static List<Company> readCompaniesFrom(String fileName) {
        try (Stream<String> lines = Files.lines(Path.of("files", fileName))) {
            return lines
                    .filter(line -> !line.startsWith("#"))
                    .filter(line -> !line.isEmpty())
                    .map(Companies::ofCompany)
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Company ofCompany(String line) {
        Pattern pattern = Pattern.compile("""
                (?<name>[ a-zA-Z]+) \
                (?<pricingStrategy>\\d+) \
                (?<flightAvailabilityRate>\\d+) \
                (?<tag>[a-z\\-]+) \
                (?<average>\\d+) \
                (?<dispersion>\\d+)$""");

        Matcher matcher = pattern.matcher(line);
        if (matcher.matches()) {
            String name = matcher.group("name");
            String tag = matcher.group("tag");
            return new Company(name, tag);
        }
        throw new AssertionError("Line [" + line + "] does not match");
    }
}
