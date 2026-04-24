package org.paumard.server.travel;

import io.helidon.common.uri.UriInfo;
import io.helidon.config.Config;
import io.helidon.http.Status;
import io.helidon.http.media.MediaContext;
import io.helidon.http.media.jsonb.JsonbSupport;
import io.helidon.http.media.jsonp.JsonpSupport;
import io.helidon.webclient.api.ClientUri;
import io.helidon.webclient.api.HttpClientResponse;
import io.helidon.webclient.api.WebClient;
import io.helidon.webserver.WebServer;
import io.helidon.webserver.http.HttpRouting;
import io.helidon.webserver.http.ServerRequest;
import io.helidon.webserver.staticcontent.StaticContentFeature;
import org.paumard.server.common.PropertiesUtils;
import org.paumard.server.common.ServerAddress;
import org.paumard.server.travel.model.city.Cities;
import org.paumard.server.travel.model.city.City;
import org.paumard.server.travel.model.company.Companies;
import org.paumard.server.travel.model.company.Company;
import org.paumard.server.travel.model.company.exception.CompanyErrorMessage;
import org.paumard.server.travel.model.dto.PricedTravelNoWeatherDTO;
import org.paumard.server.travel.model.dto.PricedTravelWithWeatherDTO;
import org.paumard.server.travel.model.flight.CompanyResponse;
import org.paumard.server.travel.model.flight.Flight;
import org.paumard.server.travel.model.response.CompanyServerResponse;
import org.paumard.server.travel.model.weather.Weather;
import org.paumard.server.travel.model.weather.WeatherAgencies;
import org.paumard.server.travel.model.weather.WeatherAgency;
import org.paumard.server.travel.model.weather.exception.WeatherErrorMessage;

import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.StructuredTaskScope;
import java.util.stream.Collectors;

@SuppressWarnings("preview")
public class TravelAgencyServer {

    private static ClientUri createCompanyServerURI(Properties properties) {
        return createClientUri(properties, "companies");
    }

    private static ClientUri createClientUri(Properties properties, String companies) {
        ServerAddress address = PropertiesUtils.getAddressForServer(properties, companies);
        UriInfo serverUriInfo = UriInfo.builder()
                .host(address.host())
                .port(address.port())
                .build();
        return ClientUri.create(serverUriInfo);
    }

    private static ClientUri createWeatherServerURI(Properties properties) {
        return createClientUri(properties, "weather-agencies");
    }

    private static QueryFlight queriedFlightFrom(ServerRequest request) {
        TravelRequest travelRequest = request.content().as(TravelRequest.class);
        City cityFrom = Cities.byName(travelRequest.from());
        City destinationCity = Cities.byName(travelRequest.to());
        return new QueryFlight(cityFrom, destinationCity);
    }

    private static Callable<CompanyResponse> companyQuery(ClientUri clientURI, Company company, QueryFlight flight) {
        return () -> {
            try (HttpClientResponse response = WebClient.builder()
                    .baseUri(clientURI).build()
                    .post("/company/" + company.tag())
                    .submit(flight)) {

                CompanyServerResponse companyServerResponse = CompanyServerResponse.of(response);
                return switch (companyServerResponse) {
                    case CompanyServerResponse.SimpleFlight(
                            Flight.SimpleFlight simpleFlight, int price
                    ) -> new CompanyResponse.Priced.PricedSimpleFlight(company, simpleFlight, price);
                    case CompanyServerResponse.MultilegFlight(
                            Flight.MultilegFlight multilegFlight, int price
                    ) -> new CompanyResponse.Priced.PricedMultilegFlight(company, multilegFlight, price);
                    case CompanyServerResponse.NoFlight(String message) ->
                            new CompanyResponse.Failed.NoFlight(company, message);
                    case CompanyServerResponse.Error(String message) ->
                            new CompanyResponse.Failed.Error(company, message);
                };
            }
        };
    }

    private static int getPrice(CompanyResponse.Priced priced) {
        return switch (priced) {
            case CompanyResponse.Priced.PricedSimpleFlight(Company _, Flight.SimpleFlight _, int price) -> price;
            case CompanyResponse.Priced.PricedMultilegFlight(Company _, Flight.MultilegFlight _, int price) -> price;
        };
    }

    static Callable<Weather> weatherQuery(ClientUri clientURI, WeatherAgency agency, City city) {
        return () -> {
            try (HttpClientResponse response = WebClient.builder()
                    .baseUri(clientURI).build()
                    .post("/weather/" + agency.tag())
                    .submit(city)) {
                if (response.status() == Status.OK_200) {
                    return response.as(Weather.class);
                } else {
                    throw new IllegalStateException("No weather from " + agency.name());
                }
            }
        };
    }

