package com.xebia.lms.learningdelivery.interfaces.exception;

import java.util.UUID;

/** Thrown when a requested resource does not exist or is soft-deleted. */
public class ResourceNotFoundException extends RuntimeException {

    private final String resourceType;
    private final String resourceId;

    public ResourceNotFoundException(String resourceType, UUID resourceId) {
        super(resourceType + " not found: " + resourceId);
        this.resourceType = resourceType;
        this.resourceId = resourceId != null ? resourceId.toString() : "unknown";
    }

    public ResourceNotFoundException(String message) {
        super(message);
        this.resourceType = "Resource";
        this.resourceId = "unknown";
    }

    public String getResourceType() { return resourceType; }
    public String getResourceId()   { return resourceId; }
}
