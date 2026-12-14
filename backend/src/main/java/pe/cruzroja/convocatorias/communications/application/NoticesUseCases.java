package pe.cruzroja.convocatorias.communications.application;

import java.util.*;
import pe.cruzroja.convocatorias.communications.domain.Announcement;
import pe.cruzroja.convocatorias.communications.domain.NoticeRepository;
import pe.cruzroja.convocatorias.communications.domain.Notification;
import pe.cruzroja.convocatorias.shared.application.*;

public class NoticesUseCases extends UseCaseSupport {
    private final NoticeRepository repository;

    public NoticesUseCases(
            NoticeRepository repository,
            ExecutionContext context,
            NotificationPublisher notifications) {
        super(context, notifications);
        this.repository = repository;
    }

    public List<Notification> notices() {
        return repository.notices(actor().id());
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void read(UUID id) {
        repository.read(id, actor().id(), now());
    }

    @pe.cruzroja.convocatorias.shared.application.WriteTransaction
    public void publish(Announcement r) {
        require(chief(), "Solo jefatura publica comunicados.");
        repository.save(UUID.randomUUID(), r, actor().id());
        for (var user : repository.recipients(r.audience()))
            notifyUser(user, "COMUNICADO", r.title() + ": " + r.body(), "/notifications");
    }
}