    void main() {

        Cities.readCitiesFrom("us-cities.txt");
        List<Company> companies = Companies.readCompaniesFrom("companies.txt");
        WeatherAgencies.readWeatherAgenciesFrom("weather-agencies.txt");

        Properties properties = PropertiesUtils.readPropertiesFrom("server.properties");
        ClientUri weatherServerUri = createWeatherServerURI(properties);
        ClientUri companyServerUri = createCompanyServerURI(properties);

        ServerAddress serverAddress = PropertiesUtils.getAddressForServer(properties, "travel-agency");
        HttpRouting.Builder routingBuilder = HttpRouting.builder();

        routingBuilder.get("/whoami", (_, res) -> res.send("Current thread: " + Thread.currentThread()));

        Cities.registerCities(routingBuilder);

        // FIXME: Start of the spaghetti code
        routingBuilder.post("/travel", (req, res) -> {
            // FIXME: Extracting the requested flight
            QueryFlight queryFlight = queriedFlightFrom(req);
            List<CompanyResponse.Priced> companyPricedTravels;
            List<Company> errorCompanies;
            // FIXME: Company for loop
            try (StructuredTaskScope<CompanyResponse, Void> companyScope = StructuredTaskScope.open(StructuredTaskScope.Joiner.awaitAll())) {
                List<CompanyTask> companySubtasks = companies.stream()
                        .map(company -> new CompanyTask(
                                company,
                                companyScope.fork(companyQuery(companyServerUri, company, queryFlight))))
                        .toList();

                companyScope.join();

                Map<Boolean, List<CompanyTask>> map = companySubtasks.stream()
                        .collect(Collectors.partitioningBy(
                                e -> e.task().state() == StructuredTaskScope.Subtask.State.SUCCESS
                                        && e.task().get() instanceof CompanyResponse.Priced));

                companyPricedTravels = map.get(true).stream()
                        .map(CompanyTask::task)
                        .map(StructuredTaskScope.Subtask::get)
                        .map(CompanyResponse.Priced.class::cast)
                        .toList();

                errorCompanies = map.get(false).stream()
                        .map(CompanyTask::company)
                        .toList();
            }

            // FIXME: best flight
            Optional<CompanyResponse.Priced> bestFlightOpt = companyPricedTravels.stream()
                    .min(Comparator.comparingInt(TravelAgencyServer::getPrice));
            if (bestFlightOpt.isPresent()) {
                CompanyResponse.Priced bestFlight = bestFlightOpt.orElseThrow();
                // FIXME: weather agencies for loop
                try (StructuredTaskScope<Weather, Weather> weatherScope = StructuredTaskScope.open(
                        StructuredTaskScope.Joiner.anySuccessfulOrThrow())) {

                    WeatherAgencies.weatherAgencies()
                            .forEach(weatherAgency -> weatherScope.fork(
                                    weatherQuery(weatherServerUri, weatherAgency, queryFlight.to()))
                            );

                    Weather weather = weatherScope.join();
                    PricedTravelWithWeatherDTO pricedTravelWithWeather =
                            new PricedTravelWithWeatherDTO(bestFlight, weather);
                    res.status(Status.OK_200).send(pricedTravelWithWeather);
                } catch (InterruptedException _) {
                    WeatherErrorMessage errorMessage = new WeatherErrorMessage("Weather not available");
                    PricedTravelNoWeatherDTO pricedTravelNoWeather =
                            new PricedTravelNoWeatherDTO(bestFlight, errorMessage);
                    res.status(Status.OK_200).send(pricedTravelNoWeather);
                }
                // FIXME: Weather scope end
            } else {
                CompanyErrorMessage errorMessage = new CompanyErrorMessage("No flight available", errorCompanies.toArray(Company[]::new));
                res.status(Status.NOT_FOUND_404).send(errorMessage);
            }
            // FIXME: Company scope end
        });
        // FIXME: Handler end

        WebServer webServer = WebServer.builder()
                .host(serverAddress.host()).port(serverAddress.port())
                .addFeature(
                        StaticContentFeature.builder()
                                .addClasspath(b -> b.location("/static-content").welcome("index.html").context("/"))
                                .build())
                .routing(routingBuilder)
                .mediaContext(MediaContext.builder()
                        .mediaSupportsDiscoverServices(false)
                        .addMediaSupport(JsonpSupport.create())
                        .addMediaSupport(JsonbSupport.create(Config.empty()))
                        .build())
                .build();

        webServer.start();
    }

    public record QueryFlight(City from, City to) {
    }

    public record TravelRequest(String from, String to) {
    }

    private record CompanyTask(Company company, StructuredTaskScope.Subtask<CompanyResponse> task) {
    }

}
