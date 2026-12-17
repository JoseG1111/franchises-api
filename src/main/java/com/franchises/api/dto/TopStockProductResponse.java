package com.franchises.api.dto;

public record TopStockProductResponse(
        String branchId,
        String branchName,
        String productId,
        String productName,
        int stock) {
}
