package com.franchises.api.controller;

import com.franchises.api.dto.BranchResponse;
import com.franchises.api.dto.FranchiseResponse;
import com.franchises.api.dto.NameRequest;
import com.franchises.api.dto.ProductRequest;
import com.franchises.api.dto.ProductResponse;
import com.franchises.api.dto.StockRequest;
import com.franchises.api.dto.TopStockProductResponse;
import com.franchises.api.service.FranchiseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/franchises")
@RequiredArgsConstructor
@Tag(name = "Franchises", description = "Manage franchises, their branches and products")
public class FranchiseController {

    private final FranchiseService service;

    // ---------------------------------------------------------------- franchises

    @GetMapping
    @Operation(summary = "List all franchises")
    public Flux<FranchiseResponse> findAll() {
        return service.findAll();
    }

    @GetMapping("/{franchiseId}")
    @Operation(summary = "Get a franchise with its branches and products")
    public Mono<FranchiseResponse> findById(@PathVariable String franchiseId) {
        return service.findById(franchiseId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a franchise")
    public Mono<FranchiseResponse> createFranchise(@Valid @RequestBody NameRequest request) {
        return service.createFranchise(request);
    }

    @PatchMapping("/{franchiseId}/name")
    @Operation(summary = "Update the name of a franchise")
    public Mono<FranchiseResponse> updateFranchiseName(@PathVariable String franchiseId,
                                                       @Valid @RequestBody NameRequest request) {
        return service.updateFranchiseName(franchiseId, request);
    }

    @GetMapping("/{franchiseId}/top-stock-products")
    @Operation(summary = "Get the product with the most stock in each branch of a franchise")
    public Flux<TopStockProductResponse> getTopStockProducts(@PathVariable String franchiseId) {
        return service.getTopStockProducts(franchiseId);
    }

    // ---------------------------------------------------------------- branches

    @PostMapping("/{franchiseId}/branches")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a branch to a franchise")
    public Mono<BranchResponse> addBranch(@PathVariable String franchiseId,
                                          @Valid @RequestBody NameRequest request) {
        return service.addBranch(franchiseId, request);
    }

    @PatchMapping("/{franchiseId}/branches/{branchId}/name")
    @Operation(summary = "Update the name of a branch")
    public Mono<BranchResponse> updateBranchName(@PathVariable String franchiseId,
                                                 @PathVariable String branchId,
                                                 @Valid @RequestBody NameRequest request) {
        return service.updateBranchName(franchiseId, branchId, request);
    }

    // ---------------------------------------------------------------- products

    @PostMapping("/{franchiseId}/branches/{branchId}/products")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a product to a branch")
    public Mono<ProductResponse> addProduct(@PathVariable String franchiseId,
                                            @PathVariable String branchId,
                                            @Valid @RequestBody ProductRequest request) {
        return service.addProduct(franchiseId, branchId, request);
    }

    @DeleteMapping("/{franchiseId}/branches/{branchId}/products/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a product from a branch")
    public Mono<Void> deleteProduct(@PathVariable String franchiseId,
                                    @PathVariable String branchId,
                                    @PathVariable String productId) {
        return service.deleteProduct(franchiseId, branchId, productId);
    }

    @PatchMapping("/{franchiseId}/branches/{branchId}/products/{productId}/stock")
    @Operation(summary = "Update the stock of a product")
    public Mono<ProductResponse> updateProductStock(@PathVariable String franchiseId,
                                                    @PathVariable String branchId,
                                                    @PathVariable String productId,
                                                    @Valid @RequestBody StockRequest request) {
        return service.updateProductStock(franchiseId, branchId, productId, request);
    }

    @PatchMapping("/{franchiseId}/branches/{branchId}/products/{productId}/name")
    @Operation(summary = "Update the name of a product")
    public Mono<ProductResponse> updateProductName(@PathVariable String franchiseId,
                                                   @PathVariable String branchId,
                                                   @PathVariable String productId,
                                                   @Valid @RequestBody NameRequest request) {
        return service.updateProductName(franchiseId, branchId, productId, request);
    }
}
