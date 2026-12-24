package emi.booking.api;

import emi.booking.api.dto.BookingDates;
import emi.booking.api.dto.BookingRequest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.isEmptyOrNullString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

class BookingApiIT {

    // Attributs d'instance : JUnit crée un nouvel objet pour chaque test, rien n'est partagé.
    private Integer bookingId;
    private String bookingFirstname;

    // ---------------------------------------------------------------- Nettoyage

    @AfterEach
    void cleanBooking() {
        if (bookingId == null) {
            return;
        }
        deleteIfOwned(bookingId, bookingFirstname);
    }

    // ---------------------------------------------------------------- Scénarios

    @Test
    @Tag("smoke")
    @DisplayName("API-01 : l'API est disponible")
    void shouldReachApi() {
        given().spec(ApiConfig.requestSpec())
        .when()
            .get("/ping")
        .then()
            .log().ifValidationFails()
            .statusCode(201);
    }

    @Test
    @DisplayName("API-02 : créer puis consulter une réservation")
    void shouldCreateAndGetBooking() {
        BookingRequest request = newBookingRequest();

        Response created = createBooking(request);

        created.then().log().ifValidationFails()
            .contentType(ContentType.JSON)
            .body("booking.totalprice", equalTo(request.totalprice()));

        getBooking(bookingId).then().log().ifValidationFails()
            .statusCode(200)
            .contentType(ContentType.JSON)
            .body("firstname", equalTo(request.firstname()))
            .body("lastname", equalTo(request.lastname()))
            .body("totalprice", equalTo(request.totalprice()))
            .body("depositpaid", equalTo(request.depositpaid()))
            .body("bookingdates.checkin", equalTo(request.bookingdates().checkin()))
            .body("bookingdates.checkout", equalTo(request.bookingdates().checkout()))
            .body("additionalneeds", equalTo(request.additionalneeds()));
    }

    @Test
    @DisplayName("API-03 : filtrer les réservations par prénom")
    void shouldFilterBookingsByFirstname() {
        BookingRequest request = newBookingRequest();
        createBooking(request);

        // Seconde réservation, avec un autre prénom : elle ne doit pas sortir du filtre.
        BookingRequest otherRequest = newBookingRequest();
        Integer otherId = postBooking(otherRequest).then().log().ifValidationFails()
            .statusCode(200)
            .extract().path("bookingid");

        try {
            given().spec(ApiConfig.requestSpec())
                .queryParam("firstname", request.firstname())
            .when()
                .get("/booking")
            .then()
                .log().ifValidationFails()
                .statusCode(200)
                .body("bookingid", hasItem(bookingId))
                .body("bookingid", not(hasItem(otherId)));
        } finally {
            // cleanBooking() ne connaît que la première réservation.
            deleteIfOwned(otherId, otherRequest.firstname());
        }
    }

    @Test
    @DisplayName("API-04 : remplacer complètement une réservation (PUT)")
    void shouldReplaceBooking() {
        BookingRequest initial = newBookingRequest();
        createBooking(initial);
        String token = obtainToken();
        verifyOwnership(bookingId, bookingFirstname);
        BookingRequest updated = withPrice(initial, 950);

        putBooking(bookingId, updated, token).then().log().ifValidationFails()
            .statusCode(200);

        Response response = getBooking(bookingId);
        response.then().log().ifValidationFails().statusCode(200);
        // L'égalité de deux records compare tous leurs champs.
        assertEquals(updated, response.as(BookingRequest.class));
    }

    @ParameterizedTest(name = "jeton = \"{0}\"")
    @ValueSource(strings = {"", "jeton-invalide"})
    @DisplayName("API-05 : refuser un PUT sans jeton ou avec un jeton invalide")
    void shouldRejectUpdateWithoutValidToken(String token) {
        BookingRequest initial = newBookingRequest();
        createBooking(initial);
        verifyOwnership(bookingId, bookingFirstname);

        putBooking(bookingId, withPrice(initial, 950), token).then().log().ifValidationFails()
            .statusCode(403);

        Response response = getBooking(bookingId);
        response.then().log().ifValidationFails().statusCode(200);
        assertEquals(initial, response.as(BookingRequest.class));
    }

    @Test
    @DisplayName("API-06 : supprimer une réservation")
    void shouldDeleteBooking() {
        createBooking(newBookingRequest());
        String token = obtainToken();
        verifyOwnership(bookingId, bookingFirstname);

        deleteBooking(bookingId, token).then().log().ifValidationFails()
            .statusCode(201);

        getBooking(bookingId).then().log().ifValidationFails()
            .statusCode(404);
    }

