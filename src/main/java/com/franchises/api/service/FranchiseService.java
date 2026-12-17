package com.franchises.api.service;

import com.franchises.api.dto.BranchResponse;
import com.franchises.api.dto.FranchiseResponse;
import com.franchises.api.dto.NameRequest;
import com.franchises.api.dto.ProductRequest;
import com.franchises.api.dto.ProductResponse;
import com.franchises.api.dto.StockRequest;
import com.franchises.api.dto.TopStockProductResponse;
import com.franchises.api.exception.DuplicateResourceException;
import com.franchises.api.exception.ResourceNotFoundException;
import com.franchises.api.mapper.FranchiseMapper;
import com.franchises.api.model.Branch;
import com.franchises.api.model.Franchise;
import com.franchises.api.model.Product;
import com.franchises.api.repository.FranchiseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * Business logic for franchises, branches and products.
 * <p>
 * Branches and products are embedded in the franchise document, so every write is a single
 * atomic MongoDB update (push / pull / set with array filters) instead of read-modify-write,
 * which keeps concurrent requests from overwriting each other.
 * <p>
 * Note: Spring Data stores the {@code id} property of embedded objects as {@code _id}. Query
 * criteria are translated automatically, but array filters are not, so they use {@code _id}.
 */
@Service
@RequiredArgsConstructor
public class FranchiseService {

    private static final String FRANCHISE = "Franchise";
    private static final String BRANCH = "Branch";
    private static final String PRODUCT = "Product";
    private static final FindAndModifyOptions RETURN_NEW = FindAndModifyOptions.options().returnNew(true);

    private final FranchiseRepository repository;
    private final ReactiveMongoTemplate mongoTemplate;

    // ---------------------------------------------------------------- franchises

    public Flux<FranchiseResponse> findAll() {
        return repository.findAll().map(FranchiseMapper::toResponse);
    }

