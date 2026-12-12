package com.devtalles.medassistant.dto;

import java.util.List;

public record DashboardSummary(
        long patientsCount,
        long doctorsCount,
        SpecialtySummary specialties,
        long appointmentsCount,
        List<UpcomingAppointment> upcomingAppointments,
        List<String> availableDates
) {
}
