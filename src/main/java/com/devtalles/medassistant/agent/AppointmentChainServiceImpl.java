package com.devtalles.medassistant.agent;

import com.devtalles.medassistant.config.ClientResolver;
import com.devtalles.medassistant.dto.AppointmentInfo;
import com.devtalles.medassistant.dto.agent.AppointmentRequest;
import com.devtalles.medassistant.dto.agent.AppointmentSelection;
import com.devtalles.medassistant.service.AppointmentService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class AppointmentChainServiceImpl implements AppointmentChainService{

    private static final int ALTERNATIVES_WINDOW_DAYS = 14;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ClientResolver clientResolver;
    private final AppointmentService appointmentService;
    private final PendingBookingStore pendingBookingStore;

    @Value("classpath:prompts/appointment-extraction.st")
    private Resource extractionResource;

    @Value("classpath:prompts/appointment-confirmation.st")
    private Resource confirmationResource;

    private PromptTemplate extractionTemplate;
    private PromptTemplate confirmationTemplate;

    @PostConstruct
    void init(){
        extractionTemplate = new PromptTemplate(extractionResource);
        confirmationTemplate = new PromptTemplate(confirmationResource);
    }

    @Override
    public String bookAppointmentChain(String userRequest, String model, Long userId) {
        AppointmentRequest extracted = interpret(userRequest, model);

        if (extracted.specialty() == null || extracted.specialty().isBlank()) {
            return "No pude identificar la especialidad. Decime, por ejemplo: cardiología, pediatría o dermatología.";
        }
        if (extracted.date() == null || extracted.date().isBlank()) {
            return "No pude interpretar la fecha. Indicámela en formato año-mes-día, por ejemplo: 2026-12-17.";
        }

        LocalDate date;
        try {
            date = LocalDate.parse(extracted.date());
        } catch (DateTimeParseException e) {
            return "No pude interpretar la fecha. Indicámela en formato año-mes-día, por ejemplo: 2026-12-17.";
        }

        List<AppointmentInfo> available = appointmentService.findAvailableAppointments(extracted.specialty(), date);
        log.info("Chain paso 2 — turnos encontrados: {}", available.size());

        return select(userRequest, extracted, date, available, model, userId);
    }

    @Override
    public String confirmBooking(Long userId) {
        AppointmentSelection selection = pendingBookingStore.remove(userId);

        if(selection==null){
            return "No tenés ningún turno pendiente de confirmación.";
        }

        if(!isStillAvailable(selection)){
            log.info("Turno ya no disponible para userId={}: {} {} {}",
                    userId, selection.specialty(), selection.date(), selection.time());
            return "El turno que seleccionaste ya no está disponible. Podés buscar otro.";
        }

        return book(selection,userId);
    }

    private String book(AppointmentSelection selection, Long userId){

        String result = appointmentService.bookAppointment(
                selection.specialty(),
                LocalDate.parse(selection.date()),
                LocalTime.parse(selection.time()),
                userId
        );

        log.info("Resultado de la reserva: {}", result);
        return result;
    }

    private boolean isStillAvailable(AppointmentSelection selection){
        List<AppointmentInfo> available = appointmentService.findAvailableAppointments(
                selection.specialty(), LocalDate.parse(selection.date()));

        return available.stream().anyMatch( a -> a.time().equals(selection.time()));
    }


    @Override
    public String cancelBooking(Long userId) {

        AppointmentSelection selection = pendingBookingStore.remove(userId);

        if(selection==null){
            return "No tenés ningún turno pendiente de cancelación.";
        }
        log.info("Turno cancelado por userId={}: {} {} {}",
                userId, selection.specialty(), selection.date(), selection.time());

        return "Turno descartado. Podés buscar otro cuando quieras.";
    }


    private AppointmentRequest interpret(String userRequest, String model){

        String prompt = extractionTemplate.render(Map.of(
                "pedido", userRequest,
                "fechaActual", LocalDate.now().toString()
        ));

        AppointmentRequest extracted = ChatClient.create(clientResolver.resolveModel(model))
                .prompt()
                .system("Sos un extractor de datos. Devolvé la especialidad solicitada y la fecha " +
                        "en formato yyyy-MM-dd, interpretando los días relativos (mañana, próximo lunes, etc.) " +
                        "según la fecha actual indicada.")
                .user(prompt)
                .call()
                .entity(AppointmentRequest.class);

        log.info("Chain paso 1 — extraído: specialty={}, date={}", extracted.specialty(), extracted.date());
        return extracted;
    }


    private String select(String userRequest, AppointmentRequest extracted, LocalDate date,
                          List<AppointmentInfo> available, String model, Long userId){

        if(available.isEmpty()){
            return noAvailabilityMessage(extracted.specialty(), date);
        }

        AppointmentSelection selection = selectAppointment(userRequest,available,model);

        pendingBookingStore.store(userId, selection);

        return selection.message();

    }

    private String noAvailabilityMessage(String specialty, LocalDate date){
        LocalDate today = LocalDate.now();
        LocalDate from = date.isBefore(today) ? today : date;
        LocalDate to = from.plusDays(ALTERNATIVES_WINDOW_DAYS);

        List<LocalDate> alternatives = appointmentService.findAvailableDates(specialty, from, to);

        if(alternatives.isEmpty()){
            return "No hay turnos de " + specialty + " disponibles en los próximos "
                    + ALTERNATIVES_WINDOW_DAYS + " días a partir del " + from.format(DATE_FORMAT) + ".";
        }

        String days = alternatives.stream()
                .map(d -> d.format(DATE_FORMAT))
                .collect(Collectors.joining(", "));

        return "No hay turnos de " + specialty + " para el " + date.format(DATE_FORMAT)
                + ". Días con disponibilidad: " + days + ".";
    }

    private AppointmentSelection selectAppointment(String userRequest, List<AppointmentInfo> available, String model){
        String prompt = confirmationTemplate.render(Map.of(
                "pedido", userRequest,
                "turnos", available.toString()
        ));

        return ChatClient.create(clientResolver.resolveModel(model))
                .prompt()
                .system("Sos un asistente de gestión de turnos médicos. " +
                        "Seleccioná el mejor turno y completá todos los campos.")
                .user(prompt)
                .call()
                .entity(AppointmentSelection.class);
    }


}