    public Mono<FranchiseResponse> findById(String franchiseId) {
        return repository.findById(franchiseId)
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(FRANCHISE, franchiseId)))
                .map(FranchiseMapper::toResponse);
    }

    public Mono<FranchiseResponse> createFranchise(NameRequest request) {
        String name = request.name().trim();
        return repository.save(Franchise.builder().name(name).build())
                .onErrorMap(DuplicateKeyException.class, e -> duplicateFranchise(name))
                .map(FranchiseMapper::toResponse);
    }

    public Mono<FranchiseResponse> updateFranchiseName(String franchiseId, NameRequest request) {
        String name = request.name().trim();
        Query query = query(where("_id").is(franchiseId));
        Update update = new Update().set("name", name);

        return mongoTemplate.findAndModify(query, update, RETURN_NEW, Franchise.class)
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(FRANCHISE, franchiseId)))
                .onErrorMap(DuplicateKeyException.class, e -> duplicateFranchise(name))
                .map(FranchiseMapper::toResponse);
    }

    // ---------------------------------------------------------------- branches

    public Mono<BranchResponse> addBranch(String franchiseId, NameRequest request) {
        String name = request.name().trim();
        Branch branch = Branch.builder().id(newId()).name(name).build();

        Query query = query(where("_id").is(franchiseId).and("branches.name").ne(name));
        Update update = new Update().push("branches", branch);

        return mongoTemplate.updateFirst(query, update, Franchise.class)
                .flatMap(result -> result.getMatchedCount() > 0
                        ? Mono.just(FranchiseMapper.toResponse(branch))
                        : failure(franchiseId, null, null, () -> duplicateBranch(name)));
    }

    public Mono<BranchResponse> updateBranchName(String franchiseId, String branchId, NameRequest request) {
        String name = request.name().trim();
        Query query = query(where("_id").is(franchiseId)
                .and("branches.id").is(branchId)
                .and("branches.name").ne(name));
        Update update = new Update()
                .set("branches.$[b].name", name)
                .filterArray(where("b._id").is(branchId));

        return mongoTemplate.findAndModify(query, update, RETURN_NEW, Franchise.class)
                .flatMap(franchise -> Mono.justOrEmpty(findBranch(franchise, branchId)))
                .map(FranchiseMapper::toResponse)
                .switchIfEmpty(failure(franchiseId, branchId, null, () -> duplicateBranch(name)));
    }

    // ---------------------------------------------------------------- products

    public Mono<ProductResponse> addProduct(String franchiseId, String branchId, ProductRequest request) {
        String name = request.name().trim();
        Product product = Product.builder().id(newId()).name(name).stock(request.stock()).build();

        Query query = query(where("_id").is(franchiseId)
                .and("branches").elemMatch(where("id").is(branchId).and("products.name").ne(name)));
        Update update = new Update().push("branches.$.products", product);

        return mongoTemplate.updateFirst(query, update, Franchise.class)
                .flatMap(result -> result.getMatchedCount() > 0
                        ? Mono.just(FranchiseMapper.toResponse(product))
                        : failure(franchiseId, branchId, null, () -> duplicateProduct(name)));
    }

    public Mono<Void> deleteProduct(String franchiseId, String branchId, String productId) {
        Query query = query(where("_id").is(franchiseId)
                .and("branches").elemMatch(where("id").is(branchId).and("products.id").is(productId)));
        Update update = new Update().pull("branches.$.products", Query.query(where("id").is(productId)));

        return mongoTemplate.updateFirst(query, update, Franchise.class)
                .flatMap(result -> result.getModifiedCount() > 0
                        ? Mono.<Void>empty()
                        : failure(franchiseId, branchId, productId,
                                () -> new ResourceNotFoundException(PRODUCT, productId)));
    }

    public Mono<ProductResponse> updateProductStock(String franchiseId, String branchId, String productId,
                                                    StockRequest request) {
        return updateProductField(franchiseId, branchId, productId, "stock", request.stock(),
                productExists(franchiseId, branchId, productId),
                () -> new ResourceNotFoundException(PRODUCT, productId));
    }

    public Mono<ProductResponse> updateProductName(String franchiseId, String branchId, String productId,
                                                   NameRequest request) {
        String name = request.name().trim();
        // Reject the rename if another product in the same branch already uses the name.
        Query query = query(where("_id").is(franchiseId)
                .and("branches").elemMatch(where("id").is(branchId)
                        .and("products.id").is(productId)
                        .and("products.name").ne(name)));
        return updateProductField(franchiseId, branchId, productId, "name", name, query,
                () -> duplicateProduct(name));
    }

    /**
     * Returns, for every branch of the franchise, the product with the highest stock.
     * Branches without products are skipped.
     */
    public Flux<TopStockProductResponse> getTopStockProducts(String franchiseId) {
        return repository.findById(franchiseId)
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(FRANCHISE, franchiseId)))
                .flatMapMany(franchise -> Flux.fromIterable(franchise.getBranches()))
                .concatMap(branch -> Mono.justOrEmpty(branch.getProducts().stream()
                                .max(Comparator.comparingInt(Product::getStock)))
                        .map(product -> new TopStockProductResponse(
                                branch.getId(), branch.getName(),
                                product.getId(), product.getName(), product.getStock())));
    }

    // ---------------------------------------------------------------- helpers

    private Mono<ProductResponse> updateProductField(String franchiseId, String branchId, String productId,
                                                     String field, Object value, Query query,
                                                     Supplier<RuntimeException> conflict) {
        Update update = new Update()
                .set("branches.$[b].products.$[p]." + field, value)
                .filterArray(where("b._id").is(branchId))
                .filterArray(where("p._id").is(productId));

        return mongoTemplate.findAndModify(query, update, RETURN_NEW, Franchise.class)
                .flatMap(franchise -> Mono.justOrEmpty(findBranch(franchise, branchId)
                        .flatMap(branch -> findProduct(branch, productId))))
                .map(FranchiseMapper::toResponse)
                .switchIfEmpty(failure(franchiseId, branchId, productId, conflict));
    }

    private static Query productExists(String franchiseId, String branchId, String productId) {
        return query(where("_id").is(franchiseId)
                .and("branches").elemMatch(where("id").is(branchId).and("products.id").is(productId)));
    }

    /**
     * Called when an atomic update matched nothing: finds out whether the franchise, branch or
     * product does not exist (404) or whether the update was rejected for another reason (conflict).
     */
    private <T> Mono<T> failure(String franchiseId, String branchId, String productId,
                                Supplier<RuntimeException> conflict) {
        return Mono.defer(() -> repository.findById(franchiseId)
                .switchIfEmpty(Mono.error(() -> new ResourceNotFoundException(FRANCHISE, franchiseId)))
                .flatMap(franchise -> {
                    if (branchId == null) {
                        return Mono.error(conflict.get());
                    }
                    Optional<Branch> branch = findBranch(franchise, branchId);
                    if (branch.isEmpty()) {
                        return Mono.error(new ResourceNotFoundException(BRANCH, branchId));
                    }
                    if (productId != null && findProduct(branch.get(), productId).isEmpty()) {
                        return Mono.error(new ResourceNotFoundException(PRODUCT, productId));
                    }
                    return Mono.error(conflict.get());
                }));
    }

    private static Optional<Branch> findBranch(Franchise franchise, String branchId) {
        return franchise.getBranches().stream().filter(b -> b.getId().equals(branchId)).findFirst();
    }

    private static Optional<Product> findProduct(Branch branch, String productId) {
        return branch.getProducts().stream().filter(p -> p.getId().equals(productId)).findFirst();
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }

    private static DuplicateResourceException duplicateFranchise(String name) {
        return new DuplicateResourceException("Franchise with name '%s' already exists".formatted(name));
    }

    private static DuplicateResourceException duplicateBranch(String name) {
        return new DuplicateResourceException("Branch with name '%s' already exists in the franchise".formatted(name));
    }

    private static DuplicateResourceException duplicateProduct(String name) {
        return new DuplicateResourceException("Product with name '%s' already exists in the branch".formatted(name));
    }
}
