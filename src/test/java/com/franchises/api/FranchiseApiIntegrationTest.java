package com.franchises.api;

import com.franchises.api.dto.BranchResponse;
import com.franchises.api.dto.FranchiseResponse;
import com.franchises.api.dto.ProductResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end tests of the REST API against an embedded MongoDB.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class FranchiseApiIntegrationTest {

    private static final String BASE = "/api/v1/franchises";

    @Autowired
    private WebTestClient client;

    @Autowired
    private ReactiveMongoTemplate mongoTemplate;

    @BeforeEach
    void cleanDatabase() {
        mongoTemplate.remove(new Query(), "franchises").block();
    }

    @Test
    void fullFlow() {
        FranchiseResponse franchise = createFranchise("Burger Co");
        String fid = franchise.id();

        BranchResponse north = addBranch(fid, "North");
        BranchResponse south = addBranch(fid, "South");
        addBranch(fid, "Empty");

        ProductResponse fries = addProduct(fid, north.id(), "Fries", 10);
        ProductResponse burger = addProduct(fid, north.id(), "Burger", 50);
        ProductResponse soda = addProduct(fid, south.id(), "Soda", 5);
        ProductResponse shake = addProduct(fid, south.id(), "Shake", 7);

        // Update stock: fries becomes the top product of North.
        client.patch().uri(BASE + "/{f}/branches/{b}/products/{p}/stock", fid, north.id(), fries.id())
                .bodyValue(Map.of("stock", 100))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.stock").isEqualTo(100)
                .jsonPath("$.name").isEqualTo("Fries");

        // Delete shake: soda becomes the top product of South.
        client.delete().uri(BASE + "/{f}/branches/{b}/products/{p}", fid, south.id(), shake.id())
                .exchange()
                .expectStatus().isNoContent();

        // Rename franchise, branch and product.
        client.patch().uri(BASE + "/{f}/name", fid).bodyValue(Map.of("name", "Burger Corp"))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.name").isEqualTo("Burger Corp");
        client.patch().uri(BASE + "/{f}/branches/{b}/name", fid, south.id()).bodyValue(Map.of("name", "South Mall"))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.name").isEqualTo("South Mall");
        client.patch().uri(BASE + "/{f}/branches/{b}/products/{p}/name", fid, south.id(), soda.id())
                .bodyValue(Map.of("name", "Cola"))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.name").isEqualTo("Cola").jsonPath("$.stock").isEqualTo(5);

        client.get().uri(BASE + "/{f}/top-stock-products", fid)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].branchName").isEqualTo("North")
                .jsonPath("$[0].productName").isEqualTo("Fries")
                .jsonPath("$[0].stock").isEqualTo(100)
                .jsonPath("$[1].branchName").isEqualTo("South Mall")
                .jsonPath("$[1].productName").isEqualTo("Cola")
                .jsonPath("$[1].stock").isEqualTo(5);

        FranchiseResponse stored = client.get().uri(BASE + "/{f}", fid).exchange()
                .expectStatus().isOk()
                .expectBody(FranchiseResponse.class).returnResult().getResponseBody();
        assertThat(stored).isNotNull();
        assertThat(stored.branches()).hasSize(3);
        assertThat(stored.branches().get(0).products())
                .extracting(ProductResponse::name)
                .containsExactly("Fries", "Burger");
        assertThat(stored.branches().get(0).products().get(1).id()).isEqualTo(burger.id());
        assertThat(stored.branches().get(1).products()).hasSize(1);
    }

    @Test
    void duplicatesReturnConflict() {
        String fid = createFranchise("Pizza Co").id();
        client.post().uri(BASE).bodyValue(Map.of("name", "Pizza Co"))
                .exchange().expectStatus().isEqualTo(HttpStatus.CONFLICT);

        String bid = addBranch(fid, "Center").id();
        client.post().uri(BASE + "/{f}/branches", fid).bodyValue(Map.of("name", "Center"))
                .exchange().expectStatus().isEqualTo(HttpStatus.CONFLICT);

        String pid = addProduct(fid, bid, "Pepperoni", 3).id();
        addProduct(fid, bid, "Hawaiian", 2);
        client.post().uri(BASE + "/{f}/branches/{b}/products", fid, bid)
                .bodyValue(Map.of("name", "Pepperoni", "stock", 1))
                .exchange().expectStatus().isEqualTo(HttpStatus.CONFLICT);
        client.patch().uri(BASE + "/{f}/branches/{b}/products/{p}/name", fid, bid, pid)
                .bodyValue(Map.of("name", "Hawaiian"))
                .exchange().expectStatus().isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void missingResourcesReturnNotFound() {
        String fid = createFranchise("Taco Co").id();
        String bid = addBranch(fid, "East").id();

        client.get().uri(BASE + "/{f}", "missing").exchange().expectStatus().isNotFound();
        client.post().uri(BASE + "/{f}/branches", "missing").bodyValue(Map.of("name", "X"))
                .exchange().expectStatus().isNotFound();
        client.post().uri(BASE + "/{f}/branches/{b}/products", fid, "missing")
                .bodyValue(Map.of("name", "X", "stock", 1))
                .exchange().expectStatus().isNotFound()
                .expectBody().jsonPath("$.message").isEqualTo("Branch with id 'missing' not found");
        client.delete().uri(BASE + "/{f}/branches/{b}/products/{p}", fid, bid, "missing")
                .exchange().expectStatus().isNotFound()
                .expectBody().jsonPath("$.message").isEqualTo("Product with id 'missing' not found");
        client.patch().uri(BASE + "/{f}/branches/{b}/products/{p}/stock", fid, bid, "missing")
                .bodyValue(Map.of("stock", 1))
                .exchange().expectStatus().isNotFound();
        client.get().uri(BASE + "/{f}/top-stock-products", "missing").exchange().expectStatus().isNotFound();
    }

    @Test
    void invalidInputReturnsBadRequest() {
        client.post().uri(BASE).bodyValue(Map.of("name", " "))
                .exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.details[0]").isEqualTo("name: name is required");

        String fid = createFranchise("Sushi Co").id();
        String bid = addBranch(fid, "West").id();
        client.post().uri(BASE + "/{f}/branches/{b}/products", fid, bid)
                .bodyValue(Map.of("name", "Roll", "stock", -1))
                .exchange().expectStatus().isBadRequest();
    }

    @Test
    void rootRedirectsToSwaggerAndUnknownRoutesReturnNotFound() {
        client.get().uri("/").exchange()
                .expectStatus().isTemporaryRedirect()
                .expectHeader().location("/swagger-ui.html");

        client.get().uri("/does-not-exist").exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.status").isEqualTo(404);

        client.put().uri(BASE).bodyValue(Map.of("name", "X")).exchange()
                .expectStatus().isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
    }

    private FranchiseResponse createFranchise(String name) {
        return client.post().uri(BASE).bodyValue(Map.of("name", name))
                .exchange().expectStatus().isCreated()
                .expectBody(FranchiseResponse.class).returnResult().getResponseBody();
    }

    private BranchResponse addBranch(String franchiseId, String name) {
        return client.post().uri(BASE + "/{f}/branches", franchiseId).bodyValue(Map.of("name", name))
                .exchange().expectStatus().isCreated()
                .expectBody(BranchResponse.class).returnResult().getResponseBody();
    }

    private ProductResponse addProduct(String franchiseId, String branchId, String name, int stock) {
        return client.post().uri(BASE + "/{f}/branches/{b}/products", franchiseId, branchId)
                .bodyValue(Map.of("name", name, "stock", stock))
                .exchange().expectStatus().isCreated()
                .expectBody(ProductResponse.class).returnResult().getResponseBody();
    }
}
