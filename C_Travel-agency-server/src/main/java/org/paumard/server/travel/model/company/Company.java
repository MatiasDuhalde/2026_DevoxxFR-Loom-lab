package org.paumard.server.travel.model.company;

import java.util.Objects;

public record Company(String name, String tag) {

    public Company {
        Objects.requireNonNull(name);
        Objects.requireNonNull(tag);
    }

}
