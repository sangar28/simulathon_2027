package com.simulathon.dto;

public record DatabaseHealthDto(
    String status,
    String database,
    String message
) {
}
