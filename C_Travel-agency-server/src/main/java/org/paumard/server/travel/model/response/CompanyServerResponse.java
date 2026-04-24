package org.paumard.server.travel.model.response;

import io.helidon.http.Status;
import io.helidon.webclient.api.HttpClientResponse;
import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;
import org.paumard.server.travel.model.flight.Flight;

public sealed interface CompanyServerResponse {

    static CompanyServerResponse of(HttpClientResponse response) {
        if (response.status() == Status.OK_200) {
            try (JsonReader reader = Json.createReader(response.entity().inputStream())) {
                JsonObject jsonObject = reader.readObject();
                if (jsonObject.containsKey("multilegFlight")) {
                    return MultilegFlight.of(jsonObject);
                } else if (jsonObject.containsKey("flight")) {
                    return SimpleFlight.of(jsonObject);
                }
                return new NoFlight("No Flight available");
            }
        }
        String message = response.as(String.class);
        return new Error(message);
    }

    record SimpleFlight(Flight.SimpleFlight simpleFlight, int price) implements CompanyServerResponse {

        public SimpleFlight(String from, String to, int price) {
            Flight.SimpleFlight simpleFlight = new Flight.SimpleFlight(from, to);
            this(simpleFlight, price);
        }

        public static SimpleFlight of(JsonObject jsonObject) {
            JsonObject jsonFlight = jsonObject.getJsonObject("flight");
            String from = jsonFlight.getJsonObject("from").getString("name");
            String to = jsonFlight.getJsonObject("to").getString("name");
            int price = jsonObject.getInt("price");
            return new SimpleFlight(from, to, price);
        }
    }

    record MultilegFlight(Flight.MultilegFlight multilegFlight, int price) implements CompanyServerResponse {

        public MultilegFlight(String from, String via, String to, int price) {
            Flight.MultilegFlight multilegFlight = new Flight.MultilegFlight(from, via, to);
            this(multilegFlight, price);
        }

        public static MultilegFlight of(JsonObject jsonObject) {
            JsonObject jsonFlight = jsonObject.getJsonObject("multilegFlight");
            String from = jsonFlight.getJsonObject("from").getString("name");
            String to = jsonFlight.getJsonObject("to").getString("name");
            String via = jsonFlight.getJsonObject("via").getString("name");
            int price = jsonObject.getInt("price");
            return new MultilegFlight(from, via, to, price);
        }
    }

    record NoFlight(String message) implements CompanyServerResponse {
    }

    record Error(String message) implements CompanyServerResponse {
    }
}