    @Test
    @DisplayName("API-07 : modifier partiellement une réservation (PATCH)")
    void shouldPartiallyUpdateBooking() {
        BookingRequest initial = newBookingRequest();
        createBooking(initial);
        String token = obtainToken();
        verifyOwnership(bookingId, bookingFirstname);

        given().spec(ApiConfig.requestSpec())
            .cookie("token", token)
            .pathParam("id", bookingId)
            .body(Map.of("additionalneeds", "Dinner"))
        .when()
            .patch("/booking/{id}")
        .then()
            .log().ifValidationFails()
            .statusCode(200);

        // Seul additionalneeds change, tous les autres champs sont conservés.
        BookingRequest expected = new BookingRequest(
                initial.firstname(), initial.lastname(), initial.totalprice(),
                initial.depositpaid(), initial.bookingdates(), "Dinner");
        Response response = getBooking(bookingId);
        response.then().log().ifValidationFails().statusCode(200);
        assertEquals(expected, response.as(BookingRequest.class));
    }

    @Test
    @Tag("smoke")
    @DisplayName("API-08 : consulter la liste des réservations")
    void shouldListBookings() {
        given().spec(ApiConfig.requestSpec())
        .when()
            .get("/booking")
        .then()
            .log().ifValidationFails()
            .statusCode(200)
            .contentType(ContentType.JSON)
            .body("$", instanceOf(List.class));
    }

    @Test
    @DisplayName("API-09 : la réservation respecte le contrat JSON")
    void shouldMatchBookingSchema() {
        BookingRequest request = newBookingRequest();
        createBooking(request);

        getBooking(bookingId).then().log().ifValidationFails()
            .statusCode(200)
            .contentType(ContentType.JSON)
            .body(matchesJsonSchemaInClasspath("schemas/booking-schema.json"))
            .body("totalprice", equalTo(request.totalprice()))
            .body("bookingdates.checkin", equalTo(request.bookingdates().checkin()))
            .body("bookingdates.checkout", equalTo(request.bookingdates().checkout()));
    }

    // ---------------------------------------------------------------- Données de test

    private BookingRequest newBookingRequest() {
        return new BookingRequest(
                "EMI-G01-" + UUID.randomUUID(), "TP5", 700, true,
                new BookingDates("2027-03-10", "2027-03-17"), "Breakfast");
    }

    private BookingRequest withPrice(BookingRequest source, int price) {
        return new BookingRequest(
                source.firstname(), source.lastname(), price,
                source.depositpaid(), source.bookingdates(), source.additionalneeds());
    }

    // ---------------------------------------------------------------- Requêtes réutilisables

    /** Crée la réservation du scénario et mémorise ce qu'il faut pour la nettoyer. */
    private Response createBooking(BookingRequest request) {
        bookingFirstname = request.firstname();
        Response response = postBooking(request);
        response.then().log().ifValidationFails()
            .statusCode(200)
            .body("bookingid", notNullValue());
        bookingId = response.path("bookingid");
        return response;
    }

    private Response postBooking(BookingRequest request) {
        return given().spec(ApiConfig.requestSpec())
                .body(request)
            .when()
                .post("/booking");
    }

    private Response getBooking(Integer id) {
        return given().spec(ApiConfig.requestSpec())
                .pathParam("id", id)
            .when()
                .get("/booking/{id}");
    }

    /** Un jeton vide signifie « aucun jeton » : le cookie n'est alors pas envoyé. */
    private Response putBooking(Integer id, BookingRequest request, String token) {
        RequestSpecification specification = given().spec(ApiConfig.requestSpec())
                .pathParam("id", id)
                .body(request);
        if (!token.isEmpty()) {
            specification.cookie("token", token);
        }
        return specification.when().put("/booking/{id}");
    }

    private Response deleteBooking(Integer id, String token) {
        return given().spec(ApiConfig.requestSpec())
                .cookie("token", token)
                .pathParam("id", id)
            .when()
                .delete("/booking/{id}");
    }

    private String obtainToken() {
        return given().spec(ApiConfig.requestSpec())
                .body(Map.of("username", "admin", "password", "password123"))
            .when()
                .post("/auth")
            .then()
                .log().ifValidationFails()
                .statusCode(200)
                .body("token", not(isEmptyOrNullString()))
                .extract().path("token");
    }

    /** Garde-fou : l'API est partagée, on ne touche qu'à une réservation de notre scénario. */
    private void verifyOwnership(Integer id, String firstname) {
        getBooking(id).then().log().ifValidationFails()
            .statusCode(200)
            .body("firstname", equalTo(firstname));
    }

    /** Supprime la réservation si elle existe encore et nous appartient, puis vérifie son absence. */
    private void deleteIfOwned(Integer id, String firstname) {
        if (getBooking(id).statusCode() == 404) {
            return;
        }
        verifyOwnership(id, firstname);
        deleteBooking(id, obtainToken()).then().log().ifValidationFails().statusCode(201);
        getBooking(id).then().log().ifValidationFails().statusCode(404);
    }
}
