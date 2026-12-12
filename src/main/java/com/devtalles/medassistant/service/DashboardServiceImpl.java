package com.devtalles.medassistant.service;

import com.devtalles.medassistant.dto.DashboardSummary;
import com.devtalles.medassistant.dto.SpecialtySummary;
import com.devtalles.medassistant.dto.UpcomingAppointment;
import com.devtalles.medassistant.model.Appointment;
import com.devtalles.medassistant.model.Doctor;
import com.devtalles.medassistant.repository.AppointmentRepository;
import com.devtalles.medassistant.repository.DoctorRepository;
import com.devtalles.medassistant.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DashboardServiceImpl implements DashboardService {

    private static final int UPCOMING_LIMIT = 5;
    private static final int AVAILABLE_DAYS_WINDOW = 14;

    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;

    @Transactional(readOnly = true)
    @Override
    public DashboardSummary getSummary() {

        LocalDate today = LocalDate.now();

        List<String> specialtyNames = doctorRepository.findDistinctSpecialties();
        List<Appointment> upcoming = appointmentRepository
                .findUpcomingReserved(today, PageRequest.of(0, UPCOMING_LIMIT));

        return new DashboardSummary(
                patientRepository.count(),
                doctorRepository.count(),
                new SpecialtySummary(specialtyNames.size(), specialtyNames),
                appointmentRepository.countByAvailableFalse(),
                toUpcomingAppointments(upcoming),
                appointmentRepository.findAvailableDates(today, today.plusDays(AVAILABLE_DAYS_WINDOW))
                        .stream()
                        .map(LocalDate::toString)
                        .toList()
        );
    }

    private List<UpcomingAppointment> toUpcomingAppointments(List<Appointment> appointments) {
        if (appointments.isEmpty()) {
            return List.of();
        }

        Map<Long, Doctor> doctorsById = doctorRepository
                .findAllById(appointments.stream().map(Appointment::getDoctorId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Doctor::getId, Function.identity()));

        return appointments.stream()
                .map(a -> toUpcomingAppointment(a, doctorsById.get(a.getDoctorId())))
                .toList();
    }

    private UpcomingAppointment toUpcomingAppointment(Appointment appointment, Doctor doctor) {
        String doctorName = doctor == null
                ? ""
                : doctor.getFirstName() + " " + doctor.getLastName();
        String specialty = doctor == null ? "" : doctor.getSpecialty();

        return new UpcomingAppointment(
                doctorName,
                specialty,
                appointment.getDate(),
                appointment.getStartTime());
    }
}
