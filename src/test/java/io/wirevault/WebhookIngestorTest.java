package io.wirevault;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

@QuarkusTest
class WebhookIngestorTest {

    @Test
    void testIngestWithUnknownVaultKeyReturns401() {
        given()
                .contentType(ContentType.JSON)
                .body("{\"event\": \"test\"}")
                .when()
                .post("/v1/ingest/unknown-key-xyz")
                .then()
                .statusCode(401);
    }

    @Test
    void testListAllReturns200() {
        given()
                .when()
                .get("/v1/ledger/all")
                .then()
                .statusCode(200);
    }

    @Test
    void testHealthEndpointIsUp() {
        given()
                .when()
                .get("/health")
                .then()
                .statusCode(200);
    }

    @Test
    void testMetricsEndpointIsAccessible() {
        given()
                .when()
                .get("/metrics")
                .then()
                .statusCode(200);
    }
}
