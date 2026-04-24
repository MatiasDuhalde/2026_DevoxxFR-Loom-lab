package org.paumard.server.company.model;

import io.helidon.config.Config;
import io.helidon.http.media.MediaContext;
import io.helidon.http.media.jsonb.JsonbSupport;
import io.helidon.http.media.jsonp.JsonpSupport;
import io.helidon.webserver.WebServer;
import io.helidon.webserver.http.HttpRouting;
import io.helidon.webserver.staticcontent.StaticContentFeature;
import org.paumard.server.common.PropertiesUtils;
import org.paumard.server.common.ServerAddress;
import org.paumard.server.company.model.city.Cities;
import org.paumard.server.company.model.company.Companies;
import org.paumard.server.company.model.flight.Flights;

import java.net.UnknownHostException;
import java.util.Properties;
import java.util.Random;

public class CompanyServer {

    public static final Random random = new Random(314L);

    public static void sleepFor(int average, int dispersion) {
        try {
            Thread.sleep(random.nextInt(average - dispersion, average + dispersion));
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    void main() throws UnknownHostException {

        Cities.readCitiesFrom("us-cities.txt");
        Companies.readCompaniesFrom("companies.txt");
        Flights.readFlightsFrom("flights-and-prices.txt");

        Properties properties = PropertiesUtils.readPropertiesFrom("server.properties");
        ServerAddress address = PropertiesUtils.getAddressForServer(properties, "companies");

        HttpRouting.Builder routingBuilder = HttpRouting.builder();

        routingBuilder.get("/whoami", (_, res) -> res.send("Current thread: " + Thread.currentThread()));

        Cities.registerCities(routingBuilder);

        Companies.registerCompanies(routingBuilder);
        Companies.registerCompanyHandlers(routingBuilder);

        WebServer webServer = WebServer.builder()
                .port(address.port()).host(address.host())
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
}