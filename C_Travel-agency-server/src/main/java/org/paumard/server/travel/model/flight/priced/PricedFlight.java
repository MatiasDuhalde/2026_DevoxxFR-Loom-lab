package org.paumard.server.travel.model.flight.priced;

import org.paumard.server.travel.model.flight.Flight;

import java.util.Objects;

public record PricedFlight(Flight.SimpleFlight flight, int price) implements PricedTravel {

    public PricedFlight {
        Objects.requireNonNull(flight);
    }
}
