package bridge360.application;

import bridge360.application.port.RelocationRepository;
import bridge360.domain.Actor;
import bridge360.domain.BusinessException;
import bridge360.domain.ChecklistItem;

import java.util.List;

import static bridge360.domain.Actor.Role.RECRUITER;
import static bridge360.domain.BusinessException.Kind.NOT_FOUND;
import static bridge360.domain.Validation.requireText;

public final class RelocationService {
    private static final List<String> CHECKLIST = List.of(
            "разрешение на работу", "виза", "жильё", "первичное обустройство");

    private final Actor actor;
    private final RelocationRepository relocation;

    RelocationService(Actor actor, RelocationRepository relocation) {
        this.actor = actor;
        this.relocation = relocation;
    }

    void createChecklist(long applicationId) {
        relocation.createChecklist(applicationId, CHECKLIST);
    }

    public List<ChecklistItem> getChecklist(long applicationId) {
        actor.requireRole(RECRUITER);
        var items = relocation.findItems(applicationId);
        if (items.isEmpty()) {
            throw new BusinessException(NOT_FOUND, "Checklist not found");
        }
        return items;
    }

    public List<ChecklistItem> completeChecklistItem(long applicationId, String name) {
        actor.requireRole(RECRUITER);
        if (!relocation.markCompleted(applicationId, requireText(name, "item_name"))) {
            throw new BusinessException(NOT_FOUND, "Checklist item not found");
        }
        return getChecklist(applicationId);
    }
}
