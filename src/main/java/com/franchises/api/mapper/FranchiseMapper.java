package com.franchises.api.mapper;

import com.franchises.api.dto.BranchResponse;
import com.franchises.api.dto.FranchiseResponse;
import com.franchises.api.dto.ProductResponse;
import com.franchises.api.model.Branch;
import com.franchises.api.model.Franchise;
import com.franchises.api.model.Product;

public final class FranchiseMapper {

    private FranchiseMapper() {
    }

    public static FranchiseResponse toResponse(Franchise franchise) {
        return new FranchiseResponse(
                franchise.getId(),
                franchise.getName(),
                franchise.getBranches().stream().map(FranchiseMapper::toResponse).toList());
    }

    public static BranchResponse toResponse(Branch branch) {
        return new BranchResponse(
                branch.getId(),
                branch.getName(),
                branch.getProducts().stream().map(FranchiseMapper::toResponse).toList());
    }

    public static ProductResponse toResponse(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getStock());
    }
}
