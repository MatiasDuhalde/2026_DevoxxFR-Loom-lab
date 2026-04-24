package org.paumard.server.weather;

import io.helidon.config.Config;
import io.helidon.http.media.MediaContext;
import io.helidon.http.media.jsonb.JsonbSupport;
import io.helidon.http.media.jsonp.JsonpSupport;
import io.helidon.webserver.WebServer;
import io.helidon.webserver.http.HttpRouting;
import io.helidon.webserver.staticcontent.StaticContentFeature;
import org.paumard.server.common.PropertiesUtils;
import org.paumard.server.common.ServerAddress;
import org.paumard.server.weather.model.Cities;
import org.paumard.server.weather.model.WeatherAgencies;

import java.util.Properties;
import java.util.Random;


public class WeatherServer {

    public static final Random random = new Random();

    public static void sleepFor(int average, int dispersion) {
        try {
            Thread.sleep(random.nextInt(average - dispersion, average + dispersion));
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    void main() {

        Cities.readCitiesFrom("us-cities.txt");
        WeatherAgencies.readAgenciesFrom("weather-agencies.txt");

        Properties properties = PropertiesUtils.readPropertiesFrom("server.properties");
        ServerAddress address = PropertiesUtils.getAddressForServer(properties, "weather-agencies");

        HttpRouting.Builder routingBuilder = HttpRouting.builder();

        routingBuilder.get("/whoami", (_, res) -> res.send("Current thread: " + Thread.currentThread()));

        Cities.registerCities(routingBuilder);

        WeatherAgencies.registerWeatherAgencies(routingBuilder);
        WeatherAgencies.registerWeatherHandlers(routingBuilder);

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