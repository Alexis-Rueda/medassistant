package com.devtalles.medassistant.dto;

import java.time.LocalDate;
import java.time.LocalTime;

public record UpcomingAppointment(
        String doctorName,
        String specialty,
        LocalDate date,
        LocalTime startTime
) {
}
