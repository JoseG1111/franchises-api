package com.franchises.api.repository;

import com.franchises.api.model.Franchise;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;
import reactor.core.publisher.Mono;

public interface FranchiseRepository extends ReactiveMongoRepository<Franchise, String> {

    Mono<Boolean> existsByName(String name);
}
