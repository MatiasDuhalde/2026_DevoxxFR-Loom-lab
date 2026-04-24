package org.paumard.server.common;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class PropertiesUtils {
    private PropertiesUtils() {
    }

    public static Properties readPropertiesFrom(String fileName) {
        var properties = new Properties();
        try (var reader = Files.newBufferedReader(Path.of(fileName))) {
            properties.load(reader);
            return properties;
        } catch (IOException e) {
            IO.println("Error reading properties file " + e.getMessage());
            throw new IllegalStateException(e);
        }
    }

    public static ServerAddress getAddressForServer(Properties properties, String serverName) {
        return new ServerAddress(properties.getProperty(serverName + ".host"),
                Integer.parseInt(properties.getProperty(serverName + ".port")));
    }
}
