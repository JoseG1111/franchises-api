package com.franchises.api.exception;

public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resource, String id) {
        super("%s with id '%s' not found".formatted(resource, id));
    }
}
