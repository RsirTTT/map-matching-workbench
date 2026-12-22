package org.civicgis.entity;

import java.time.OffsetDateTime;

public record AnnotationEntity(String status, String note, int version, OffsetDateTime updatedAt, Integer nextUnmarked) {}
