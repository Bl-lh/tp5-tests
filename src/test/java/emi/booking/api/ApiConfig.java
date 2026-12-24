package emi.booking.api;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

public class ApiConfig {

    public static RequestSpecification requestSpec() {
        HttpClientConfig http = HttpClientConfig.httpClientConfig()
                .setParam("http.connection.timeout", 5000)
                .setParam("http.socket.timeout", 10000);
        return new RequestSpecBuilder()
                .setBaseUri(System.getProperty("baseUrl",
                        "https://restful-booker.herokuapp.com"))
                .setConfig(RestAssuredConfig.config().httpClient(http))
                .setContentType(ContentType.JSON)
                // setAccept(ContentType.JSON) enverrait "application/json, application/javascript, ..."
                // que Restful Booker refuse avec un statut 418 sur /booking et /booking/{id}.
                .setAccept("application/json")
                .build();
    }
}
