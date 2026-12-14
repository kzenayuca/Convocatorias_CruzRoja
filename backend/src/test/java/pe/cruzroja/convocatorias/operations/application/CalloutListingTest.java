package pe.cruzroja.convocatorias.operations.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import pe.cruzroja.convocatorias.operations.domain.Callout;
import pe.cruzroja.convocatorias.operations.domain.CalloutStatus;
import pe.cruzroja.convocatorias.operations.domain.EnrollmentRepository;
import pe.cruzroja.convocatorias.operations.domain.Participant;
import pe.cruzroja.convocatorias.shared.application.*;

/** DA-07: el listado pagina en el puerto y presenta cada página con lecturas por lote. */
class CalloutListingTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2030, 1, 1, 8, 0);
    private final UUID user = UUID.randomUUID();
    private final CalloutRepository repository = mock(CalloutRepository.class);
    private final EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
    private final ExecutionContext context = mock(ExecutionContext.class);

    @ParameterizedTest
    @ValueSource(ints = {1, 20, 100})
    void presentingAPageUsesAFixedNumberOfReadsWhateverItsSize(int size) {
        actor("VOLUNTARIO", true);
        var page = callouts(size);
        when(repository.page(any())).thenReturn(CalloutPage.of(page, 0, size, size));
        when(repository.membersByCallout(anyCollection()))
                .thenAnswer(i -> emptyTeams(i.getArgument(0)));
        when(repository.participant(user))
                .thenReturn(new Participant(true, true, true, false, false));
        when(repository.annualEligibility(eq(user), anyCollection()))
                .thenReturn(Map.of(2030, true));

        var result = useCases().callouts(search(false, 0, size));

        assertEquals(size, result.items().size());
        verify(repository, times(1)).page(any());
        verify(repository, times(1)).membersByCallout(anyCollection());
        verify(repository, times(1)).participant(user);
        verify(repository, times(1)).annualEligibility(eq(user), anyCollection());
        verify(enrollments, times(1)).byUserInCallouts(anyCollection(), eq(user));
        verify(repository, never()).members(any());
        verify(repository, never()).annualEligible(any(), anyInt());
        verify(repository, never()).attended(any(), any());
        verify(repository, never()).overlaps(any(), any(), any(), any());
        verify(repository, never()).responsiblePhone(any(), any());
        verify(enrollments, never()).byUser(any(), any(), anyBoolean());
    }

    @Test
    void presentationMatchesTheRulesEvaluatedOneByOne() {
        actor("VOLUNTARIO", true);
        var id = UUID.randomUUID();
        var member = new Callout.Member(user, "RESPONSABLE", true);
        when(repository.membersByCallout(anyCollection())).thenReturn(Map.of(id, List.of(member)));
        when(repository.participant(user))
                .thenReturn(new Participant(true, true, true, true, false));
        when(repository.annualEligibility(eq(user), anyCollection()))
                .thenReturn(Map.of(2030, true));
        var own =
                Map.<String, Object>of("id", id, "status", "CONFIRMADA", "position", "RESPONSABLE");
        when(enrollments.byUserInCallouts(List.of(id), user)).thenReturn(Map.of(id, List.of(own)));
        when(repository.responsiblePhones(List.of(id))).thenReturn(Map.of(id, "900000004"));
        var callout = callout(id, 1);
        callout.put("responsible_id", user);
        callout.put("radio_slots", 1);

        var presentation = presentation();
        var result = presentation.presentAll(List.of(CalloutFixture.from(callout))).get(0);

        assertTrue(result.canEdit());
        assertEquals("900000004", result.contact());
        assertEquals(List.of("SOCORRISTA", "GRADUADO", "RADIOPERADOR"), result.eligiblePositions());
        assertEquals(
                new CalloutDetails.OwnEnrollment(id, "CONFIRMADA", "RESPONSABLE"),
                result.myEnrollment());
        assertEquals("PROGRAMADO", result.execution());
    }

    @Test
    void emptyPageDoesNotLoadAnyRelation() {
        actor("JEFATURA", false);
        when(repository.page(any())).thenReturn(CalloutPage.of(List.of(), 3, 20, 41));

        var result = useCases().callouts(search(true, 3, 20));

        assertEquals(List.of(), result.items());
        assertEquals(41, result.totalItems());
        assertEquals(3, result.totalPages());
        verify(repository, never()).membersByCallout(anyCollection());
        verifyNoInteractions(enrollments);
    }

    @Test
    void unconfirmedVolunteerDoesNotRequestResponsiblePhones() {
        actor("VOLUNTARIO", false);
        when(repository.participant(user))
                .thenReturn(new Participant(true, true, false, false, false));
        var callout = callout(UUID.randomUUID(), 1);
        callout.put("responsible_id", UUID.randomUUID());

        var result = presentation().presentAll(List.of(CalloutFixture.from(callout))).get(0);

        assertEquals("Consultar a jefatura", result.contact());
        verify(repository, never()).responsiblePhones(anyCollection());
    }

    @Test
    void viewerCarriesTheVisibilityRulesOfTheActor() {
        when(repository.page(any())).thenReturn(CalloutPage.of(List.of(), 0, 20, 0));

        actor("JEFATURA", false);
        useCases().callouts(search(false, 0, 20));
        actor("VOLUNTARIO", true);
        useCases().callouts(new ServicesUseCases.CalloutSearch(true, "  Cayma ", Set.of(), 1, 5));
        actor("VOLUNTARIO", false);
        useCases().callouts(search(false, 0, 20));

        var queries = ArgumentCaptor.forClass(CalloutQuery.class);
        verify(repository, times(3)).page(queries.capture());
        var chief = queries.getAllValues().get(0);
        var graduate = queries.getAllValues().get(1);
        var trainee = queries.getAllValues().get(2);
        assertTrue(chief.viewer().chief());
        assertFalse(graduate.viewer().chief());
        assertTrue(graduate.viewer().responsibleCandidate());
        assertFalse(trainee.viewer().responsibleCandidate());
        assertEquals(NOW, graduate.now());
        assertTrue(graduate.history());
        assertEquals("cayma", graduate.search());
        assertEquals(5L, graduate.offset());
    }

    @Test
    void queryRejectsUnboundedOrNegativePages() {
        var viewer = new CalloutQuery.Viewer(user, false, false);
        assertThrows(IllegalArgumentException.class, () -> query(viewer, -1, 20, null));
        assertThrows(IllegalArgumentException.class, () -> query(viewer, 0, 0, null));
        assertThrows(
                IllegalArgumentException.class,
                () -> query(viewer, 0, CalloutQuery.MAX_SIZE + 1, null));
        String longSearch = "x".repeat(101);
        assertThrows(IllegalArgumentException.class, () -> query(viewer, 0, 20, longSearch));
        assertNull(query(viewer, 0, 20, "   ").search());
        assertEquals(0, CalloutPage.of(List.of(), 0, 20, 0).totalPages());
        assertEquals(2, CalloutPage.of(List.of(), 0, 20, 21).totalPages());
    }

    private CalloutQuery query(CalloutQuery.Viewer viewer, int page, int size, String search) {
        return new CalloutQuery(false, NOW, viewer, search, Set.of(), page, size);
    }

    private void actor(String role, boolean graduated) {
        when(context.actor()).thenReturn(new Actor(user, role, graduated));
        when(context.now()).thenReturn(NOW);
    }

    private ServicesUseCases.CalloutSearch search(boolean history, int page, int size) {
        return new ServicesUseCases.CalloutSearch(
                history, null, Set.<CalloutStatus>of(), page, size);
    }

    private CalloutPresentation presentation() {
        var workflow = new CalloutWorkflow(repository, enrollments, context, null);
        return new CalloutPresentation(repository, enrollments, workflow, context);
    }

    private ServicesUseCases useCases() {
        var workflow = new CalloutWorkflow(repository, enrollments, context, null);
        var presentation = new CalloutPresentation(repository, enrollments, workflow, context);
        return new ServicesUseCases(
                new ServicesUseCases.Ports(
                        repository, repository, repository, repository, repository),
                enrollments,
                workflow,
                mock(ImageInspector.class),
                new ServicesUseCases.Collaborators(null, null, presentation, null),
                new UseCaseEnvironment(context, mock(NotificationPublisher.class)));
    }

    private static Map<UUID, List<Callout.Member>> emptyTeams(Collection<UUID> ids) {
        var teams = new HashMap<UUID, List<Callout.Member>>();
        ids.forEach(id -> teams.put(id, List.of()));
        return teams;
    }

    private List<CalloutView> callouts(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> CalloutFixture.from(callout(UUID.randomUUID(), i)))
                .toList();
    }

    private static Map<String, Object> callout(UUID id, int day) {
        var callout = new HashMap<String, Object>();
        callout.put("id", id);
        callout.put("status", "ABIERTA");
        callout.put("kind", "SERVICIO");
        callout.put("start_at", NOW.plusDays(day + 1L));
        callout.put("end_at", NOW.plusDays(day + 1L).plusHours(4));
        callout.put("deadline", NOW.plusDays(day));
        callout.put("total_volunteers", 4);
        callout.put("graduate_slots", 1);
        callout.put("radio_slots", 0);
        callout.put("pilot_slots", 0);
        return callout;
    }
}
