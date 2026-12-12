package com.devtalles.medassistant.dto;

import java.util.List;

public record SpecialtySummary(
        long count,
        List<String> names
) {
}
